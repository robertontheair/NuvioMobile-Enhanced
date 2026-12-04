package com.nuvio.app.features.livetv

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Total Eclipse (2026-12-03): which leagues each score round asks for, and team logos on channels. */
class LiveTvSportsScheduleTest {
    private val s = LiveTvSportsSchedule
    private val t0 = 1_000_000_000L
    private val nfl = liveTvSportsLeagues.first { it.id == "nfl" }
    private val nba = liveTvSportsLeagues.first { it.id == "nba" }
    private val nhl = liveTvSportsLeagues.first { it.id == "nhl" }
    private val mlb = liveTvSportsLeagues.first { it.id == "mlb" }
    private val ncaab = liveTvSportsLeagues.first { it.id == "mens-college-basketball" }

    private fun competitor(name: String, short: String, home: Boolean, logo: String? = null, abbreviation: String = "") =
        LiveTvSportsCompetitor(name, short, logo, null, isHome = home, isWinner = false, abbreviation = abbreviation)

    private fun game(
        league: LiveTvSportsLeague,
        state: LiveTvSportsState,
        inMinutes: Long,
        away: String = "Away Team",
        home: String = "Home Team",
        id: String = league.id + inMinutes,
    ) = LiveTvSportsEvent(
        id = id,
        league = league,
        name = "$away at $home",
        startMillis = t0 + inMinutes * 60_000L,
        state = state,
        statusDetail = "",
        competitors = listOf(
            competitor(away, away.substringAfterLast(' '), home = false),
            competitor(home, home.substringAfterLast(' '), home = true),
        ),
        broadcasts = emptyList(),
    )

    private val games = listOf(
        game(nfl, LiveTvSportsState.Live, -30),
        game(nba, LiveTvSportsState.Upcoming, 15),
        game(nhl, LiveTvSportsState.Upcoming, 45),
        game(mlb, LiveTvSportsState.Finished, -200),
    )

    @Test
    fun busyLeaguesAreLiveOrStartingWithin20Minutes() {
        assertEquals(setOf("nfl", "nba"), s.busyLeagues(games, t0), "on, or starting within 20 minutes; not later or finished")
    }

    @Test
    fun pollEvery30sWhenBusyElse5Minutes() {
        assertEquals(30_000L, s.pollIntervalMillis(games, t0))
        assertEquals(300_000L, s.pollIntervalMillis(games.drop(2), t0))
        assertEquals(300_000L, s.pollIntervalMillis(emptyList(), t0))
    }

    private fun round(
        lastFull: Long? = t0 - 60_000L,
        lastFetched: Map<String, Long> = emptyMap(),
        filter: String? = null,
        events: List<LiveTvSportsEvent> = games,
        hasLoaded: Boolean = true,
    ) = s.round(liveTvSportsLeagues, events, hasLoaded, t0, lastFull, lastFetched, filter)

    @Test
    fun fullRoundFirstAndEveryFiveMinutes() {
        assertTrue(round(hasLoaded = false).full)
        assertTrue(round(events = emptyList()).full)
        assertTrue(round(lastFull = null).full)
        assertTrue(round(lastFull = t0 - 290_000L).full)
        assertEquals(liveTvSportsLeagues, round(lastFull = t0 - 290_000L).leagues)
        assertTrue(!round(lastFull = t0 - 289_000L).full)
    }

    @Test
    fun betweenFullRoundsOnlyBusyLeagues() {
        assertEquals(listOf("nfl", "nba"), round().leagues.map { it.id })
        assertEquals(listOf("nba"), round(filter = "nba").leagues.map { it.id }, "only the league filtered to")
        assertEquals(emptyList(), round(filter = "mlb").leagues, "a quiet filtered league: no fetch")
        assertEquals(emptyList(), round(events = games.drop(2)).leagues, "nothing busy: no fetch")
    }

    @Test
    fun collegeAtMostEvery55sBetweenFullRounds() {
        val withCollege = games + game(ncaab, LiveTvSportsState.Live, -10)
        assertTrue(s.isHeavy(ncaab))
        assertTrue(!s.isHeavy(nba))
        val recently = mapOf(ncaab.id to t0 - 30_000L, "nfl" to t0 - 30_000L)
        assertEquals(listOf("nfl", "nba"), round(events = withCollege, lastFetched = recently).leagues.map { it.id })
        val aMinuteAgo = mapOf(ncaab.id to t0 - 55_000L)
        assertEquals(
            listOf("nfl", "nba", ncaab.id),
            round(events = withCollege, lastFetched = aMinuteAgo).leagues.map { it.id },
        )
        // A full round asks for college too, however recent.
        assertTrue(ncaab in round(events = withCollege, lastFetched = recently, lastFull = null).leagues)
    }

    @Test
    fun mergeReplacesOnlyTheFetchedLeagues() {
        val fresh = game(nfl, LiveTvSportsState.Live, -30).copy(statusDetail = "Q3")
        val merged = s.merge(games, listOf(fresh), setOf("nfl"))
        assertEquals(4, merged.size)
        assertEquals("Q3", merged.first { it.league.id == "nfl" }.statusDetail)
        assertTrue(merged.any { it.league.id == "mlb" })
    }

    // Game logos ------------------------------------------------------------------------------

    private fun channel(id: String, name: String, logo: String? = null) =
        LiveTvChannel(id = id, name = name, streamUrl = "https://example.test/$id.ts", logoUrl = logo)

    @Test
    fun logolessEventChannelsGetTheirGame() {
        val panthers = game(nhl, LiveTvSportsState.Live, -20, "Florida Panthers", "Toronto Maple Leafs", id = "p")
        val old = game(nhl, LiveTvSportsState.Finished, -1_000, "Florida Panthers", "Toronto Maple Leafs", id = "old")
        val channels = listOf(
            channel("event", "ESPN+ 56: Florida Panthers vs. Toronto Maple Leafs"),
            channel("logo", "Panthers vs Maple Leafs", logo = "https://example.test/logo.png"),
            channel("slot", "NHL 12"),
            channel("other", "Sportsnet One"),
        )
        val found = liveTvChannelGames(listOf(old, panthers), channels) { if (it.id == "slot") "Panthers at Maple Leafs" else null }
        assertEquals("p", found["event"]?.id, "the live game, not yesterday's")
        assertEquals("p", found["slot"]?.id, "from what's on now")
        assertTrue("logo" !in found, "channels with a logo keep it")
        assertTrue("other" !in found)
        assertEquals(emptyMap(), liveTvChannelGames(emptyList(), channels))
    }

    @Test
    fun initialsFromAbbreviationElseFirstLetter() {
        assertEquals("TOR", liveTvTeamInitials(competitor("Toronto Maple Leafs", "Maple Leafs", true, abbreviation = "TOR")))
        assertEquals("S", liveTvTeamInitials(competitor("small school", "Small", true)))
    }
}
