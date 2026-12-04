package com.nuvio.app.features.livetv

/**
 * Total Eclipse (2026-12-03, as on the Apple TVs): how often Sports asks ESPN, and which leagues.
 * Scores change only while a game is on: every 30 s then (or when one starts within 20 minutes),
 * every 5 minutes otherwise. Between the 5-minute full rounds, the 30 s rounds fetch only the
 * busy leagues (and only the one filtered to); a college scoreboard (every Division I game,
 * ~0.45 MB a time) at most about once a minute. Nothing busy: no fetch at all.
 */
internal object LiveTvSportsSchedule {
    const val BUSY_POLL_MILLIS = 30_000L
    const val IDLE_POLL_MILLIS = 300_000L

    /** A full round (every league) when the last one is this old. */
    const val FULL_ROUND_MILLIS = 290_000L

    /** A college scoreboard between full rounds at most this often. */
    const val HEAVY_LEAGUE_MILLIS = 55_000L

    /** A game starting within this long counts as busy. */
    const val SOON_MILLIS = 20L * 60_000L

    fun isHeavy(league: LiveTvSportsLeague): Boolean = league.path.contains("college")

    /** The leagues with a game on or starting within 20 minutes. */
    fun busyLeagues(events: List<LiveTvSportsEvent>, nowMillis: Long): Set<String> {
        val soon = nowMillis + SOON_MILLIS
        return events.filter {
            it.state == LiveTvSportsState.Live || (it.state == LiveTvSportsState.Upcoming && it.startMillis < soon)
        }.mapTo(mutableSetOf()) { it.league.id }
    }

    fun pollIntervalMillis(events: List<LiveTvSportsEvent>, nowMillis: Long): Long =
        if (busyLeagues(events, nowMillis).isEmpty()) IDLE_POLL_MILLIS else BUSY_POLL_MILLIS

    data class Round(val leagues: List<LiveTvSportsLeague>, val full: Boolean)

    /**
     * The leagues this round fetches. [leagueFilter] is the league chip shown (null for All,
     * Live or My Teams); [lastFetchedMillis] is when each league was last fetched.
     */
    fun round(
        leagues: List<LiveTvSportsLeague>,
        events: List<LiveTvSportsEvent>,
        hasLoaded: Boolean,
        nowMillis: Long,
        lastFullMillis: Long?,
        lastFetchedMillis: Map<String, Long>,
        leagueFilter: String?,
    ): Round {
        val full = !hasLoaded || events.isEmpty() || lastFullMillis == null || nowMillis - lastFullMillis >= FULL_ROUND_MILLIS
        if (full) return Round(leagues, full = true)
        val busy = busyLeagues(events, nowMillis)
        return Round(
            leagues.filter { league ->
                league.id in busy &&
                    (leagueFilter == null || leagueFilter == league.id) &&
                    !(isHeavy(league) && lastFetchedMillis[league.id]?.let { nowMillis - it < HEAVY_LEAGUE_MILLIS } == true)
            },
            full = false,
        )
    }

    /** After a round that fetched [fetchedLeagueIds]: their games replaced, the others kept. */
    fun merge(
        previous: List<LiveTvSportsEvent>,
        fetched: List<LiveTvSportsEvent>,
        fetchedLeagueIds: Set<String>,
    ): List<LiveTvSportsEvent> = previous.filter { it.league.id !in fetchedLeagueIds } + fetched
}

// ---------------------------------------------------------------------------------------------
// Game logos for event channels
// ---------------------------------------------------------------------------------------------

/**
 * Total Eclipse (2026-12-03, as on the Apple TVs): the game each logo-less channel is showing,
 * when its name (or what's on it now) names both teams. Most event channels ("ESPN+ 56",
 * "NCAAB 12") have no logo of their own; their tile shows the two teams' logos instead. Live
 * games first, then the next to start, then the latest finished.
 */
internal fun liveTvChannelGames(
    events: List<LiveTvSportsEvent>,
    channels: List<LiveTvChannel>,
    nowTitle: (LiveTvChannel) -> String? = { null },
): Map<String, LiveTvSportsEvent> {
    if (events.isEmpty()) return emptyMap()
    val games = events
        .filter { it.competitors.size >= 2 }
        .sortedWith(liveTvSportsEventOrder)
        .mapNotNull { event ->
            val keys = event.competitors
                .map { normalizeSportsName(it.shortName).ifBlank { normalizeSportsName(it.name) } }
                .filter { it.length >= 3 }
            if (keys.size >= 2) event to keys else null
        }
    if (games.isEmpty()) return emptyMap()
    val result = HashMap<String, LiveTvSportsEvent>()
    for (channel in channels) {
        if (!channel.logoUrl.isNullOrBlank()) continue
        val padded = " " + normalizeSportsName(channel.name + " " + nowTitle(channel).orEmpty()) + " "
        val game = games.firstOrNull { (_, keys) -> keys.all { padded.contains(" $it ") } } ?: continue
        result[channel.id] = game.first
    }
    return result
}

/** A team's initials for when ESPN has no logo: its abbreviation, else its first letter. */
internal fun liveTvTeamInitials(competitor: LiveTvSportsCompetitor): String =
    competitor.abbreviation.trim().ifBlank { competitor.name.trim().take(1) }.take(4).uppercase()
