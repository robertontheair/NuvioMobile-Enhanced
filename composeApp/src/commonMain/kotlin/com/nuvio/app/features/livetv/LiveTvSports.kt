package com.nuvio.app.features.livetv

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import co.touchlab.kermit.Logger
import com.nuvio.app.core.logging.InAppLogger
import com.nuvio.app.core.ui.NuvioTokens
import com.nuvio.app.core.ui.nuvio
import com.nuvio.app.features.addons.httpGetTextWithHeaders
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.live_tv_sports_broadcast
import nuvio.composeapp.generated.resources.live_tv_sports_live_badge
import nuvio.composeapp.generated.resources.live_tv_sports_no_channels
import org.jetbrains.compose.resources.stringResource
import kotlin.time.Clock
import kotlin.time.Instant

// ---------------------------------------------------------------------------------------------
// Models
// ---------------------------------------------------------------------------------------------

/** One ESPN scoreboard feed. Public, keyless endpoints, so this works the same on Android and iOS. */
data class LiveTvSportsLeague(
    val id: String,
    val label: String,
    val path: String,
    /** Total Eclipse: extra scoreboard query ("groups=50"), or empty. */
    val query: String = "",
)

// Total Eclipse: Rob's leagues (2026-11-26): the US big four, college football and basketball,
// and UFC. College feeds ask for every FBS / Division I game, not only ESPN's featured ones.
internal val liveTvSportsLeagues = listOf(
    LiveTvSportsLeague("nfl", "NFL", "football/nfl"),
    LiveTvSportsLeague("college-football", "College Football", "football/college-football", "groups=80"),
    LiveTvSportsLeague("nba", "NBA", "basketball/nba"),
    LiveTvSportsLeague("mens-college-basketball", "College Basketball", "basketball/mens-college-basketball", "groups=50"),
    LiveTvSportsLeague("nhl", "NHL", "hockey/nhl"),
    LiveTvSportsLeague("mlb", "MLB", "baseball/mlb"),
    LiveTvSportsLeague("ufc", "UFC", "mma/ufc"),
)

enum class LiveTvSportsState { Upcoming, Live, Finished }

data class LiveTvSportsCompetitor(
    val name: String,
    val shortName: String,
    val logoUrl: String?,
    val score: String?,
    val isHome: Boolean,
    val isWinner: Boolean,
    /** Total Eclipse: ESPN's abbreviation ("TOR"), for the initials when there's no logo. */
    val abbreviation: String = "",
    /** Total Eclipse: ESPN's team colour (hex, no #), behind those initials. */
    val color: String? = null,
)

data class LiveTvSportsEvent(
    val id: String,
    val league: LiveTvSportsLeague,
    val name: String,
    val startMillis: Long,
    val state: LiveTvSportsState,
    val statusDetail: String,
    val competitors: List<LiveTvSportsCompetitor>,
    val broadcasts: List<String>,
)

data class LiveTvSportsUiState(
    val isLoading: Boolean = false,
    val hasLoaded: Boolean = false,
    val errorMessage: String? = null,
    val events: List<LiveTvSportsEvent> = emptyList(),
    val updatedAtMillis: Long = 0L,
)

// ---------------------------------------------------------------------------------------------
// Repository
// ---------------------------------------------------------------------------------------------

object LiveTvSportsRepository {
    private val log = Logger.withTag("LiveTvSports")
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val headers = mapOf(
        "Accept" to "application/json",
        "User-Agent" to "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/130.0 Mobile Safari/537.36",
    )
    private val _uiState = MutableStateFlow(LiveTvSportsUiState())
    val uiState: StateFlow<LiveTvSportsUiState> = _uiState.asStateFlow()
    private var job: Job? = null

    /** Total Eclipse (2026-12-03): when every league was last fetched, and each one. */
    private var lastFullMillis: Long? = null
    private val lastFetchedMillis = mutableMapOf<String, Long>()

    /**
     * Refreshes when stale: every 30 s while a game is on or starts within 20 minutes, otherwise
     * every 5 minutes (as on the Apple TVs). Between full rounds only the busy leagues are asked
     * (see [LiveTvSportsSchedule]); [leagueFilter] is the league chip shown, if one is.
     */
    fun refreshIfStale(leagueFilter: String? = null) {
        val state = _uiState.value
        if (state.isLoading) return
        val now = Clock.System.now().toEpochMilliseconds()
        val maxAge = LiveTvSportsSchedule.pollIntervalMillis(state.events, now)
        if (state.hasLoaded && now - state.updatedAtMillis < maxAge) return
        refresh(full = false, leagueFilter = leagueFilter)
    }

    /** [full]: every league (Retry, the first load); otherwise the schedule decides. */
    fun refresh(full: Boolean = true, leagueFilter: String? = null) {
        val previous = _uiState.value
        val now = Clock.System.now()
        val nowMillis = now.toEpochMilliseconds()
        val round = if (full) {
            LiveTvSportsSchedule.Round(liveTvSportsLeagues, full = true)
        } else {
            LiveTvSportsSchedule.round(
                leagues = liveTvSportsLeagues,
                events = previous.events,
                hasLoaded = previous.hasLoaded,
                nowMillis = nowMillis,
                lastFullMillis = lastFullMillis,
                lastFetchedMillis = lastFetchedMillis,
                leagueFilter = leagueFilter,
            )
        }
        // Nothing busy (or only leagues not shown): the games stay as they are.
        if (round.leagues.isEmpty()) return
        round.leagues.forEach { lastFetchedMillis[it.id] = nowMillis }
        if (round.full) lastFullMillis = nowMillis
        job?.cancel()
        _uiState.value = previous.copy(isLoading = true, errorMessage = null)
        job = scope.launch {
            val range = espnDates(nowMillis)
            val leagues = round.leagues
            val results = withContext(Dispatchers.Default) {
                leagues.map { league ->
                    async {
                        try {
                            Result.success(fetchLeague(league, range))
                        } catch (error: CancellationException) {
                            throw error
                        } catch (error: Throwable) {
                            log.w { "ESPN ${league.id} failed: ${error.message}" }
                            InAppLogger.warn(SPORTS_LOG_TAG, "ESPN ${league.id} failed: ${error.message ?: error::class.simpleName}")
                            Result.failure(error)
                        }
                    }
                }.awaitAll()
            }
            val fetchedIds = leagues.filterIndexed { index, _ -> results[index].isSuccess }.mapTo(mutableSetOf()) { it.id }
            val fetched = results.flatMap { it.getOrNull().orEmpty() }
            // A partial round keeps the other leagues' games (and a failed league's last ones).
            val pool = if (round.full) fetched else LiveTvSportsSchedule.merge(previous.events, fetched, fetchedIds)
            val events = pool
                .filter { event ->
                    when (event.state) {
                        LiveTvSportsState.Live -> true
                        LiveTvSportsState.Upcoming -> event.startMillis - nowMillis <= 48 * HOUR_MILLIS
                        LiveTvSportsState.Finished -> nowMillis - event.startMillis <= 18 * HOUR_MILLIS
                    }
                }
                .distinctBy { "${it.league.id}:${it.id}" }
                .sortedWith(liveTvSportsEventOrder)
            val allFailed = results.isNotEmpty() && results.all { it.isFailure }
            val failures = results.mapIndexedNotNull { index, result ->
                result.exceptionOrNull()?.let { "${leagues[index].label}: ${it.message ?: it::class.simpleName}" }
            }
            val rawCount = fetched.size
            InAppLogger.info(
                SPORTS_LOG_TAG,
                "ESPN ${if (round.full) "full" else "busy"} refresh (${leagues.joinToString(",") { it.id }}): " +
                    "${events.size} shown, $rawCount parsed, ${failures.size} leagues failed, range=${range.range}",
            )
            if (!round.full) {
                // Between full rounds a failure keeps what's shown, without an error.
                _uiState.value = previous.copy(
                    isLoading = false,
                    events = if (allFailed) previous.events else events,
                    updatedAtMillis = nowMillis,
                )
                return@launch
            }
            val emptyReason = when {
                events.isNotEmpty() -> null
                failures.isNotEmpty() -> failures.take(3).joinToString("\n")
                else -> null
            }
            _uiState.value = LiveTvSportsUiState(
                isLoading = false,
                hasLoaded = true,
                errorMessage = emptyReason ?: if (allFailed) results.first().exceptionOrNull()?.message ?: "Network error" else null,
                events = if (allFailed) previous.events else events,
                updatedAtMillis = nowMillis,
            )
        }
    }

    private suspend fun fetchLeague(league: LiveTvSportsLeague, dates: LiveTvSportsDates): List<LiveTvSportsEvent> {
        val base = "https://site.api.espn.com/apis/site/v2/sports/${league.path}/scoreboard"
        var lastError: Throwable? = null
        suspend fun attempt(url: String): List<LiveTvSportsEvent>? = try {
            fetchScoreboard(league, url)
        } catch (error: CancellationException) {
            throw error
        } catch (error: Throwable) {
            lastError = error
            InAppLogger.warn(SPORTS_LOG_TAG, "ESPN ${league.id} ${error.message ?: error::class.simpleName} for $url")
            null
        }

        val extra = if (league.query.isEmpty()) "" else "&${league.query}"
        attempt("$base?dates=${dates.range}&limit=1000$extra")?.takeIf { it.isNotEmpty() }?.let { return it }

        val perDay = mutableListOf<LiveTvSportsEvent>()
        var anyDaySucceeded = false
        for (day in dates.days) {
            attempt("$base?dates=$day$extra")?.let { events ->
                anyDaySucceeded = true
                perDay += events
            }
        }
        if (perDay.isNotEmpty()) return perDay

        attempt(if (league.query.isEmpty()) base else "$base?${league.query}")?.let { return it }
        if (anyDaySucceeded) return emptyList()
        throw lastError ?: IllegalStateException("No scoreboard response")
    }

    private suspend fun fetchScoreboard(league: LiveTvSportsLeague, url: String): List<LiveTvSportsEvent> {
        val text = httpGetTextWithHeaders(url, headers)
        val root = json.parseToJsonElement(text) as? JsonObject ?: return emptyList()
        val raw = root.arr("events")
        var firstFailure: String? = null
        val parsed = raw.mapNotNull { element ->
            val event = element as? JsonObject ?: return@mapNotNull null
            runCatching { parseEvent(event, league) }
                .onFailure { if (firstFailure == null) firstFailure = it.message ?: it::class.simpleName }
                .getOrNull()
        }
        if (raw.isNotEmpty() && parsed.isEmpty()) {
            val reason = firstFailure?.let { failure -> " ($failure)" }.orEmpty()
            error("0 of " + raw.size + " events readable" + reason)
        }
        return parsed
    }

    private fun parseEvent(event: JsonObject, league: LiveTvSportsLeague): LiveTvSportsEvent? {
        val id = event.str("id") ?: return null
        val rawDate = event.str("date")
        val startMillis = rawDate?.let(::parseEspnDate) ?: error("unreadable date: " + rawDate)
        val statusType = (event.obj("status") ?: event.arr("competitions").firstObj()?.obj("status"))?.obj("type")
        val state = when (statusType?.str("state")) {
            "in" -> LiveTvSportsState.Live
            "post" -> LiveTvSportsState.Finished
            else -> LiveTvSportsState.Upcoming
        }
        val competitions = event.arr("competitions").mapNotNull { it as? JsonObject }
        val competition = if (league.id == "ufc") competitions.lastOrNull() else competitions.firstOrNull()
        val competitors = competition?.arr("competitors").orEmpty().mapNotNull { element ->
            val item = element as? JsonObject ?: return@mapNotNull null
            val team = item.obj("team")
            val athlete = item.obj("athlete")
            val name = team?.str("displayName") ?: athlete?.str("displayName") ?: return@mapNotNull null
            LiveTvSportsCompetitor(
                name = name,
                shortName = team?.str("shortDisplayName") ?: athlete?.str("shortName") ?: name,
                logoUrl = team?.str("logo") ?: athlete?.obj("flag")?.str("href"),
                score = item.str("score"),
                isHome = item.str("homeAway") == "home",
                isWinner = (item["winner"] as? JsonPrimitive)?.contentOrNull == "true",
                abbreviation = team?.str("abbreviation").orEmpty(),
                color = team?.str("color"),
            )
        }.sortedBy { if (it.isHome) 1 else 0 }
        val broadcasts = buildList {
            competitions.forEach { comp ->
                comp.arr("broadcasts").forEach { broadcast ->
                    (broadcast as? JsonObject)?.arr("names")?.forEach { name ->
                        (name as? JsonPrimitive)?.contentOrNull?.let(::add)
                    }
                }
                comp.arr("geoBroadcasts").forEach { broadcast ->
                    (broadcast as? JsonObject)?.obj("media")?.str("shortName")?.let(::add)
                }
            }
        }.map(String::trim).filter(String::isNotBlank).distinctBy(String::lowercase)
        return LiveTvSportsEvent(
            id = id,
            league = league,
            name = event.str("name") ?: event.str("shortName") ?: competitors.joinToString(" vs ") { it.name },
            startMillis = startMillis,
            state = state,
            statusDetail = statusType?.str("shortDetail") ?: statusType?.str("detail").orEmpty(),
            competitors = competitors,
            broadcasts = broadcasts,
        )
    }
}

private const val HOUR_MILLIS = 60L * 60L * 1000L
private const val SPORTS_LOG_TAG = "LiveTvSports"

internal val liveTvSportsEventOrder = Comparator<LiveTvSportsEvent> { a, b ->
    val rank = { event: LiveTvSportsEvent ->
        when (event.state) {
            LiveTvSportsState.Live -> 0
            LiveTvSportsState.Upcoming -> 1
            LiveTvSportsState.Finished -> 2
        }
    }
    val byRank = rank(a).compareTo(rank(b))
    when {
        byRank != 0 -> byRank
        a.state == LiveTvSportsState.Finished -> b.startMillis.compareTo(a.startMillis)
        else -> a.startMillis.compareTo(b.startMillis)
    }
}

internal class LiveTvSportsDates(val range: String, val days: List<String>)

/**
 * ESPN scoreboards are keyed by US Eastern calendar days. Covers yesterday through the day after
 * tomorrow, in Eastern time (fixed UTC-5; the one-hour DST error only shifts the window edges).
 */
private fun espnDates(nowMillis: Long): LiveTvSportsDates {
    val easternOffsetMillis = -5 * HOUR_MILLIS
    fun ymd(millis: Long): String {
        val date = Instant.fromEpochMilliseconds(millis + easternOffsetMillis).toLocalDateTime(TimeZone.UTC).date
        return "${date.year}${date.monthNumber.toString().padStart(2, '0')}${date.dayOfMonth.toString().padStart(2, '0')}"
    }
    val days = (-1..2).map { offset -> ymd(nowMillis + offset * 24 * HOUR_MILLIS) }
    return LiveTvSportsDates(range = "${days.first()}-${days.last()}", days = days)
}

private val espnDateRegex = Regex("""(\d{4})-(\d{2})-(\d{2})T(\d{2}):(\d{2})(?::(\d{2}))?""")

private fun parseEspnDate(value: String): Long? {
    val match = espnDateRegex.find(value) ?: return null
    val g = match.groupValues
    val year = g[1].toInt()
    val month = g[2].toInt()
    val day = g[3].toInt()
    val hour = g[4].toInt()
    val minute = g[5].toInt()
    val second = g.getOrNull(6)?.toIntOrNull() ?: 0
    val y = if (month <= 2) year - 1 else year
    val era = (if (y >= 0) y else y - 399) / 400
    val yoe = y - era * 400
    val mp = if (month > 2) month - 3 else month + 9
    val doy = (153 * mp + 2) / 5 + day - 1
    val doe = yoe * 365 + yoe / 4 - yoe / 100 + doy
    val days = era * 146097L + doe - 719468L
    return ((days * 24 + hour) * 60 + minute) * 60_000L + second * 1000L
}

private fun JsonObject.str(key: String) = (this[key] as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf(String::isNotBlank)
private fun JsonObject.obj(key: String) = this[key] as? JsonObject
private fun JsonObject.arr(key: String): List<JsonElement> = (this[key] as? JsonArray)?.toList().orEmpty()
private fun List<JsonElement>.firstObj() = firstOrNull() as? JsonObject

// ---------------------------------------------------------------------------------------------
// Channel matching
// ---------------------------------------------------------------------------------------------

private val channelNoiseTokens = setOf(
    "hd", "fhd", "uhd", "sd", "4k", "8k", "hevc", "h265", "h264", "1080p", "720p", "50fps", "60fps",
    "raw", "vip", "backup", "live", "tv",
)

internal fun normalizeSportsName(value: String): String =
    value.lowercase()
        .replace(Regex("[^\\p{L}\\p{N}]+"), " ")
        .split(' ')
        .filter { it.isNotBlank() && it !in channelNoiseTokens }
        .joinToString(" ")

/**
 * Finds playlist channels that probably carry [event]: channels named after both teams (event
 * channels many providers create per match) rank first, then channels whose name matches one of
 * ESPN's broadcaster names as a whole-word sequence.
 *
 * Total Eclipse (2026-12-03, as on the Apple TVs): [height] gives a channel's learned picture
 * height (null when it never played here); among channels that match equally well, 4K, 1080p,
 * 720p, unknown, then SD.
 */
internal fun matchSportsChannels(
    event: LiveTvSportsEvent,
    channels: List<Pair<LiveTvChannel, String>>,
    limit: Int = 8,
    height: (LiveTvChannel) -> Int? = { null },
): List<LiveTvChannel> {
    val teamKeys = event.competitors
        .map { normalizeSportsName(it.shortName).ifBlank { normalizeSportsName(it.name) } }
        .filter { it.length >= 3 }
    val broadcastKeys = event.broadcasts.map(::normalizeSportsName).filter { it.length >= 3 }
    if (teamKeys.size < 2 && broadcastKeys.isEmpty()) return emptyList()
    return channels.asSequence()
        .mapNotNull { (channel, normalized) ->
            val padded = " $normalized "
            val score = when {
                teamKeys.size >= 2 && teamKeys.all { padded.contains(" $it ") } -> 3
                broadcastKeys.any { it == normalized } -> 2
                broadcastKeys.any { padded.contains(" $it ") } -> 1
                else -> 0
            }
            if (score > 0) Triple(channel, score, LiveTvChannelQuality.rank(height(channel))) else null
        }
        .sortedWith(
            compareByDescending<Triple<LiveTvChannel, Int, Int>> { it.second }
                .thenByDescending { it.third }
                .thenBy { it.first.name.length },
        )
        .take(limit)
        .map { it.first }
        .toList()
}

// ---------------------------------------------------------------------------------------------
// UI
// ---------------------------------------------------------------------------------------------

@Composable
internal fun LiveTvSportsControls(
    allLabel: String,
    liveLabel: String,
    leagues: List<LiveTvSportsLeague>,
    hasLive: Boolean,
    selectedFilter: String,
    counts: Map<String, Int>,
    onFilterSelected: (String) -> Unit,
    hasMyTeams: Boolean = false,
    hideScores: Boolean = false,
    onHideScoresChange: ((Boolean) -> Unit)? = null,
    gameAlertsOn: Boolean = true,
    onGameAlertsChange: ((Boolean) -> Unit)? = null,
) {
    val tokens = MaterialTheme.nuvio
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(NuvioTokens.Space.s8),
        ) {
            // Total Eclipse: your teams first.
            if (hasMyTeams) {
                LiveTvPanelFilterChip(
                    label = "My Teams",
                    selected = selectedFilter == LIVE_TV_SPORTS_FILTER_MINE,
                    onClick = { onFilterSelected(LIVE_TV_SPORTS_FILTER_MINE) },
                    count = counts[LIVE_TV_SPORTS_FILTER_MINE],
                )
            }
            LiveTvPanelFilterChip(
                label = allLabel,
                selected = selectedFilter == LIVE_TV_SPORTS_FILTER_ALL,
                onClick = { onFilterSelected(LIVE_TV_SPORTS_FILTER_ALL) },
                count = counts[LIVE_TV_SPORTS_FILTER_ALL],
            )
            if (hasLive) {
                LiveTvPanelFilterChip(
                    label = liveLabel,
                    selected = selectedFilter == LIVE_TV_SPORTS_FILTER_LIVE,
                    onClick = { onFilterSelected(LIVE_TV_SPORTS_FILTER_LIVE) },
                    count = counts[LIVE_TV_SPORTS_FILTER_LIVE],
                )
            }
            leagues.forEach { league ->
                LiveTvPanelFilterChip(
                    label = league.label,
                    selected = selectedFilter == league.id,
                    onClick = { onFilterSelected(league.id) },
                    count = counts[league.id],
                )
            }
        }
        // Total Eclipse: alerts before your teams' games (shown once you follow a team).
        if (onGameAlertsChange != null) {
            Icon(
                imageVector = if (gameAlertsOn) Icons.Rounded.Notifications else Icons.Rounded.NotificationsOff,
                contentDescription = if (gameAlertsOn) "Turn off game alerts" else "Turn on game alerts",
                tint = if (gameAlertsOn) tokens.colors.accent else tokens.colors.textMuted,
                modifier = Modifier
                    .padding(start = 4.dp)
                    .clip(CircleShape)
                    .clickable { onGameAlertsChange(!gameAlertsOn) }
                    .padding(8.dp)
                    .size(20.dp),
            )
        }
        // Total Eclipse: Hide Scores keeps results off the screen until you want them.
        if (onHideScoresChange != null) {
            Icon(
                imageVector = if (hideScores) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                contentDescription = if (hideScores) "Show scores" else "Hide scores",
                tint = if (hideScores) tokens.colors.accent else tokens.colors.textMuted,
                modifier = Modifier
                    .padding(start = 8.dp)
                    .clip(CircleShape)
                    .clickable { onHideScoresChange(!hideScores) }
                    .padding(8.dp)
                    .size(20.dp),
            )
        }
    }
}

internal const val LIVE_TV_SPORTS_FILTER_ALL = "all"
internal const val LIVE_TV_SPORTS_FILTER_LIVE = "live"
internal const val LIVE_TV_SPORTS_FILTER_MINE = "mine"

internal fun LazyListScope.liveTvSportsList(
    events: List<LiveTvSportsEvent>,
    matchedChannels: Map<String, List<LiveTvChannel>>,
    nowMillis: Long,
    onChannelClick: (LiveTvChannel) -> Unit,
    followedTeams: Set<String> = emptySet(),
    hideScores: Boolean = false,
    onToggleTeam: ((LiveTvSportsLeague, String) -> Unit)? = null,
    qualityLabels: Map<String, String> = emptyMap(),
) {
    items(events, key = { "sports:${it.league.id}:${it.id}" }) { event ->
        LiveTvSportsEventCard(
            event = event,
            channels = matchedChannels["${event.league.id}:${event.id}"].orEmpty(),
            nowMillis = nowMillis,
            onChannelClick = onChannelClick,
            followedTeams = followedTeams,
            hideScores = hideScores,
            onToggleTeam = onToggleTeam,
            qualityLabels = qualityLabels,
        )
    }
}

@Composable
private fun LiveTvSportsEventCard(
    event: LiveTvSportsEvent,
    channels: List<LiveTvChannel>,
    nowMillis: Long,
    onChannelClick: (LiveTvChannel) -> Unit,
    followedTeams: Set<String> = emptySet(),
    hideScores: Boolean = false,
    onToggleTeam: ((LiveTvSportsLeague, String) -> Unit)? = null,
    qualityLabels: Map<String, String> = emptyMap(),
) {
    val tokens = MaterialTheme.nuvio
    Surface(
        modifier = Modifier.fillMaxWidth(),
        onClick = { channels.firstOrNull()?.let(onChannelClick) },
        enabled = channels.isNotEmpty(),
        color = tokens.colors.surface,
        shape = tokens.shapes.compactCard,
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = event.league.label,
                    style = MaterialTheme.typography.labelMedium,
                    color = tokens.colors.textMuted,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                LiveTvSportsStatus(event = event, nowMillis = nowMillis, hideScores = hideScores)
            }
            if (event.competitors.size >= 2) {
                event.competitors.forEach { competitor ->
                    LiveTvSportsCompetitorRow(
                        competitor = competitor,
                        showScore = event.state != LiveTvSportsState.Upcoming && !hideScores,
                        dimmed = !hideScores && event.state == LiveTvSportsState.Finished &&
                            event.competitors.any { it.isWinner } && !competitor.isWinner,
                        showWinner = !hideScores,
                        followed = com.nuvio.app.totaleclipse.TotalEclipseSportsPrefs.key(event.league.id, competitor.name) in followedTeams,
                        onToggleFollow = onToggleTeam?.let { toggle -> { toggle(event.league, competitor.name) } },
                    )
                }
            } else {
                Text(
                    text = event.name,
                    style = MaterialTheme.typography.titleSmall,
                    color = tokens.colors.textPrimary,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            if (event.broadcasts.isNotEmpty()) {
                Text(
                    text = stringResource(Res.string.live_tv_sports_broadcast, event.broadcasts.joinToString(", ")),
                    style = MaterialTheme.typography.bodySmall,
                    color = tokens.colors.textMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (channels.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(NuvioTokens.Space.s8),
                ) {
                    channels.forEach { channel ->
                        LiveTvSportsChannelChip(
                            channel = channel,
                            quality = qualityLabels[channel.id],
                            onClick = { onChannelClick(channel) },
                        )
                    }
                }
            } else if (event.state != LiveTvSportsState.Finished) {
                Text(
                    text = stringResource(Res.string.live_tv_sports_no_channels),
                    style = MaterialTheme.typography.bodySmall,
                    color = tokens.colors.textMuted.copy(alpha = 0.7f),
                )
            }
        }
    }
}

@Composable
private fun LiveTvSportsStatus(event: LiveTvSportsEvent, nowMillis: Long, hideScores: Boolean = false) {
    val tokens = MaterialTheme.nuvio
    when (event.state) {
        LiveTvSportsState.Live -> Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = stringResource(Res.string.live_tv_sports_live_badge),
                style = MaterialTheme.typography.labelSmall,
                color = Color.White,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .clip(RoundedCornerShape(4.dp))
                    .background(Color(0xFFE53935))
                    .padding(horizontal = 6.dp, vertical = 2.dp),
            )
            if (event.statusDetail.isNotBlank() && !hideScores) {
                Text(
                    text = event.statusDetail,
                    style = MaterialTheme.typography.labelMedium,
                    color = tokens.colors.textSecondary,
                    maxLines = 1,
                )
            }
        }

        LiveTvSportsState.Upcoming -> Text(
            text = formatSportsStart(event.startMillis, nowMillis),
            style = MaterialTheme.typography.labelMedium,
            color = tokens.colors.accent,
            fontWeight = FontWeight.SemiBold,
        )

        LiveTvSportsState.Finished -> Text(
            // Total Eclipse: with Hide Scores, just "Final" (some statuses carry the result).
            text = if (hideScores) "Final" else event.statusDetail.ifBlank { formatSportsStart(event.startMillis, nowMillis) },
            style = MaterialTheme.typography.labelMedium,
            color = tokens.colors.textMuted,
        )
    }
}

private fun formatSportsStart(startMillis: Long, nowMillis: Long): String {
    val zone = TimeZone.currentSystemDefault()
    val start = Instant.fromEpochMilliseconds(startMillis).toLocalDateTime(zone)
    val today = Instant.fromEpochMilliseconds(nowMillis).toLocalDateTime(zone).date
    val time = formatLiveTvEpgTime(startMillis)
    return if (start.date == today) {
        time
    } else {
        "${start.dayOfMonth.toString().padStart(2, '0')}/${start.monthNumber.toString().padStart(2, '0')} $time"
    }
}

@Composable
private fun LiveTvSportsCompetitorRow(
    competitor: LiveTvSportsCompetitor,
    showScore: Boolean,
    dimmed: Boolean,
    showWinner: Boolean = true,
    followed: Boolean = false,
    onToggleFollow: (() -> Unit)? = null,
) {
    val tokens = MaterialTheme.nuvio
    val textColor = if (dimmed) tokens.colors.textMuted else tokens.colors.textPrimary
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        LiveTvTeamLogo(competitor = competitor, size = 26.dp)
        Text(
            text = competitor.name,
            style = MaterialTheme.typography.titleSmall,
            color = textColor,
            fontWeight = if (competitor.isWinner && showWinner) FontWeight.Bold else FontWeight.Medium,
            modifier = Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (showScore && !competitor.score.isNullOrBlank()) {
            Text(
                text = competitor.score,
                style = MaterialTheme.typography.titleMedium,
                color = textColor,
                fontWeight = FontWeight.Bold,
            )
        }
        // Total Eclipse: follow a team with its star.
        if (onToggleFollow != null) {
            Icon(
                imageVector = if (followed) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                contentDescription = if (followed) "Unfollow ${competitor.name}" else "Follow ${competitor.name}",
                tint = if (followed) Color(0xFFFFC107) else tokens.colors.textMuted.copy(alpha = 0.6f),
                modifier = Modifier
                    .clip(CircleShape)
                    .clickable(onClick = onToggleFollow)
                    .padding(4.dp)
                    .size(20.dp),
            )
        }
    }
}

@Composable
private fun LiveTvSportsChannelChip(
    channel: LiveTvChannel,
    onClick: () -> Unit,
    quality: String? = null,
) {
    val tokens = MaterialTheme.nuvio
    Row(
        modifier = Modifier
            .clip(tokens.shapes.chip)
            .background(tokens.colors.overlaySelected)
            .clickable(onClick = onClick)
            .padding(start = 6.dp, end = 12.dp, top = 5.dp, bottom = 5.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(24.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(tokens.colors.surfaceCard),
            contentAlignment = Alignment.Center,
        ) {
            if (!channel.logoUrl.isNullOrBlank()) {
                AsyncImage(
                    model = channel.logoUrl,
                    contentDescription = null,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(2.dp),
                    contentScale = ContentScale.Fit,
                )
            } else {
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = null,
                    tint = tokens.colors.accent,
                    modifier = Modifier.size(14.dp),
                )
            }
        }
        Text(
            text = channel.name,
            style = MaterialTheme.typography.labelLarge,
            color = tokens.colors.accent,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
        )
        // Total Eclipse (2026-12-03, as on the Apple TVs): the picture size seen when it last
        // played here (none if never), an outlined pill like the guide's tags.
        if (quality != null) {
            Text(
                text = quality,
                style = MaterialTheme.typography.labelSmall,
                color = tokens.colors.textSecondary,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                modifier = Modifier
                    .border(1.dp, tokens.colors.textMuted.copy(alpha = 0.6f), RoundedCornerShape(4.dp))
                    .padding(horizontal = 5.dp, vertical = 1.dp),
            )
        }
    }
}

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
