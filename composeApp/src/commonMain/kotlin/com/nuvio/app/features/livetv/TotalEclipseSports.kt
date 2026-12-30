package com.nuvio.app.features.livetv

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.nuvio.app.core.ui.nuvio

/** Rob's leagues (2026-11-26): the US big four, college football and basketball, and UFC. */
internal val totalEclipseLeagueIds = setOf(
    "nfl", "college-football", "nba", "mens-college-basketball", "nhl", "mlb", "ufc",
)

/**
 * Total Eclipse: the leagues SportsHub loads: Rob's, plus any league followed and the league of
 * any team followed. Upstream loads all of its 100 or so; each is a request to ESPN.
 */
internal fun totalEclipseShownLeagues(follows: LiveTvSportsFollowState): List<LiveTvSportsLeague> {
    val followed = follows.teams.mapTo(mutableSetOf()) { it.leagueId } + follows.leagueIds
    return liveTvSportsLeagues.filter { it.id in totalEclipseLeagueIds || it.id in followed }
}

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

/**
 * Total Eclipse (2026-12-03, as on the Apple TVs): a team's logo, or its initials in a circle of
 * its colour when ESPN has none (some small schools) or it doesn't load.
 */
@Composable
internal fun LiveTvTeamLogo(
    competitor: LiveTvSportsCompetitor,
    size: Dp,
    modifier: Modifier = Modifier,
) {
    val url = competitor.logoUrl?.takeIf(String::isNotBlank)
    var failed by remember(url) { mutableStateOf(false) }
    Box(modifier = modifier.size(size), contentAlignment = Alignment.Center) {
        if (url != null && !failed) {
            AsyncImage(
                model = url,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Fit,
                onError = { failed = true },
            )
        } else {
            val initials = liveTvTeamInitials(competitor)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(CircleShape)
                    .background(liveTvTeamColor(competitor.color) ?: MaterialTheme.nuvio.colors.surfaceCard),
                contentAlignment = Alignment.Center,
            ) {
                if (initials.isNotEmpty()) {
                    Text(
                        text = initials,
                        color = Color.White,
                        fontWeight = FontWeight.Black,
                        fontSize = (size.value * if (initials.length > 2) 0.3f else 0.38f).sp,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

private fun liveTvTeamColor(hex: String?): Color? {
    val value = hex?.trim()?.removePrefix("#")?.takeIf { it.length == 6 }?.toLongOrNull(16) ?: return null
    return Color(0xFF000000L or value)
}

/**
 * Total Eclipse (2026-12-03, as on the Apple TVs): the game each logo-less channel shows (see
 * [liveTvChannelGames]), for its tile. Provided by Live TV; empty elsewhere.
 */
internal val LocalLiveTvChannelGames = compositionLocalOf<Map<String, LiveTvSportsEvent>> { emptyMap() }

/** The two teams' logos on a channel's tile, away first, as "at" reads. */
@Composable
internal fun LiveTvChannelGameLogo(
    event: LiveTvSportsEvent,
    modifier: Modifier = Modifier,
) {
    val away = event.competitors.firstOrNull { !it.isHome } ?: event.competitors.first()
    val home = event.competitors.firstOrNull { it.isHome && it !== away } ?: event.competitors.last()
    BoxWithConstraints(modifier = modifier, contentAlignment = Alignment.Center) {
        val logo = minOf(maxWidth * 0.42f, maxHeight * 0.8f)
        Row(
            horizontalArrangement = Arrangement.spacedBy(maxWidth * 0.04f),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            LiveTvTeamLogo(competitor = away, size = logo)
            LiveTvTeamLogo(competitor = home, size = logo)
        }
    }
}
