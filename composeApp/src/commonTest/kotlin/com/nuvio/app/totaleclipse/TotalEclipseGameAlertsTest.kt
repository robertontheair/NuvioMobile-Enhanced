package com.nuvio.app.totaleclipse

import com.nuvio.app.features.livetv.LiveTvSportsEvent
import com.nuvio.app.features.livetv.LiveTvSportsState
import com.nuvio.app.features.livetv.liveTvSportsLeagues
import kotlin.test.Test
import kotlin.test.assertEquals

/** Which game alerts are taken back as SportsHub's list changes (it holds only the days loaded). */
class TotalEclipseGameAlertsTest {
    private val now = 1_000_000L
    private val nfl = liveTvSportsLeagues.first { it.id == "nfl" }
    private fun game(id: String) =
        LiveTvSportsEvent(id, nfl, "A at B", 2_000_000L, LiveTvSportsState.Upcoming, "", emptyList(), emptyList())
    private fun id(game: LiveTvSportsEvent, start: Long) = "te-game:${game.key}:$start"
    private fun stale(previous: Set<String>, wanted: Set<String>, events: List<LiveTvSportsEvent>, same: Boolean = true) =
        TotalEclipseGameAlerts.staleAlerts(previous, wanted, events, same, now)

    @Test
    fun aGameNotLoadedKeepsItsAlert() {
        val kept = id(game("1"), 2_000_000L)
        assertEquals(emptySet(), stale(setOf(kept), emptySet(), listOf(game("2"))))
    }

    @Test
    fun aMovedOrPlayedGameLosesIt() {
        val moved = id(game("1"), 1_500_000L)
        val current = id(game("1"), 2_000_000L)
        assertEquals(setOf(moved), stale(setOf(moved, current), setOf(current), listOf(game("1"))))
        val played = id(game("3"), 900_000L)
        assertEquals(setOf(played), stale(setOf(played), emptySet(), emptyList()))
    }

    @Test
    fun otherTeamsOrTheSwitchOffTakesBackAllOthers() {
        val a = id(game("1"), 2_000_000L)
        val b = id(game("2"), 2_000_000L)
        assertEquals(setOf(b), stale(setOf(a, b), setOf(a), listOf(game("1"), game("2")), same = false))
        assertEquals(setOf(a, b), stale(setOf(a, b), emptySet(), emptyList(), same = false))
    }
}
