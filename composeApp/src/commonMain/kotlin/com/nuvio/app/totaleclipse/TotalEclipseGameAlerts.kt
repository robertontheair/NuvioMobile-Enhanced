package com.nuvio.app.totaleclipse

import com.nuvio.app.features.livetv.LiveTvChannel
import com.nuvio.app.features.livetv.LiveTvSportsEvent
import com.nuvio.app.features.livetv.LiveTvSportsState
import com.nuvio.app.features.livetv.isFollowed
import com.nuvio.app.features.profiles.ProfileRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Total Eclipse: a notification five minutes before a game with a team you follow starts (it
 * opens the channel showing it, when one is in your lineup). iOS doesn't let apps check scores in
 * the background, so there are no score or final-result alerts; start times are known ahead.
 * Scheduled whenever the sports list refreshes, for the next three days; on unless turned off.
 */
internal object TotalEclipseGameAlerts {
    private const val ENABLED = "totaleclipse.sports.gameAlerts."
    private const val SCHEDULED = "totaleclipse.sports.gameAlertIds"
    private const val SCHEDULED_FOR = "totaleclipse.sports.gameAlertsFor"
    private const val LEAD_MS = 5 * 60 * 1000L
    private const val WINDOW_MS = 3 * 24 * 60 * 60 * 1000L

    private val _enabled = MutableStateFlow(true)
    val enabled: StateFlow<Boolean> = _enabled.asStateFlow()

    fun load() {
        _enabled.value = HouseholdCloudStore.loadLocal(ENABLED + ProfileRepository.activeProfileId) != "off"
    }

    fun setEnabled(on: Boolean) {
        HouseholdCloudStore.saveLocal(ENABLED + ProfileRepository.activeProfileId, if (on) "on" else "off")
        _enabled.value = on
    }

    /**
     * [followed] are SportsHub team keys; [channelsFor] gives the channels showing each game, by
     * event key. An alert already set is taken back when its game moved, or when the teams or the
     * switch changed; a game merely missing from this list (a day not loaded yet) keeps its alert.
     */
    suspend fun sync(
        events: List<LiveTvSportsEvent>,
        followed: Set<String>,
        channelsFor: suspend (List<LiveTvSportsEvent>) -> Map<String, List<LiveTvChannel>>,
    ) {
        load()
        val now = kotlin.time.Clock.System.now().toEpochMilliseconds()
        val wanted = if (!_enabled.value) emptyList() else events.filter { e ->
            e.state == LiveTvSportsState.Upcoming && e.startMillis in (now + 60_000)..(now + WINDOW_MS) && e.isFollowed(followed)
        }
        val wantedIds = wanted.associateBy { alertId(it) }
        val previous = HouseholdCloudStore.loadLocal(SCHEDULED)?.split('\n')?.filter(String::isNotBlank)?.toSet().orEmpty()
        val choice = "${ProfileRepository.activeProfileId}|${_enabled.value}|${followed.sorted().joinToString(",")}"
        val sameChoice = HouseholdCloudStore.loadLocal(SCHEDULED_FOR) == choice
        val stale = staleAlerts(previous, wantedIds.keys, events, sameChoice, now)
        stale.forEach(TotalEclipseReminderPlatform::cancel)
        val kept = (previous - stale).toMutableSet()
        val missing = wantedIds.filterKeys { it !in kept }
        val channels = if (missing.isEmpty()) emptyMap() else channelsFor(missing.values.toList())
        for ((id, event) in missing) {
            val channel = channels[event.key].orEmpty().firstOrNull()
            val names = event.competitors.joinToString(" vs ") { it.shortName.ifBlank { it.name } }.ifBlank { event.name }
            val ok = TotalEclipseReminderPlatform.schedule(
                id = id,
                title = "$names starts soon",
                body = channel?.let { "${event.league.label} · on ${it.name}" } ?: event.league.label,
                atMillis = maxOf(event.startMillis - LEAD_MS, now + 5_000),
                link = channel?.let { com.nuvio.app.core.deeplink.buildLiveChannelDeepLinkUrl(it.id) } ?: "",
            )
            if (ok) kept += id
        }
        HouseholdCloudStore.saveLocal(SCHEDULED, kept.sorted().joinToString("\n"))
        HouseholdCloudStore.saveLocal(SCHEDULED_FOR, choice)
    }

    private fun alertId(event: LiveTvSportsEvent) = "te-game:${event.key}:${event.startMillis}"

    /** The alerts to take back: see [sync]. Ids end in the game's start time. */
    fun staleAlerts(
        previous: Set<String>,
        wanted: Set<String>,
        events: List<LiveTvSportsEvent>,
        sameChoice: Boolean,
        nowMillis: Long,
    ): Set<String> {
        if (!sameChoice) return previous - wanted
        val listed = events.mapTo(HashSet()) { "te-game:${it.key}" }
        return previous.filterTo(mutableSetOf()) { id ->
            id !in wanted && (
                (id.substringAfterLast(':').toLongOrNull() ?: 0L) <= nowMillis || id.substringBeforeLast(':') in listed
                )
        }
    }
}
