package com.nuvio.app.totaleclipse

import com.nuvio.app.core.logging.InAppLogger
import com.nuvio.app.features.addons.httpRequestRaw
import com.nuvio.app.features.profiles.ProfileRepository
import com.nuvio.app.features.tracking.TrackingRefreshIntent
import com.nuvio.app.features.trakt.TraktAuthRepository
import com.nuvio.app.features.trakt.TraktExternalIds
import com.nuvio.app.features.trakt.TraktPlatformClock
import com.nuvio.app.features.trakt.TraktScrobbleItem
import com.nuvio.app.features.trakt.TraktScrobbleRepository
import com.nuvio.app.features.trakt.TraktSyncRepository
import com.nuvio.app.features.trakt.TraktSyncSnapshot
import com.nuvio.app.features.trakt.toSyncIds
import kotlinx.atomicfu.locks.SynchronizedObject
import kotlinx.atomicfu.locks.synchronized
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.random.Random
import kotlin.time.Instant

/**
 * Total Eclipse: when playback starts, Trakt replaces a title's saved position with a "watching"
 * session. If no pause or stop follows (a crash, the app killed mid-film), that session expires and
 * the title leaves Continue Watching on every device. As on the Apple TVs (HomeTV 6a5ddd790), a
 * small note of what's playing is kept on the phone, refreshed every 30 s and removed when a pause
 * or stop reaches Trakt. A note left by an earlier launch is sent as a pause after the next sync.
 *
 * Unlike the TVs, it first checks that the household hasn't moved on: a newer position, a newer
 * watch, or something playing now on another device wins over the note.
 */
internal object TotalEclipseOpenPlayback {
    private const val TAG = "TotalEclipse/OpenPlayback"
    private const val KEY = "totaleclipse.trakt.openPlayback"
    private const val MAX_NOTES = 5
    private const val MAX_TRIES = 5
    const val SAVE_EVERY_MS = 30_000L
    const val MAX_AGE_MS = 3L * 24 * 60 * 60 * 1000
    private const val WATCHING_MARGIN_MS = 60_000L

    @Serializable
    data class Note(
        val profile: Int,
        val playbackId: Long,
        val title: String? = null,
        val year: Int? = null,
        val ids: TraktExternalIds,
        val season: Int? = null,
        val number: Int? = null,
        val episodeTitle: String? = null,
        val percent: Float,
        val launch: String,
        val openedAt: Long,
        val savedAt: Long,
        val tries: Int = 0,
    ) {
        val item: TraktScrobbleItem
            get() = if (season != null && number != null) {
                TraktScrobbleItem.Episode(title, year, ids, season, number, episodeTitle)
            } else {
                TraktScrobbleItem.Movie(title, year, ids)
            }
    }

    enum class Step { SEND, DROP, LATER }

    /** This process, so a launch never "recovers" what it is playing itself. */
    val launchId: String = Random.nextLong().toString(16)

    internal var read: () -> String? = { HouseholdCloudStore.loadLocal(KEY) }
    internal var write: (String) -> Unit = { HouseholdCloudStore.saveLocal(KEY, it) }

    private val json = Json { ignoreUnknownKeys = true }
    private val lock = SynchronizedObject()
    private val recovering = Mutex()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    @kotlin.concurrent.Volatile private var lastSave = 0L

    fun notes(): List<Note> =
        read()?.takeIf { it.isNotBlank() }?.let { runCatching { json.decodeFromString<List<Note>>(it) }.getOrNull() }.orEmpty()

    private fun change(edit: (List<Note>) -> List<Note>) = synchronized(lock) {
        val before = notes()
        val after = edit(before)
        if (after != before) write(json.encodeToString(after.takeLast(MAX_NOTES)))
    }

    /** Playback of [item] started at [at]. */
    fun opened(profile: Int, playbackId: Long, item: TraktScrobbleItem, percent: Float, at: Long, launch: String = launchId) {
        val note = when (item) {
            is TraktScrobbleItem.Movie -> Note(
                profile, playbackId, item.title, item.year, item.ids,
                percent = percent, launch = launch, openedAt = at, savedAt = at,
            )
            is TraktScrobbleItem.Episode -> Note(
                profile, playbackId, item.showTitle, item.showYear, item.showIds, item.season, item.number, item.episodeTitle,
                percent, launch, openedAt = at, savedAt = at,
            )
        }
        lastSave = at
        change { all -> all.filterNot { it.profile == profile && it.item.itemKey == item.itemKey } + note }
    }

    /** Called while playing; writes at most every 30 s. */
    fun progress(playbackId: Long, percent: Float, now: Long = TraktPlatformClock.nowEpochMs()) {
        if (now - lastSave in 0 until SAVE_EVERY_MS) return
        lastSave = now
        change { all ->
            all.map {
                if (it.launch == launchId && it.playbackId == playbackId) it.copy(percent = percent, savedAt = now) else it
            }
        }
    }

    /**
     * A pause or stop issued at [issuedAt] reached Trakt (or the outbox has the finished title).
     * A slow answer leaves the note of a playback that was resumed after it.
     */
    fun closed(profile: Int, item: TraktScrobbleItem, issuedAt: Long) = change { all ->
        all.filterNot { it.profile == profile && it.item.itemKey == item.itemKey && it.openedAt <= issuedAt }
    }

    /** What to do with [note], given Trakt's state as just synced for [activeProfile]. */
    fun step(note: Note, snapshot: TraktSyncSnapshot, activeProfile: Int, now: Long, launch: String = launchId): Step {
        if (note.launch == launch) return Step.LATER
        if (now - note.savedAt > MAX_AGE_MS || note.percent < 1f || note.percent >= 95f) return Step.DROP
        if (note.profile != activeProfile) return Step.LATER
        val ids = note.ids.toSyncIds() ?: return Step.DROP
        val isEpisode = note.season != null && note.number != null
        val newerPosition = snapshot.playback.any { row ->
            row.pausedAtMs >= note.savedAt && if (isEpisode) {
                row.show?.ids?.matches(ids) == true && row.episode?.season == note.season && row.episode.number == note.number
            } else {
                row.movie?.ids?.matches(ids) == true
            }
        }
        val newerWatch = if (isEpisode) {
            snapshot.watchedShows.any { show ->
                show.media.ids.matches(ids) && show.episodes.any {
                    it.season == note.season && it.number == note.number && (it.lastWatchedAtMs ?: 0L) >= note.savedAt
                }
            }
        } else {
            snapshot.watchedMovies.any { it.media.ids.matches(ids) && (it.lastWatchedAtMs ?: 0L) >= note.savedAt }
        }
        return if (newerPosition || newerWatch) Step.DROP else Step.SEND
    }

    /**
     * Whether Trakt's "watching now" answer is a playback begun after the note, so another device's.
     * The session the note itself belongs to can still be listed.
     */
    fun startedElsewhere(body: String, note: Note): Boolean {
        if (body.isBlank()) return false
        val startedAt = runCatching {
            Instant.parse(json.parseToJsonElement(body).jsonObject.getValue("started_at").jsonPrimitive.content).toEpochMilliseconds()
        }.getOrNull() ?: return false
        return startedAt > note.savedAt + WATCHING_MARGIN_MS
    }

    /** After a Trakt sync: closes what an earlier launch left open. */
    fun recover(profile: Int, snapshot: TraktSyncSnapshot) {
        if (notes().none { it.launch != launchId }) return
        scope.launch {
            if (!recovering.tryLock()) return@launch
            try {
                recoverNow(profile, snapshot)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Throwable) {
                InAppLogger.warn(TAG, "recovery failed: ${error::class.simpleName}")
            } finally {
                recovering.unlock()
            }
        }
    }

    private suspend fun recoverNow(profile: Int, snapshot: TraktSyncSnapshot) {
        var sent = false
        for (note in notes()) {
            // Something is playing here: its own session must not be ended by an old pause.
            if (notes().any { it.launch == launchId }) break
            if (ProfileRepository.activeProfileId != profile) break
            when (step(note, snapshot, profile, TraktPlatformClock.nowEpochMs())) {
                Step.LATER -> Unit
                Step.DROP -> {
                    change { it - note }
                    InAppLogger.info(TAG, "dropped an unclosed playback (finished, old, or newer progress on Trakt)")
                }
                Step.SEND -> {
                    val headers = TraktAuthRepository.authorizedHeaders() ?: break
                    val watching = runCatching {
                        httpRequestRaw("GET", "https://api.trakt.tv/users/me/watching", headers, "")
                    }.getOrNull() ?: break
                    if (watching.status !in 200..299) break
                    if (startedElsewhere(watching.body, note)) break
                    if (!TraktScrobbleRepository.scrobblePause(profile, note.item, note.percent)) {
                        // Trakt just answered a sync, so this is mostly a refusal: don't ask forever.
                        change { all ->
                            all.mapNotNull {
                                if (it != note) it else note.copy(tries = note.tries + 1).takeIf { next -> next.tries < MAX_TRIES }
                            }
                        }
                        break
                    }
                    change { it - note }
                    sent = true
                    InAppLogger.info(TAG, "sent the missing pause for an unclosed playback at ${note.percent.toInt()}%")
                }
            }
        }
        if (sent) TraktSyncRepository.refreshAsync(TrackingRefreshIntent.INVALIDATED)
    }
}
