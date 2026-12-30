package com.nuvio.app.features.livetv

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Total Eclipse (2026-12-03): team logos on channels, and (2026-12-30) the leagues loaded. */
class TotalEclipseSportsTest {
    private val t0 = 1_000_000_000L
    private val nhl = liveTvSportsLeagues.first { it.id == "nhl" }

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

    @Test
    fun onlyRobsLeaguesAndTheFollowedOnesLoad() {
        val ids = { follows: LiveTvSportsFollowState -> totalEclipseShownLeagues(follows).map { it.id } }
        val usual = listOf("nfl", "college-football", "nba", "mens-college-basketball", "nhl", "mlb", "ufc")
        assertEquals(usual, ids(LiveTvSportsFollowState()))
        val arsenal = LiveTvSportsTeam("359", "eng.1", "Arsenal", null)
        assertEquals(usual + "eng.1", ids(LiveTvSportsFollowState(teams = listOf(arsenal))))
        assertEquals((usual + "f1").toSet(), ids(LiveTvSportsFollowState(leagueIds = setOf("f1"))).toSet())
        assertEquals("&groups=80", liveTvSportsLeagues.first { it.id == "college-football" }.query)
        assertEquals("&groups=50", liveTvSportsLeagues.first { it.id == "mens-college-basketball" }.query)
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
