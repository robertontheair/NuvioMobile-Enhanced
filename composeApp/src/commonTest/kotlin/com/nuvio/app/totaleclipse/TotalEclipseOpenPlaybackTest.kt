package com.nuvio.app.totaleclipse

import com.nuvio.app.features.trakt.TraktExternalIds
import com.nuvio.app.features.trakt.TraktScrobbleItem
import com.nuvio.app.features.trakt.TraktSyncEpisode
import com.nuvio.app.features.trakt.TraktSyncIds
import com.nuvio.app.features.trakt.TraktSyncMedia
import com.nuvio.app.features.trakt.TraktSyncMovie
import com.nuvio.app.features.trakt.TraktSyncPlayback
import com.nuvio.app.features.trakt.TraktSyncPlaybackEpisode
import com.nuvio.app.features.trakt.TraktSyncShow
import com.nuvio.app.features.trakt.TraktSyncSnapshot
import com.nuvio.app.totaleclipse.TotalEclipseOpenPlayback.Step
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class TotalEclipseOpenPlaybackTest {
    private val open = TotalEclipseOpenPlayback
    private val realRead = open.read
    private val realWrite = open.write
    private var stored: String? = null
    private var writes = 0

    private val film = TraktScrobbleItem.Movie("Film", 2009, TraktExternalIds(imdb = "tt1"))
    private val episode = TraktScrobbleItem.Episode("Show", 1988, TraktExternalIds(imdb = "tt2"), 1, 1, "Pilot")
    private val at = 1_800_000_000_000L

    @BeforeTest
    fun setUp() {
        open.read = { stored }
        open.write = { stored = it; writes += 1 }
    }

    @AfterTest
    fun tearDown() {
        open.read = realRead
        open.write = realWrite
    }

    @Test
    fun `the note follows playback every 30 seconds`() {
        open.opened(1, 7, film, 10f, at)
        open.progress(7, 11f, at + 29_000)
        assertEquals(1, writes)
        open.progress(7, 12f, at + 30_000)
        val note = open.notes().single()
        assertEquals(12f, note.percent)
        assertEquals(at + 30_000, note.savedAt)
        assertEquals(film, note.item)
    }

    @Test
    fun `a pause that reached Trakt removes it but not a playback resumed since`() {
        open.opened(1, 7, film, 10f, at)
        open.opened(1, 8, episode, 10f, at)
        open.closed(1, film, at + 1_000)
        assertEquals(listOf<TraktScrobbleItem>(episode), open.notes().map { it.item })
        open.opened(1, 8, episode, 20f, at + 5_000)
        open.closed(1, episode, at + 4_000)
        assertEquals(1, open.notes().size)
        open.closed(2, episode, at + 6_000)
        assertEquals(1, open.notes().size)
    }

    private fun note(item: TraktScrobbleItem = film, percent: Float = 40f, profile: Int = 1): TotalEclipseOpenPlayback.Note {
        stored = null
        open.opened(profile, 7, item, percent, at, launch = "earlier")
        return open.notes().single()
    }

    private fun step(note: TotalEclipseOpenPlayback.Note, snapshot: TraktSyncSnapshot = TraktSyncSnapshot(), now: Long = at + 60_000) =
        open.step(note, snapshot, activeProfile = 1, now = now, launch = "now")

    @Test
    fun `an earlier launch's playback is sent`() {
        assertEquals(Step.SEND, step(note()))
        assertEquals(Step.SEND, step(note(episode)))
        assertEquals(Step.LATER, open.step(note(), TraktSyncSnapshot(), 1, at, launch = "earlier"))
        assertEquals(Step.LATER, step(note(profile = 2)))
    }

    @Test
    fun `barely started finished or old ones are dropped`() {
        assertEquals(Step.DROP, step(note(percent = 0.5f)))
        assertEquals(Step.DROP, step(note(percent = 95f)))
        assertEquals(Step.DROP, step(note(), now = at + TotalEclipseOpenPlayback.MAX_AGE_MS + 1))
    }

    @Test
    fun `newer progress from another device wins`() {
        fun film(pausedAt: Long) = TraktSyncSnapshot(
            playback = listOf(TraktSyncPlayback(1, 60f, pausedAt, movie = TraktSyncMedia(TraktSyncIds(imdb = "tt1")))),
        )
        assertEquals(Step.DROP, step(note(), film(at + 1)))
        assertEquals(Step.SEND, step(note(), film(at - 1)))
        val seen = TraktSyncSnapshot(watchedMovies = listOf(TraktSyncMovie(TraktSyncMedia(TraktSyncIds(imdb = "tt1")), 1, at + 1)))
        assertEquals(Step.DROP, step(note(), seen))
    }

    @Test
    fun `only the same episode counts as newer`() {
        val show = TraktSyncMedia(TraktSyncIds(imdb = "tt2"))
        fun paused(number: Int) = TraktSyncSnapshot(
            playback = listOf(TraktSyncPlayback(1, 60f, at + 1, show = show, episode = TraktSyncPlaybackEpisode(1, number))),
        )
        assertEquals(Step.DROP, step(note(episode), paused(1)))
        assertEquals(Step.SEND, step(note(episode), paused(2)))
        val seen = TraktSyncSnapshot(watchedShows = listOf(TraktSyncShow(show, episodes = listOf(TraktSyncEpisode(1, 1, 1, at + 1)))))
        assertEquals(Step.DROP, step(note(episode), seen))
    }

    @Test
    fun `a playback begun later is another device's`() {
        val note = note()
        fun body(epochMs: Long) = """{"started_at":"${kotlin.time.Instant.fromEpochMilliseconds(epochMs)}","type":"movie"}"""
        assertFalse(open.startedElsewhere("", note))
        assertFalse(open.startedElsewhere(body(at - 600_000), note))
        assertTrue(open.startedElsewhere(body(at + 600_000), note))
    }
}
