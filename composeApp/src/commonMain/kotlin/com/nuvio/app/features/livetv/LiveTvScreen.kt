package com.nuvio.app.features.livetv

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.tween
import androidx.compose.ui.graphics.graphicsLayer
import com.nuvio.app.features.home.PosterShape
import com.nuvio.app.features.home.MetaPreview
import com.nuvio.app.core.ui.NuvioToastController
import nuvio.composeapp.generated.resources.live_tv_refresh_channels_done
import nuvio.composeapp.generated.resources.live_tv_recently_watched
import nuvio.composeapp.generated.resources.live_tv_refresh_done
import nuvio.composeapp.generated.resources.live_tv_refresh_failed
import org.jetbrains.compose.resources.getString
import com.nuvio.app.core.ui.awaitNuvioBottomSheetRemoval
import com.nuvio.app.core.ui.nuvioScreenSideBleed
import androidx.compose.ui.input.pointer.pointerInput
import com.nuvio.app.core.ui.background.appBackgroundCover
import com.nuvio.app.core.ui.background.appGlassBackdrop
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.LiveTv
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.nuvio.app.core.ui.LocalDynamicArtworkBackgroundActive
import com.nuvio.app.core.ui.ScreenActivityEffect
import com.nuvio.app.core.ui.NuvioIconActionButton
import com.nuvio.app.core.ui.NuvioInputField
import com.nuvio.app.core.ui.NuvioScreen
import com.nuvio.app.core.ui.NuvioScreenHeader
import com.nuvio.app.core.ui.NuvioTokens
import com.nuvio.app.core.ui.nuvio
import com.nuvio.app.core.ui.nuvioPlatformExtraTopPadding
import com.nuvio.app.features.home.components.HomeEmptyStateCard
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.action_retry
import nuvio.composeapp.generated.resources.live_tv_button_continue
import nuvio.composeapp.generated.resources.live_tv_categories
import nuvio.composeapp.generated.resources.live_tv_category_channel_count
import nuvio.composeapp.generated.resources.live_tv_empty_message
import nuvio.composeapp.generated.resources.live_tv_empty_title
import nuvio.composeapp.generated.resources.live_tv_filter_choose_category
import nuvio.composeapp.generated.resources.live_tv_filter_favorites
import nuvio.composeapp.generated.resources.live_tv_group_all_channels
import nuvio.composeapp.generated.resources.live_tv_group_uncategorized
import nuvio.composeapp.generated.resources.live_tv_last_watched_title
import nuvio.composeapp.generated.resources.live_tv_load_failed
import nuvio.composeapp.generated.resources.live_tv_no_matching_channels_message
import nuvio.composeapp.generated.resources.live_tv_no_matching_channels_title
import nuvio.composeapp.generated.resources.live_tv_sports_hub_add_playlist
import nuvio.composeapp.generated.resources.live_tv_search_placeholder
import nuvio.composeapp.generated.resources.live_tv_title
import nuvio.composeapp.generated.resources.live_tv_action_clear_recents
import nuvio.composeapp.generated.resources.live_tv_action_search
import nuvio.composeapp.generated.resources.live_tv_action_grid_view
import nuvio.composeapp.generated.resources.live_tv_action_list_view
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.ViewList
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.aspectRatio
import nuvio.composeapp.generated.resources.live_tv_filter_recents
import nuvio.composeapp.generated.resources.live_tv_section_channels
import nuvio.composeapp.generated.resources.live_tv_guide_empty_message
import nuvio.composeapp.generated.resources.live_tv_guide_empty_title
import nuvio.composeapp.generated.resources.live_tv_on_demand_empty_message
import nuvio.composeapp.generated.resources.live_tv_on_demand_empty_title
import nuvio.composeapp.generated.resources.live_tv_on_demand_load_failed
import nuvio.composeapp.generated.resources.live_tv_on_demand_movies
import nuvio.composeapp.generated.resources.live_tv_on_demand_search_placeholder
import nuvio.composeapp.generated.resources.live_tv_on_demand_series
import nuvio.composeapp.generated.resources.live_tv_on_demand_unavailable_message
import nuvio.composeapp.generated.resources.live_tv_on_demand_unavailable_title
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import nuvio.composeapp.generated.resources.live_tv_section_guide
import nuvio.composeapp.generated.resources.live_tv_section_on_demand
import nuvio.composeapp.generated.resources.live_tv_section_sports_hub
import nuvio.composeapp.generated.resources.live_tv_sports_hub_show_scores
import nuvio.composeapp.generated.resources.live_tv_sports_hub_hide_scores
import nuvio.composeapp.generated.resources.live_tv_sports_hub_pick_teams
import nuvio.composeapp.generated.resources.collections_tab_all
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun LiveTvScreen(
    modifier: Modifier = Modifier,
    scrollToTopRequests: Flow<Unit> = emptyFlow(),
    onChannelClick: (LiveTvChannel) -> Unit,
    onVodClick: (LiveTvVodPlayback) -> Unit = {},
    onSportsEventClick: (MetaPreview) -> Unit = {},
    onSportsStreamsClick: (LiveTvSportsAddonEvent) -> Unit = {},
    onSportsStreamPlay: (LiveTvSportsStreamPlayback) -> Unit = {},
    onAddPlaylistClick: () -> Unit = {},
) {
    val uiState by remember {
        LiveTvRepository.ensureChannelsLoaded()
        LiveTvRepository.uiState
    }.collectAsStateWithLifecycle()
    val screenScope = rememberCoroutineScope()
    fun playAfterSheet(play: () -> Unit) {
        screenScope.launch {
            awaitNuvioBottomSheetRemoval()
            play()
        }
    }
    val listState = rememberLazyListState()
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var isSearchVisible by rememberSaveable { mutableStateOf(false) }
    var selectedSection by rememberSaveable { mutableStateOf(LiveTvSection.Channels) }
    val section = if (uiState.isSportsHubOnly) LiveTvSection.Sports else selectedSection
    var filterMode by rememberSaveable { mutableStateOf(LiveTvChannelFilterMode.All) }
    // Total Eclipse: "Sports On Now" etc. (by what's airing), on top of All.
    var onNowFilterName by rememberSaveable { mutableStateOf<String?>(null) }
    val onNowFilter = onNowFilterName?.let { name -> LiveTvOnNowFilter.entries.firstOrNull { it.name == name } }
    var selectedCategoryName by rememberSaveable { mutableStateOf<String?>(null) }
    var guideChannelId by rememberSaveable { mutableStateOf<String?>(null) }
    var guideFocusStart by rememberSaveable { mutableStateOf<Long?>(null) }
    val epgNowMillis = rememberLiveTvEpgNowMillis()
    val guideScrollState = rememberScrollState()
    val guideDensity = LocalDensity.current
    // Total Eclipse: Jump To moves the guide to [guideJumpMillis]; null is now.
    var guideJumpMillis by remember { mutableStateOf<Long?>(null) }
    if (guideJumpMillis != null && guideJumpMillis!! <= epgNowMillis) guideJumpMillis = null
    val guideShownMillis = guideJumpMillis ?: epgNowMillis
    val guideWindowStart = remember(epgNowMillis / LIVE_TV_GUIDE_SLOT_MILLIS, guideJumpMillis) {
        liveTvGuideWindowStart(guideJumpMillis ?: epgNowMillis)
    }
    var vodKind by rememberSaveable { mutableStateOf(LiveTvVodKind.Movies) }
    var vodCategoryId by rememberSaveable { mutableStateOf<String?>(null) }
    var seriesSheetItemId by rememberSaveable { mutableStateOf<String?>(null) }
    val sportsState by LiveTvSportsRepository.uiState.collectAsStateWithLifecycle()
    val onDemandState by LiveTvOnDemandRepository.uiState.collectAsStateWithLifecycle()

    val allChannelsLabel = stringResource(Res.string.live_tv_group_all_channels)
    val favoritesLabel = stringResource(Res.string.live_tv_filter_favorites)
    val uncategorizedLabel = stringResource(Res.string.live_tv_group_uncategorized)
    val chooseCategoryLabel = stringResource(Res.string.live_tv_filter_choose_category)

    val categoryOptions = remember(
        uiState.channels,
        allChannelsLabel,
        favoritesLabel,
        uncategorizedLabel,
    ) {
        buildLiveTvCategoryFilterOptions(
            channels = uiState.channels,
            allChannelsLabel = allChannelsLabel,
            favoritesLabel = favoritesLabel,
            uncategorizedLabel = uncategorizedLabel,
        )
    }

    val visibleChannels = remember(
        uiState.channels,
        uiState.favoriteChannelIds,
        uiState.recentChannelIds,
        filterMode,
        selectedCategoryName,
        searchQuery,
        uncategorizedLabel,
        categoryOptions,
        onNowFilter,
        uiState.epgPrograms,
        // Total Eclipse: the clock matters only to On Now filters.
        if (onNowFilter != null) guideShownMillis / 60_000L else 0L,
    ) {
        // Total Eclipse: as on the TVs, a search covers every channel whatever chip is selected.
        val searching = searchQuery.isNotBlank()
        val filtered = filterLiveTvChannels(
            channels = uiState.channels,
            favoriteChannelIds = uiState.favoriteChannelIds,
            recentChannelIds = uiState.recentChannelIds,
            filterMode = if (searching) LiveTvChannelFilterMode.All else filterMode,
            selectedCategoryName = if (searching) null else selectedCategoryName,
            searchQuery = searchQuery,
            uncategorizedGroupName = uncategorizedLabel,
            epgPrograms = uiState.epgPrograms,
        )
        if (searching) filtered
        else if (onNowFilter == null) {
            // Total Eclipse: All Channels in category order, as the chips are; event slots last.
            if (filterMode != LiveTvChannelFilterMode.All || searchQuery.isNotBlank()) filtered
            else {
                val ranks = categoryOptions.filter { it.mode == LiveTvChannelFilterMode.Category }
                    .mapIndexedNotNull { index, option -> option.categoryName?.lowercase()?.let { it to index } }.toMap()
                filtered.sortedBy { channel ->
                    if (channel.group == com.nuvio.app.totaleclipse.TotalEclipseLiveGroups.LIVE_EVENTS) Int.MAX_VALUE
                    else ranks[channel.group?.takeIf { it.isNotBlank() }?.lowercase()] ?: (Int.MAX_VALUE - 1)
                }
            }
        }
        else liveTvOnNow(filtered, uiState.epgPrograms, onNowFilter, guideShownMillis, uiState.favoriteChannelIds + uiState.recentChannelIds)
    }
    // Total Eclipse: On Now chips that have channels right now (at the time the guide shows).
    // Worked out away from the main thread: five passes over every channel's programmes.
    val onNowCounts by androidx.compose.runtime.produceState(
        emptyMap<LiveTvOnNowFilter, Int>(),
        uiState.channels, uiState.epgPrograms, guideShownMillis / 60_000L, uiState.favoriteChannelIds, uiState.recentChannelIds,
    ) {
        val channels = uiState.channels
        val programs = uiState.epgPrograms
        val at = guideShownMillis
        val watched = uiState.favoriteChannelIds + uiState.recentChannelIds
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            LiveTvOnNowFilter.entries.associateWith { liveTvOnNow(channels, programs, it, at, watched).size }
                .filterValues { it > 0 }
        }
    }

    val lastWatchedChannel = remember(uiState.channels, uiState.lastWatchedChannelId) {
        uiState.lastWatchedChannelId?.let { channelId ->
            uiState.channels.firstOrNull { it.id == channelId }
        }
    }

    val hasRecents = remember(uiState.channels, uiState.recentChannelIds) {
        val ids = uiState.recentChannelIds.toSet()
        ids.isNotEmpty() && uiState.channels.any { it.id in ids }
    }
    val hasFavorites = remember(uiState.channels, uiState.favoriteChannelIds) {
        uiState.favoriteChannelIds.isNotEmpty() &&
            uiState.channels.any { it.id in uiState.favoriteChannelIds }
    }
    val categoryChips = remember(categoryOptions, uiState.channels, uncategorizedLabel) {
        val hasUncategorized = uiState.channels.any { it.group.isNullOrBlank() }
        categoryOptions
            .filter { it.mode == LiveTvChannelFilterMode.Category }
            .filter { hasUncategorized || it.categoryName != uncategorizedLabel }
            .mapNotNull { it.categoryName }
    }

    // Total Eclipse: Live TV opens on Recently Watched, as on the Apple TVs; without any, on
    // Favorites, then the first category. Once per profile; after that it's your choice.
    val liveProfile = com.nuvio.app.features.profiles.ProfileRepository.state.collectAsStateWithLifecycle().value.activeProfile?.profileIndex ?: 0
    var confirmClearRecents by remember { mutableStateOf(false) }
    var openedForProfile by rememberSaveable { mutableStateOf(-1) }
    LaunchedEffect(liveProfile, uiState.channels.isNotEmpty(), hasRecents, hasFavorites, categoryChips) {
        if (openedForProfile == liveProfile || uiState.channels.isEmpty()) return@LaunchedEffect
        openedForProfile = liveProfile
        onNowFilterName = null
        // Total Eclipse: "Open Live TV Here" on the TVs wins when that category is here.
        val start = com.nuvio.app.totaleclipse.TotalEclipseLiveLayout.start()
        val startCategory = (start as? com.nuvio.app.totaleclipse.TotalEclipseLiveLayout.Start.Category)?.title
            ?.let { title -> categoryChips.firstOrNull { it.equals(title, ignoreCase = true) } }
        when {
            startCategory != null -> {
                selectedCategoryName = startCategory
                filterMode = LiveTvChannelFilterMode.Category
            }
            start == com.nuvio.app.totaleclipse.TotalEclipseLiveLayout.Start.Recents && hasRecents -> filterMode = LiveTvChannelFilterMode.Recents
            start == com.nuvio.app.totaleclipse.TotalEclipseLiveLayout.Start.Favorites && hasFavorites -> filterMode = LiveTvChannelFilterMode.Favorites
            start == com.nuvio.app.totaleclipse.TotalEclipseLiveLayout.Start.All -> filterMode = LiveTvChannelFilterMode.All
            hasRecents -> filterMode = LiveTvChannelFilterMode.Recents
            hasFavorites -> filterMode = LiveTvChannelFilterMode.Favorites
            categoryChips.isNotEmpty() -> {
                selectedCategoryName = categoryChips.first()
                filterMode = LiveTvChannelFilterMode.Category
            }
            else -> filterMode = LiveTvChannelFilterMode.All
        }
    }

    LaunchedEffect(hasRecents, hasFavorites, filterMode) {
        if ((filterMode == LiveTvChannelFilterMode.Recents && !hasRecents) ||
            (filterMode == LiveTvChannelFilterMode.Favorites && !hasFavorites)
        ) {
            selectedCategoryName = categoryChips.firstOrNull()
            filterMode = if (selectedCategoryName != null) LiveTvChannelFilterMode.Category else LiveTvChannelFilterMode.All
        }
    }

    val channelChipCounts = remember(
        uiState.channels,
        uiState.favoriteChannelIds,
        uiState.recentChannelIds,
        searchQuery,
        uncategorizedLabel,
        if (searchQuery.isNotBlank()) uiState.epgPrograms else null,
    ) {
        val searched = filterLiveTvChannels(
            channels = uiState.channels,
            favoriteChannelIds = uiState.favoriteChannelIds,
            recentChannelIds = uiState.recentChannelIds,
            filterMode = LiveTvChannelFilterMode.All,
            selectedCategoryName = null,
            searchQuery = searchQuery,
            uncategorizedGroupName = uncategorizedLabel,
            epgPrograms = uiState.epgPrograms,
        )
        val recentIds = uiState.recentChannelIds.toSet()
        LiveTvChannelChipCounts(
            all = searched.size,
            recents = searched.count { it.id in recentIds },
            favorites = searched.count { it.id in uiState.favoriteChannelIds },
            categories = searched
                .groupingBy { categoryNameForChannel(it, uncategorizedLabel).lowercase() }
                .eachCount()
                .toMutableMap()
                .also { counts ->
                    // Total Eclipse: your categories count channels only added to them too.
                    val searchedIds = searched.mapTo(HashSet()) { it.id }
                    com.nuvio.app.totaleclipse.TotalEclipseLiveLayout.customMembers.forEach { (name, ids) ->
                        val inOwn = searched.filter { categoryNameForChannel(it, uncategorizedLabel).equals(name, ignoreCase = true) }
                            .mapTo(HashSet()) { it.id }
                        counts[name.lowercase()] = (inOwn + ids.filter { it in searchedIds }).size
                    }
                },
        )
    }

    // Total Eclipse: every filter is a chip above the channels (Recents first, All Channels last),
    // so upstream's Recently Watched row and folding groups aren't shown.
    val showsAllChannels = LIVE_TV_FOLDING_GROUPS && section == LiveTvSection.Channels &&
        filterMode == LiveTvChannelFilterMode.All && searchQuery.isBlank()
    val recentChannels = remember(showsAllChannels, uiState.channels, uiState.recentChannelIds) {
        if (!showsAllChannels || uiState.recentChannelIds.isEmpty()) {
            emptyList()
        } else {
            val wanted = uiState.recentChannelIds.toSet()
            val byId = uiState.channels.filter { it.id in wanted }.associateBy { it.id }
            uiState.recentChannelIds.mapNotNull(byId::get).take(LIVE_TV_RECENT_ROW_LIMIT)
        }
    }
    val channelGroups = remember(showsAllChannels, visibleChannels, uiState.favoriteChannelIds, uncategorizedLabel, favoritesLabel) {
        if (!showsAllChannels) {
            emptyList()
        } else {
            groupLiveTvChannels(visibleChannels, uncategorizedLabel, uiState.favoriteChannelIds, favoritesLabel)
                .takeIf { it.size > 1 }
                .orEmpty()
        }
    }

    val matchingCategories = remember(categoryChips, searchQuery, channelChipCounts) {
        val normalizedQuery = searchQuery.trim().lowercase()
        if (normalizedQuery.isBlank()) {
            emptyList()
        } else {
            categoryChips
                .filter { it.lowercase().contains(normalizedQuery) }
                .map { it to (channelChipCounts.categories[it.lowercase()] ?: 0) }
                .filter { (_, count) -> count > 0 }
        }
    }

    // Total Eclipse: ✕ on each channel while Recently Watched is showing.
    val removeRecent: ((LiveTvChannel) -> Unit)? =
        if (filterMode == LiveTvChannelFilterMode.Recents) { channel -> LiveTvRepository.removeRecentChannel(channel.id) } else null
    val playChannel: (LiveTvChannel) -> Unit = { channel ->
        com.nuvio.app.totaleclipse.TotalEclipseLiveZap.setLineup(visibleChannels)
        LiveTvRepository.markChannelWatched(channel)
        onChannelClick(channel)
    }
    val playListedChannel: (LiveTvChannel) -> Unit = { channel ->
        LiveTvSportsSessions.forget(channel.id)
        playChannel(channel)
    }

    // Guide ------------------------------------------------------------------------------------
    val guideChannels = remember(visibleChannels, uiState.epgPrograms, guideWindowStart, uiState.favoriteChannelIds) {
        visibleChannels
            .filter { liveTvGuideHasPrograms(uiState.epgPrograms[it.id], guideWindowStart) }
            .sortedByDescending { it.id in uiState.favoriteChannelIds }
    }
    val guideEndMillis = remember(uiState.epgPrograms) {
        uiState.epgPrograms.values.maxOfOrNull { programs -> programs.maxOfOrNull { it.endMillis } ?: 0L } ?: 0L
    }
    LaunchedEffect(section, guideWindowStart, guideChannels.isNotEmpty()) {
        if (section != LiveTvSection.Guide || guideChannels.isEmpty()) return@LaunchedEffect
        withTimeoutOrNull(3_000L) {
            snapshotFlow { guideScrollState.maxValue }.first { it in 1 until Int.MAX_VALUE }
        }
        val minutesBeforeNow = ((guideShownMillis - guideWindowStart) / 60_000L - 15L).coerceAtLeast(0L)
        val target = with(guideDensity) { (LiveTvGuideDpPerMinute * minutesBeforeNow.toFloat()).roundToPx() }
        guideScrollState.scrollTo(target)
    }

    // Sports -----------------------------------------------------------------------------------
    // Total Eclipse: only while Live TV is on screen.
    com.nuvio.app.core.ui.ScreenActivityEffect(section) { active ->
        if (!active || section != LiveTvSection.Sports) return@ScreenActivityEffect
        while (true) {
            LiveTvSportsRepository.refreshIfStale()
            LiveTvSportsAddonRepository.refreshIfStale()
            delay(30_000L)
        }
    }
    val sportsHub = rememberLiveTvSportsHub(
        active = section == LiveTvSection.Sports,
        state = sportsState,
        channels = uiState.channels,
        epgPrograms = uiState.epgPrograms,
        nowMillis = epgNowMillis,
    )
    val openSportsAddonEvent: (LiveTvSportsAddonEvent) -> Unit = { addonEvent ->
        if (addonEvent.opensDetails) {
            onSportsEventClick(
                MetaPreview(
                    id = addonEvent.id,
                    type = addonEvent.type,
                    name = addonEvent.name,
                    poster = addonEvent.poster,
                    posterShape = if (addonEvent.landscape) PosterShape.Landscape else PosterShape.Poster,
                ),
            )
        } else {
            onSportsStreamsClick(addonEvent)
        }
    }
    // Total Eclipse (2026-12-03, as on the Apple TVs): event channels without a logo show the
    // game's two team logos. Scores already fetched are used; with such channels in the
    // lineup, one refresh when Live TV shows (the usual 30 s / 5 min staleness applies).
    val channelGames by produceState(
        initialValue = emptyMap<String, LiveTvSportsEvent>(),
        sportsState.events,
        uiState.channels,
        uiState.epgPrograms,
        epgNowMillis / 60_000L,
    ) {
        val channels = uiState.channels
        val programs = uiState.epgPrograms
        val now = epgNowMillis
        value = withContext(Dispatchers.Default) {
            liveTvChannelGames(sportsState.events, channels) { channel ->
                programs[channel.id]?.currentProgram(now)?.title
            }
        }
    }
    val hasLogolessEventChannels = remember(uiState.channels) {
        uiState.channels.any {
            it.logoUrl.isNullOrBlank() && it.group == com.nuvio.app.totaleclipse.TotalEclipseLiveGroups.LIVE_EVENTS
        }
    }
    com.nuvio.app.core.ui.ScreenActivityEffect(hasLogolessEventChannels) { active ->
        if (active && hasLogolessEventChannels) LiveTvSportsRepository.refreshIfStale()
    }
    // Total Eclipse: Multiview opens from here, full screen over the app.
    com.nuvio.app.totaleclipse.TotalEclipseMultiviewHost()

    // Total Eclipse: the followed teams (for logos, alerts and Live Sports Now), and once, the
    // teams and Hide Scores chosen before SportsHub.
    LaunchedEffect(liveProfile) {
        com.nuvio.app.totaleclipse.TotalEclipseGameAlerts.load()
        com.nuvio.app.totaleclipse.TotalEclipseSportsPrefs.moveToSportsHub()
    }
    val gameAlertsOn by com.nuvio.app.totaleclipse.TotalEclipseGameAlerts.enabled.collectAsStateWithLifecycle()

    // On Demand --------------------------------------------------------------------------------
    val hasVodProvider = uiState.xtreamSettings.isEnabled && uiState.xtreamSettings.isConfigured
    LaunchedEffect(section, vodKind, hasVodProvider) {
        if (section == LiveTvSection.OnDemand && hasVodProvider) LiveTvOnDemandRepository.ensureLoaded(vodKind)
    }
    val vodCatalog = onDemandState.catalog(vodKind)
    val isSectionRefreshing = when (section) {
        LiveTvSection.Channels -> uiState.isLoading
        LiveTvSection.Guide -> uiState.isEpgLoading
        LiveTvSection.Sports -> sportsState.isLoading
        LiveTvSection.OnDemand -> vodCatalog.isLoading
    }
    val sectionRefreshError = when (section) {
        LiveTvSection.Channels -> uiState.errorMessage
        LiveTvSection.Guide -> uiState.epgErrorMessage
        LiveTvSection.Sports -> sportsState.errorMessage
        LiveTvSection.OnDemand -> vodCatalog.errorMessage
    }
    var pendingRefreshSection by remember { mutableStateOf<LiveTvSection?>(null) }
    var sawRefreshLoading by remember { mutableStateOf(false) }
    LaunchedEffect(section) {
        if (pendingRefreshSection != section) pendingRefreshSection = null
    }
    LaunchedEffect(pendingRefreshSection, isSectionRefreshing) {
        if (pendingRefreshSection == null) return@LaunchedEffect
        if (isSectionRefreshing) {
            sawRefreshLoading = true
            return@LaunchedEffect
        }
        if (!sawRefreshLoading) return@LaunchedEffect
        pendingRefreshSection = null
        sawRefreshLoading = false
        val message = when {
            !sectionRefreshError.isNullOrBlank() -> getString(Res.string.live_tv_refresh_failed, sectionRefreshError)
            section == LiveTvSection.Channels -> getString(Res.string.live_tv_refresh_channels_done, uiState.channels.size)
            else -> getString(Res.string.live_tv_refresh_done)
        }
        NuvioToastController.show(message)
    }
    val refreshSpin = remember { Animatable(0f) }
    LaunchedEffect(isSectionRefreshing) {
        if (isSectionRefreshing) {
            refreshSpin.snapTo(0f)
            refreshSpin.animateTo(
                targetValue = 360f,
                animationSpec = infiniteRepeatable(tween(durationMillis = 900, easing = LinearEasing)),
            )
        } else {
            refreshSpin.snapTo(0f)
        }
    }
    val refreshRotation: () -> Float = { refreshSpin.value }
    val vodChipCounts = remember(vodCatalog.catalog.items, searchQuery) {
        val searched = filterLiveTvVodItems(vodCatalog.catalog.items, null, searchQuery)
        searched.groupingBy { it.categoryId.orEmpty() }.eachCount() + (LIVE_TV_VOD_COUNT_ALL to searched.size)
    }
    val visibleVod = remember(vodCatalog.catalog.items, vodCategoryId, searchQuery) {
        filterLiveTvVodItems(vodCatalog.catalog.items, vodCategoryId, searchQuery)
    }

    LaunchedEffect(scrollToTopRequests) {
        scrollToTopRequests.collect {
            listState.animateScrollToItem(0)
        }
    }

    LaunchedEffect(searchQuery, filterMode, selectedCategoryName, section, vodKind, vodCategoryId, sportsHub.filter, sportsHub.day) {
        listState.scrollToItem(0)
    }

    LaunchedEffect(categoryOptions, filterMode, selectedCategoryName) {
        if (filterMode == LiveTvChannelFilterMode.Category && selectedCategoryName != null) {
            val selectedStillExists = categoryOptions.any { option ->
                option.mode == LiveTvChannelFilterMode.Category && option.categoryName == selectedCategoryName
            }
            if (!selectedStillExists) {
                filterMode = LiveTvChannelFilterMode.All
                selectedCategoryName = null
            }
        }
    }

    val tokens = MaterialTheme.nuvio
    val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val screenBackground = if (LocalDynamicArtworkBackgroundActive.current) {
        Color.Transparent
    } else {
        tokens.colors.background
    }
    val listTopPadding = statusBarTop + nuvioPlatformExtraTopPadding

    val density = LocalDensity.current
    val controlsTopPadding by remember(listTopPadding) {
        derivedStateOf {
            val offset = listState.layoutInfo.visibleItemsInfo
                .firstOrNull { it.key == ChannelControlsKey }
                ?.offset
                ?: return@derivedStateOf listTopPadding
            (listTopPadding - with(density) { offset.toDp() }).coerceIn(0.dp, listTopPadding)
        }
    }

    val showChannelControls = !(uiState.isLoading && uiState.channels.isEmpty()) &&
        uiState.hasPlaylist &&
        !(!uiState.errorMessage.isNullOrBlank() && uiState.channels.isEmpty()) &&
        uiState.channels.isNotEmpty()

    androidx.compose.runtime.CompositionLocalProvider(LocalLiveTvChannelGames provides channelGames) {
    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
    val gridColumns = ((maxWidth - LiveTvScreenHorizontalPadding * 2) / LiveTvGridMinCellWidth)
        .toInt()
        .coerceIn(3, 8)
    val vodColumns = ((maxWidth - LiveTvScreenHorizontalPadding * 2) / LiveTvVodMinCellWidth)
        .toInt()
        .coerceIn(3, 8)
    val searchAvailable = when (section) {
        LiveTvSection.Channels, LiveTvSection.Guide -> showChannelControls
        LiveTvSection.OnDemand -> hasVodProvider
        LiveTvSection.Sports -> false
    }
        NuvioScreen(
            modifier = Modifier.fillMaxSize(),
            horizontalPadding = LiveTvScreenHorizontalPadding,
            topPadding = 0.dp,
            listState = listState,
            autoHidesNativeTabBar = true,
        ) {
            stickyHeader(key = ChannelControlsKey) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .nuvioScreenSideBleed()
                        .appBackgroundCover(screenBackground)
                        .liveTvBlockPointerPassThrough()
                        .padding(horizontal = LiveTvScreenHorizontalPadding)
                        .padding(top = listTopPadding),
                ) {
                    NuvioScreenHeader(
                        title = stringResource(
                            if (uiState.isSportsHubOnly) Res.string.live_tv_section_sports_hub else Res.string.live_tv_title,
                        ),
                        includeStatusBarPadding = false,
                        actions = {
                            if (searchAvailable) {
                                NuvioIconActionButton(
                                    icon = if (isSearchVisible) Icons.Rounded.Close else Icons.Rounded.Search,
                                    contentDescription = stringResource(Res.string.live_tv_action_search),
                                    onClick = {
                                        if (isSearchVisible) searchQuery = ""
                                        isSearchVisible = !isSearchVisible
                                    },
                                )
                            }
                            if (showChannelControls && section == LiveTvSection.Channels) {
                                NuvioIconActionButton(
                                    icon = if (uiState.isChannelGridEnabled) {
                                        Icons.AutoMirrored.Rounded.ViewList
                                    } else {
                                        Icons.Rounded.GridView
                                    },
                                    contentDescription = stringResource(
                                        if (uiState.isChannelGridEnabled) {
                                            Res.string.live_tv_action_list_view
                                        } else {
                                            Res.string.live_tv_action_grid_view
                                        },
                                    ),
                                    onClick = {
                                        LiveTvRepository.setChannelGridEnabled(!uiState.isChannelGridEnabled)
                                    },
                                )
                            }
                            // Total Eclipse: Multiview, on screens wide enough to share.
                            if (uiState.hasPlaylist && com.nuvio.app.totaleclipse.totalEclipseMultiviewAvailable()) {
                                NuvioIconActionButton(
                                    icon = Icons.Rounded.Dashboard,
                                    contentDescription = "Multiview",
                                    onClick = {
                                        val live = LiveTvRepository.uiState.value
                                        val byId = live.channels.associateBy { it.id }
                                        val start = live.recentChannelIds.mapNotNull(byId::get).take(1)
                                            .ifEmpty { live.channels.take(1) }
                                        com.nuvio.app.totaleclipse.TotalEclipseMultiview.open(start)
                                    },
                                )
                            }
                            // Total Eclipse: alerts before your teams' games (once you follow a team).
                            if (section == LiveTvSection.Sports && sportsHub.follows.teams.isNotEmpty()) {
                                NuvioIconActionButton(
                                    icon = if (gameAlertsOn) Icons.Rounded.Notifications else Icons.Rounded.NotificationsOff,
                                    contentDescription = if (gameAlertsOn) "Turn off game alerts" else "Turn on game alerts",
                                    onClick = { com.nuvio.app.totaleclipse.TotalEclipseGameAlerts.setEnabled(!gameAlertsOn) },
                                )
                            }
                            if (section == LiveTvSection.Sports) {
                                NuvioIconActionButton(
                                    icon = if (sportsHub.follows.hideScores) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                    contentDescription = stringResource(
                                        if (sportsHub.follows.hideScores) {
                                            Res.string.live_tv_sports_hub_show_scores
                                        } else {
                                            Res.string.live_tv_sports_hub_hide_scores
                                        },
                                    ),
                                    onClick = LiveTvSportsFollows::toggleHideScores,
                                )
                                NuvioIconActionButton(
                                    icon = Icons.Rounded.StarBorder,
                                    contentDescription = stringResource(Res.string.live_tv_sports_hub_pick_teams),
                                    onClick = { sportsHub.isPickingTeams = true },
                                )
                            }
                            NuvioIconActionButton(
                                icon = Icons.Rounded.Refresh,
                                contentDescription = stringResource(Res.string.action_retry),
                                modifier = Modifier.graphicsLayer { rotationZ = refreshRotation() },
                                onClick = {
                                    if (isSectionRefreshing) return@NuvioIconActionButton
                                    pendingRefreshSection = section
                                    sawRefreshLoading = false
                                    when (section) {
                                        LiveTvSection.Channels -> LiveTvRepository.refresh()
                                        LiveTvSection.Guide -> LiveTvRepository.reloadEpg()
                                        LiveTvSection.Sports -> {
                                            LiveTvSportsRepository.refresh()
                                            LiveTvSportsAddonRepository.refresh()
                                        }
                                        LiveTvSection.OnDemand -> LiveTvOnDemandRepository.refresh(vodKind)
                                    }
                                },
                            )
                            if (uiState.isSportsHubOnly) {
                                NuvioIconActionButton(
                                    icon = Icons.AutoMirrored.Rounded.PlaylistAdd,
                                    contentDescription = stringResource(Res.string.live_tv_sports_hub_add_playlist),
                                    onClick = onAddPlaylistClick,
                                )
                            }
                        },
                    )
                    if (uiState.hasPlaylist) {
                        LiveTvSectionTabs(
                            selected = section,
                            channelCount = uiState.channels.size,
                            onSelected = { selected ->
                                if (selected != section) {
                                    searchQuery = ""
                                    isSearchVisible = false
                                    selectedSection = selected
                                }
                            },
                        )
                    }
                    if (showChannelControls &&
                        (section == LiveTvSection.Channels || section == LiveTvSection.Guide)
                    ) {
                        LiveTvChannelControls(
                            searchVisible = isSearchVisible,
                            searchQuery = searchQuery,
                            onSearchQueryChange = { searchQuery = it },
                            filterMode = filterMode,
                            selectedCategoryName = selectedCategoryName,
                            allLabel = allChannelsLabel,
                            favoritesLabel = favoritesLabel,
                            showRecents = hasRecents,
                            showFavorites = hasFavorites,
                            categories = categoryChips,
                            counts = channelChipCounts,
                            onNowCounts = onNowCounts,
                            selectedOnNow = onNowFilter,
                            onOnNowSelected = { filter ->
                                filterMode = LiveTvChannelFilterMode.All
                                selectedCategoryName = null
                                onNowFilterName = filter.name
                            },
                            onAllSelected = {
                                filterMode = LiveTvChannelFilterMode.All
                                selectedCategoryName = null
                                onNowFilterName = null
                            },
                            onRecentsSelected = {
                                filterMode = LiveTvChannelFilterMode.Recents
                                selectedCategoryName = null
                                onNowFilterName = null
                            },
                            onFavoritesSelected = {
                                filterMode = LiveTvChannelFilterMode.Favorites
                                selectedCategoryName = null
                                onNowFilterName = null
                            },
                            onGroupSelected = { category ->
                                filterMode = LiveTvChannelFilterMode.Category
                                selectedCategoryName = category
                                onNowFilterName = null
                            },
                        )
                    }
                    if (section == LiveTvSection.Guide && guideChannels.isNotEmpty()) {
                        LiveTvGuideTimeRuler(
                            scrollState = guideScrollState,
                            windowStart = guideWindowStart,
                            nowMillis = epgNowMillis,
                            jumpControl = {
                                LiveTvGuideJumpButton(
                                    nowMillis = epgNowMillis,
                                    shownMillis = guideShownMillis,
                                    guideEndMillis = guideEndMillis,
                                    onJump = { guideJumpMillis = it },
                                )
                            },
                        )
                    }
                    if (section == LiveTvSection.Sports && sportsState.hasLoaded) {
                        LiveTvSportsControls(hub = sportsHub, allLabel = stringResource(Res.string.collections_tab_all))
                    }
                    if (section == LiveTvSection.OnDemand && hasVodProvider) {
                        AnimatedVisibility(visible = isSearchVisible) {
                            LiveTvSearchField(
                                query = searchQuery,
                                onQueryChange = { searchQuery = it },
                                placeholder = stringResource(Res.string.live_tv_on_demand_search_placeholder),
                                modifier = Modifier.padding(bottom = 8.dp),
                            )
                        }
                        LiveTvOnDemandControls(
                            kind = vodKind,
                            moviesLabel = stringResource(Res.string.live_tv_on_demand_movies),
                            seriesLabel = stringResource(Res.string.live_tv_on_demand_series),
                            allLabel = allChannelsLabel,
                            categories = vodCatalog.catalog.categories,
                            selectedCategoryId = vodCategoryId,
                            counts = vodChipCounts,
                            onKindSelected = { kind ->
                                if (kind != vodKind) {
                                    vodKind = kind
                                    vodCategoryId = null
                                }
                            },
                            onCategorySelected = { vodCategoryId = it },
                        )
                    }
                }
            }

            if (uiState.hasPlaylist && section == LiveTvSection.Guide && uiState.channels.isNotEmpty()) {
                when {
                    guideChannels.isNotEmpty() -> liveTvGuideRows(
                        channels = guideChannels,
                        epgPrograms = uiState.epgPrograms,
                        scrollState = guideScrollState,
                        windowStart = guideWindowStart,
                        nowMillis = epgNowMillis,
                        onChannelClick = playListedChannel,
                        onProgramClick = { channel, program ->
                            if (program.isAiringAt(epgNowMillis)) playListedChannel(channel) else {
                                guideFocusStart = program.startMillis
                                guideChannelId = channel.id
                            }
                        },
                    )

                    uiState.isEpgLoading -> liveTvLoadingItem()

                    else -> item {
                        HomeEmptyStateCard(
                            title = stringResource(
                                if (visibleChannels.isEmpty()) Res.string.live_tv_no_matching_channels_title else Res.string.live_tv_guide_empty_title,
                            ),
                            message = stringResource(
                                if (visibleChannels.isEmpty()) Res.string.live_tv_no_matching_channels_message else Res.string.live_tv_guide_empty_message,
                            ),
                        )
                    }
                }
            } else if (section == LiveTvSection.Sports) {
                liveTvSportsHubContent(hub = sportsHub, state = sportsState, nowMillis = epgNowMillis)
            } else if (uiState.hasPlaylist && section == LiveTvSection.OnDemand) {
                when {
                    !hasVodProvider -> item {
                        HomeEmptyStateCard(
                            title = stringResource(Res.string.live_tv_on_demand_unavailable_title),
                            message = stringResource(Res.string.live_tv_on_demand_unavailable_message),
                        )
                    }

                    vodCatalog.catalog.items.isEmpty() && (vodCatalog.isLoading || !vodCatalog.hasLoaded) -> liveTvLoadingItem()

                    vodCatalog.catalog.items.isEmpty() && vodCatalog.errorMessage != null -> item {
                        HomeEmptyStateCard(
                            title = stringResource(Res.string.live_tv_on_demand_load_failed),
                            message = vodCatalog.errorMessage.orEmpty(),
                            actionLabel = stringResource(Res.string.action_retry),
                            onActionClick = { LiveTvOnDemandRepository.refresh(vodKind) },
                        )
                    }

                    visibleVod.isEmpty() -> item {
                        HomeEmptyStateCard(
                            title = stringResource(Res.string.live_tv_on_demand_empty_title),
                            message = stringResource(Res.string.live_tv_on_demand_empty_message),
                        )
                    }

                    else -> liveTvVodGrid(
                        items = visibleVod,
                        columns = vodColumns,
                        gap = LiveTvGridGap,
                        onItemClick = { item ->
                            when (item.kind) {
                                LiveTvVodKind.Movies -> LiveTvOnDemandRepository.moviePlayback(item)?.let(onVodClick)
                                LiveTvVodKind.Series -> seriesSheetItemId = item.id
                            }
                        },
                    )
                }
            } else when {
                uiState.isLoading && uiState.channels.isEmpty() -> {
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 64.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            CircularProgressIndicator(
                                color = MaterialTheme.nuvio.colors.accent,
                                strokeWidth = 2.dp,
                            )
                        }
                    }
                }

                !uiState.errorMessage.isNullOrBlank() && uiState.channels.isEmpty() -> {
                    item {
                        HomeEmptyStateCard(
                            title = stringResource(Res.string.live_tv_load_failed),
                            message = uiState.errorMessage.orEmpty(),
                            actionLabel = stringResource(Res.string.action_retry),
                            onActionClick = LiveTvRepository::refresh,
                        )
                    }
                }

                uiState.channels.isEmpty() -> {
                    item {
                        HomeEmptyStateCard(
                            title = stringResource(Res.string.live_tv_empty_title),
                            message = stringResource(Res.string.live_tv_empty_message),
                            actionLabel = stringResource(Res.string.action_retry),
                            onActionClick = LiveTvRepository::refresh,
                        )
                    }
                }

                else -> {
                    fun showChannels(channels: List<LiveTvChannel>, groupKey: String?) {
                        if (uiState.isChannelGridEnabled) {
                            liveTvChannelGrid(
                                channels = channels,
                                columns = gridColumns,
                                groupKey = groupKey,
                                favoriteChannelIds = uiState.favoriteChannelIds,
                                onFavoriteClick = { channel -> LiveTvRepository.toggleFavoriteChannel(channel.id) },
                                onPlayClick = playChannel,
                                epgPrograms = uiState.epgPrograms,
                                nowMillis = epgNowMillis,
                                onRemoveRecent = removeRecent,
                            )
                        } else {
                            liveTvChannelList(
                                channels = channels,
                                groupKey = groupKey,
                                favoriteChannelIds = uiState.favoriteChannelIds,
                                uncategorizedGroupName = uncategorizedLabel,
                                onFavoriteClick = { channel -> LiveTvRepository.toggleFavoriteChannel(channel.id) },
                                onPlayClick = playChannel,
                                epgPrograms = uiState.epgPrograms,
                                nowMillis = epgNowMillis,
                                onGuideClick = { channel ->
                                    guideFocusStart = null
                                    guideChannelId = channel.id
                                },
                                onRemoveRecent = removeRecent,
                            )
                        }
                    }
                    if (matchingCategories.isNotEmpty()) {
                        liveTvCategorySearchResults(
                            categories = matchingCategories,
                            showChannelsHeader = visibleChannels.isNotEmpty(),
                            onCategoryClick = { category ->
                                filterMode = LiveTvChannelFilterMode.Category
                                selectedCategoryName = category
                                searchQuery = ""
                                isSearchVisible = false
                            },
                        )
                    }
                    if (recentChannels.isNotEmpty()) {
                        item(key = "recent-channels", contentType = "recent-channels") {
                            LiveTvRecentRow(
                                channels = recentChannels,
                                favoriteChannelIds = uiState.favoriteChannelIds,
                                epgPrograms = uiState.epgPrograms,
                                nowMillis = epgNowMillis,
                                onFavoriteClick = { channel -> LiveTvRepository.toggleFavoriteChannel(channel.id) },
                                onPlayClick = playChannel,
                                onClear = LiveTvRepository::clearRecentChannels,
                            )
                        }
                    }
                    if (visibleChannels.isEmpty()) {
                        if (matchingCategories.isEmpty()) {
                            item {
                                HomeEmptyStateCard(
                                    title = stringResource(Res.string.live_tv_no_matching_channels_title),
                                    message = stringResource(Res.string.live_tv_no_matching_channels_message),
                                )
                            }
                        }
                    } else if (channelGroups.isNotEmpty()) {
                        channelGroups.forEach { group ->
                            val isExpanded = group.expandedByDefault != (group.key in uiState.toggledChannelGroups)
                            item(key = "channel-group:${group.key}", contentType = "channel-group") {
                                LiveTvGroupHeader(
                                    title = group.name,
                                    count = group.channels.size,
                                    isExpanded = isExpanded,
                                    modifier = Modifier.liveTvCardSegment(isLast = !isExpanded),
                                    onClick = { LiveTvRepository.toggleChannelGroup(group.key) },
                                )
                            }
                            if (isExpanded) showChannels(group.channels, groupKey = group.key)
                        }
                    } else {
                        showChannels(visibleChannels, groupKey = null)
                    }
                    // Total Eclipse: Clear recents is after the list, and asks first.
                    if (filterMode == LiveTvChannelFilterMode.Recents && onNowFilter == null &&
                        searchQuery.isBlank() && visibleChannels.isNotEmpty()
                    ) {
                        item(key = "live-clear-recents") {
                            Box(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                LiveTvPanelFilterChip(
                                    label = stringResource(Res.string.live_tv_action_clear_recents),
                                    selected = false,
                                    onClick = { confirmClearRecents = true },
                                )
                            }
                        }
                    }
                }
            }
        }

        com.nuvio.app.core.ui.NuvioStatusModal(
            title = "Clear Recents?",
            message = "Removes every channel from Recents on this device. Your Apple TVs keep theirs.",
            isVisible = confirmClearRecents,
            destructive = true,
            confirmText = "Clear",
            dismissText = "Cancel",
            onConfirm = {
                confirmClearRecents = false
                LiveTvRepository.clearRecentChannels()
            },
            onDismiss = { confirmClearRecents = false },
        )

        val guideChannel = guideChannelId?.let { channelId -> uiState.channels.firstOrNull { it.id == channelId } }
        if (guideChannel != null) {
            LiveTvEpgGuideSheet(
                channel = guideChannel,
                programs = uiState.epgPrograms[guideChannel.id].orEmpty(),
                nowMillis = epgNowMillis,
                onPlayClick = {
                    guideChannelId = null
                    playAfterSheet { playListedChannel(guideChannel) }
                },
                onDismiss = { guideChannelId = null },
                focusStartMillis = guideFocusStart,
            )
        }

        LiveTvSportsSheets(
            hub = sportsHub,
            events = sportsState.events,
            nowMillis = epgNowMillis,
            onChannelClick = playChannel,
            onAddonEventClick = openSportsAddonEvent,
            onStreamsClick = onSportsStreamsClick,
            onStreamPlay = onSportsStreamPlay,
            onVodClick = onVodClick,
        )

        val seriesSheetItem = seriesSheetItemId?.let { id ->
            onDemandState.series.catalog.items.firstOrNull { it.id == id }
        }
        if (seriesSheetItem != null) {
            LiveTvSeriesSheet(
                series = seriesSheetItem,
                onEpisodeClick = { episode ->
                    val playback = LiveTvOnDemandRepository.episodePlayback(seriesSheetItem, episode)
                    seriesSheetItemId = null
                    playAfterSheet { onVodClick(playback) }
                },
                onDismiss = { seriesSheetItemId = null },
            )
        }
    }
    }
}

private fun LazyListScope.liveTvLoadingItem() {
    item(key = "live-tv-loading") {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 64.dp),
            contentAlignment = Alignment.Center,
        ) {
            CircularProgressIndicator(
                color = MaterialTheme.nuvio.colors.accent,
                strokeWidth = 2.dp,
            )
        }
    }
}

private const val ChannelControlsKey = "channel-controls"

private fun Modifier.liveTvBlockPointerPassThrough(): Modifier =
    pointerInput(Unit) {
        awaitPointerEventScope {
            while (true) {
                awaitPointerEvent()
            }
        }
    }

internal val LiveTvScreenHorizontalPadding = 16.dp
private val LiveTvGridMinCellWidth = 108.dp
private val LiveTvGridGap = 10.dp
private const val LIVE_TV_FOLDING_GROUPS = false // Total Eclipse
private const val LIVE_TV_RECENT_ROW_LIMIT = 12
private const val LIVE_TV_FAVORITES_GROUP = "#favorites"

private fun LazyListScope.liveTvChannelGrid(
    channels: List<LiveTvChannel>,
    columns: Int,
    groupKey: String?,
    favoriteChannelIds: Set<String>,
    onFavoriteClick: (LiveTvChannel) -> Unit,
    onPlayClick: (LiveTvChannel) -> Unit,
    epgPrograms: Map<String, List<LiveTvEpgProgram>>,
    nowMillis: Long,
    onRemoveRecent: ((LiveTvChannel) -> Unit)? = null,
) {
    val rows = channels.chunked(columns)
    items(
        count = rows.size,
        key = { index -> "channel-grid:$columns:${groupKey.orEmpty()}:${rows[index].first().id}" },
    ) { index ->
        val row = rows[index]
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .liveTvCardSegment(isFirst = groupKey == null && index == 0, isLast = index == rows.lastIndex)
                .padding(
                    start = 10.dp,
                    end = 10.dp,
                    top = if (groupKey == null && index == 0) 12.dp else 4.dp,
                    bottom = if (index == rows.lastIndex) 12.dp else 4.dp,
                ),
            horizontalArrangement = Arrangement.spacedBy(LiveTvGridGap),
        ) {
            row.forEach { channel ->
                LiveTvChannelGridCell(
                    channel = channel,
                    isFavorite = channel.id in favoriteChannelIds,
                    currentProgramTitle = epgPrograms[channel.id]
                        ?.firstOrNull { it.isAiringAt(nowMillis) }
                        ?.displayTitle,
                    onFavoriteClick = { onFavoriteClick(channel) },
                    onPlayClick = { onPlayClick(channel) },
                    onRemove = onRemoveRecent?.let { remove -> { remove(channel) } },
                    modifier = Modifier.weight(1f),
                )
            }
            repeat(columns - row.size) {
                Spacer(modifier = Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun LiveTvChannelGridCell(
    channel: LiveTvChannel,
    isFavorite: Boolean,
    currentProgramTitle: String?,
    onFavoriteClick: () -> Unit,
    onPlayClick: () -> Unit,
    onRemove: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val tokens = MaterialTheme.nuvio
    val label = remember(channel.name) { liveTvChannelLabel(channel.name) }
    Column(
        modifier = modifier
            .clip(tokens.shapes.compactCard)
            .clickable(onClick = onPlayClick)
            .padding(bottom = 4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Box {
            ChannelLogo(
                channel = channel,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1.25f),
            )
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(4.dp)
                    .size(28.dp)
                    .clip(RoundedCornerShape(99.dp))
                    .background(Color.Black.copy(alpha = 0.45f))
                    .clickable(onClick = onFavoriteClick),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (isFavorite) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                    tint = if (isFavorite) tokens.colors.warning else Color.White,
                )
            }
            if (onRemove != null) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(4.dp)
                        .size(28.dp)
                        .clip(RoundedCornerShape(99.dp))
                        .background(Color.Black.copy(alpha = 0.45f))
                        .clickable(onClick = onRemove),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Remove from Recently Watched",
                        modifier = Modifier.size(16.dp),
                        tint = Color.White,
                    )
                }
            }
        }
        Text(
            text = label.name,
            modifier = Modifier.padding(horizontal = 2.dp),
            style = MaterialTheme.typography.labelLarge,
            color = tokens.colors.textPrimary,
            fontWeight = FontWeight.SemiBold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        val note = currentProgramTitle?.takeIf { it.isNotBlank() } ?: label.tags.joinToString(" · ")
        if (note.isNotEmpty()) {
            Text(
                text = note,
                modifier = Modifier.padding(horizontal = 2.dp),
                style = MaterialTheme.typography.bodySmall,
                color = tokens.colors.textMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun LiveTvRecentRow(
    channels: List<LiveTvChannel>,
    favoriteChannelIds: Set<String>,
    epgPrograms: Map<String, List<LiveTvEpgProgram>>,
    nowMillis: Long,
    onFavoriteClick: (LiveTvChannel) -> Unit,
    onPlayClick: (LiveTvChannel) -> Unit,
    onClear: () -> Unit,
) {
    val tokens = MaterialTheme.nuvio
    Column(modifier = Modifier.fillMaxWidth().liveTvCardSegment().padding(bottom = 10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 14.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(Res.string.live_tv_recently_watched),
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.titleMedium,
                color = tokens.colors.textPrimary,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = stringResource(Res.string.live_tv_action_clear_recents),
                modifier = Modifier
                    .clip(tokens.shapes.compactCard)
                    .clickable(onClick = onClear)
                    .padding(horizontal = 8.dp, vertical = 12.dp),
                style = MaterialTheme.typography.labelLarge,
                color = tokens.colors.accent,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
            )
        }
        LazyRow(
            contentPadding = PaddingValues(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(LiveTvGridGap),
        ) {
            items(items = channels, key = { it.id }) { channel ->
                LiveTvChannelGridCell(
                    channel = channel,
                    isFavorite = channel.id in favoriteChannelIds,
                    currentProgramTitle = epgPrograms[channel.id]?.firstOrNull { it.isAiringAt(nowMillis) }?.title,
                    onFavoriteClick = { onFavoriteClick(channel) },
                    onPlayClick = { onPlayClick(channel) },
                    modifier = Modifier.width(112.dp),
                )
            }
        }
    }
}

@Composable
private fun LiveTvSectionTabs(
    selected: LiveTvSection,
    channelCount: Int,
    onSelected: (LiveTvSection) -> Unit,
) {
    val tokens = MaterialTheme.nuvio
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(top = 4.dp, bottom = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(20.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LiveTvSection.entries.forEach { item ->
            val isSelected = item == selected
            Column(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable { onSelected(item) }
                    .padding(vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = stringResource(item.label),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                        color = if (isSelected) tokens.colors.textPrimary else tokens.colors.textMuted,
                        maxLines = 1,
                    )
                    if (item == LiveTvSection.Channels && channelCount > 0) {
                        Text(
                            text = channelCount.toString(),
                            style = MaterialTheme.typography.labelMedium,
                            color = if (isSelected) tokens.colors.accent else tokens.colors.textMuted,
                            maxLines = 1,
                        )
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
                Box(
                    modifier = Modifier
                        .width(24.dp)
                        .height(3.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(if (isSelected) tokens.colors.accent else Color.Transparent),
                )
            }
        }
    }
}

@Composable
private fun LiveTvChannelControls(
    searchVisible: Boolean,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    filterMode: LiveTvChannelFilterMode,
    selectedCategoryName: String?,
    allLabel: String?,
    favoritesLabel: String,
    showRecents: Boolean,
    showFavorites: Boolean,
    categories: List<String>,
    counts: LiveTvChannelChipCounts,
    onNowCounts: Map<LiveTvOnNowFilter, Int> = emptyMap(),
    selectedOnNow: LiveTvOnNowFilter? = null,
    onOnNowSelected: (LiveTvOnNowFilter) -> Unit = {},
    onAllSelected: () -> Unit,
    onRecentsSelected: () -> Unit,
    onFavoritesSelected: () -> Unit,
    onGroupSelected: (String) -> Unit,
) {
    val tokens = MaterialTheme.nuvio
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 4.dp),
        verticalArrangement = Arrangement.spacedBy(tokens.spacing.listGap),
    ) {
        AnimatedVisibility(visible = searchVisible) {
            LiveTvSearchField(
                query = searchQuery,
                onQueryChange = onSearchQueryChange,
            )
        }
        if (allLabel != null || showRecents || showFavorites || categories.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .nuvioScreenSideBleed()
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = LiveTvScreenHorizontalPadding),
                horizontalArrangement = Arrangement.spacedBy(NuvioTokens.Space.s8),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                fun toggle(mode: LiveTvChannelFilterMode, select: () -> Unit) {
                    if (allLabel == null && filterMode == mode) onAllSelected() else select()
                }
                if (showRecents) {
                    LiveTvPanelFilterChip(
                        label = stringResource(Res.string.live_tv_filter_recents),
                        selected = filterMode == LiveTvChannelFilterMode.Recents,
                        onClick = { toggle(LiveTvChannelFilterMode.Recents, onRecentsSelected) },
                        count = counts.recents,
                    )
                }
                if (showFavorites) {
                    LiveTvPanelFilterChip(
                        label = favoritesLabel,
                        selected = filterMode == LiveTvChannelFilterMode.Favorites,
                        onClick = { toggle(LiveTvChannelFilterMode.Favorites, onFavoritesSelected) },
                        count = counts.favorites,
                    )
                }
                onNowCounts.forEach { (filter, count) ->
                    LiveTvPanelFilterChip(
                        label = filter.label,
                        selected = selectedOnNow == filter,
                        onClick = { onOnNowSelected(filter) },
                        count = count,
                    )
                }
                categories.forEach { category ->
                    LiveTvPanelFilterChip(
                        label = if (allLabel == null) "$category  ✕" else category,
                        selected = filterMode == LiveTvChannelFilterMode.Category &&
                            selectedCategoryName.equals(category, ignoreCase = true),
                        onClick = { if (allLabel == null) onAllSelected() else onGroupSelected(category) },
                        count = counts.categories[category.lowercase()] ?: 0,
                    )
                }
                // Total Eclipse: All Channels is last (Rob, 2026-11-24).
                if (allLabel != null) {
                    LiveTvPanelFilterChip(
                        label = allLabel,
                        selected = filterMode == LiveTvChannelFilterMode.All && selectedOnNow == null,
                        onClick = onAllSelected,
                        count = counts.all,
                    )
                }
            }
        }
    }
}

@Composable
private fun LiveTvSearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = stringResource(Res.string.live_tv_search_placeholder),
) {
    Box(modifier = modifier.fillMaxWidth()) {
        NuvioInputField(
            value = query,
            onValueChange = onQueryChange,
            placeholder = placeholder,
            trailingContent = {
                if (query.isBlank()) {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = null,
                        tint = MaterialTheme.nuvio.colors.textMuted,
                    )
                } else {
                    IconButton(onClick = { onQueryChange("") }) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = null,
                            tint = MaterialTheme.nuvio.colors.textMuted,
                        )
                    }
                }
            },
        )
    }
}

@Composable
private fun LiveTvFilterRow(
    filterMode: LiveTvChannelFilterMode,
    selectedCategoryName: String?,
    allChannelsLabel: String,
    favoritesLabel: String,
    chooseCategoryLabel: String,
    categoryOptions: List<LiveTvCategoryFilterOption>,
    onAllChannelsClick: () -> Unit,
    onFavoritesClick: () -> Unit,
    onCategoryOptionClick: (LiveTvCategoryFilterOption) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(NuvioTokens.Space.s8),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LiveTvFilterChip(
            label = allChannelsLabel,
            selected = filterMode == LiveTvChannelFilterMode.All,
            onClick = onAllChannelsClick,
        )
        LiveTvFilterChip(
            label = favoritesLabel,
            selected = filterMode == LiveTvChannelFilterMode.Favorites,
            onClick = onFavoritesClick,
        )
        LiveTvCategoryFilterChip(
            selected = filterMode == LiveTvChannelFilterMode.Category,
            label = selectedCategoryName ?: chooseCategoryLabel,
            options = categoryOptions,
            onOptionClick = onCategoryOptionClick,
        )
    }
}

@Composable
private fun LiveTvFilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val tokens = MaterialTheme.nuvio
    Row(
        modifier = Modifier
            .clip(tokens.shapes.chip)
            .background(if (selected) tokens.colors.overlaySelected else tokens.colors.surface)
            .then(
                if (selected) Modifier else Modifier.border(
                    width = NuvioTokens.Border.thin,
                    color = tokens.colors.borderSubtle,
                    shape = tokens.shapes.chip,
                ),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 9.dp),
        horizontalArrangement = Arrangement.spacedBy(NuvioTokens.Space.s6),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = if (selected) tokens.colors.accent else tokens.colors.textSecondary,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun LiveTvCategoryFilterChip(
    selected: Boolean,
    label: String,
    options: List<LiveTvCategoryFilterOption>,
    onOptionClick: (LiveTvCategoryFilterOption) -> Unit,
) {
    val tokens = MaterialTheme.nuvio
    var expanded by remember { mutableStateOf(false) }
    val shape = tokens.shapes.chip

    Box(modifier = Modifier.wrapContentSize(Alignment.TopStart)) {
        Row(
            modifier = Modifier
                .clip(shape)
                .background(if (selected) tokens.colors.overlaySelected else tokens.colors.surface)
                .border(
                    width = if (selected) 0.dp else NuvioTokens.Border.thin,
                    color = if (selected) Color.Transparent else tokens.colors.borderSubtle,
                    shape = shape,
                )
                .clickable { expanded = true }
                .padding(horizontal = 16.dp, vertical = 9.dp),
            horizontalArrangement = Arrangement.spacedBy(NuvioTokens.Space.s6),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = if (selected) tokens.colors.accent else tokens.colors.textSecondary,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Icon(
                imageVector = Icons.Rounded.KeyboardArrowDown,
                contentDescription = null,
                modifier = Modifier.size(NuvioTokens.Icon.sm + NuvioTokens.Space.s2),
                tint = if (selected) tokens.colors.accent else tokens.colors.textMuted,
            )
        }

        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            modifier = Modifier.widthIn(min = 220.dp),
        ) {
            options.forEach { option ->
                DropdownMenuItem(
                    text = {
                        Text(
                            text = option.label,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    onClick = {
                        expanded = false
                        onOptionClick(option)
                    },
                )
            }
        }
    }
}

@Composable
private fun LiveTvRecentChannelCard(
    channel: LiveTvChannel,
    categoryName: String,
    onContinueClick: () -> Unit,
    programs: List<LiveTvEpgProgram> = emptyList(),
    nowMillis: Long = 0L,
    onGuideClick: () -> Unit = {},
) {
    val tokens = MaterialTheme.nuvio
    Surface(
        modifier = Modifier.fillMaxWidth(),
        onClick = onContinueClick,
        color = tokens.colors.surface,
        shape = tokens.shapes.card,
        border = BorderStroke(NuvioTokens.Border.thin, tokens.colors.borderSubtle),
    ) {
        Row(
            modifier = Modifier.padding(tokens.spacing.cardPadding),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ChannelLogo(
                channel = channel,
                modifier = Modifier.size(58.dp),
                shape = RoundedCornerShape(16.dp),
                iconTint = tokens.colors.accent,
                borderColor = tokens.colors.borderSubtle,
            )

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Text(
                    text = stringResource(Res.string.live_tv_last_watched_title),
                    style = MaterialTheme.typography.labelMedium,
                    color = tokens.colors.textMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = channel.name,
                    style = MaterialTheme.typography.titleMedium,
                    color = tokens.colors.textPrimary,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                LiveTvCategoryLine(categoryName = categoryName)
                if (programs.isNotEmpty()) {
                    LiveTvEpgNowNext(
                        programs = programs,
                        nowMillis = nowMillis,
                        onClick = onGuideClick,
                    )
                }
            }

            Surface(
                color = tokens.colors.overlaySelected,
                shape = tokens.shapes.chip,
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        tint = tokens.colors.accent,
                    )
                    Text(
                        text = stringResource(Res.string.live_tv_button_continue),
                        style = MaterialTheme.typography.labelLarge,
                        color = tokens.colors.textPrimary,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
    }
}

private fun LazyListScope.liveTvCategorySearchResults(
    categories: List<Pair<String, Int>>,
    showChannelsHeader: Boolean,
    onCategoryClick: (String) -> Unit,
) {
    item(key = "category_results_header") {
        LiveTvSearchResultsHeader(text = stringResource(Res.string.live_tv_categories))
    }
    items(
        items = categories,
        key = { (category, _) -> "category_result:${category.lowercase()}" },
    ) { (category, count) ->
        LiveTvCategoryResultCard(
            categoryName = category,
            channelCount = count,
            onClick = { onCategoryClick(category) },
        )
    }
    if (showChannelsHeader) {
        item(key = "channel_results_header") {
            LiveTvSearchResultsHeader(text = stringResource(Res.string.live_tv_section_channels))
        }
    }
}

@Composable
private fun LiveTvSearchResultsHeader(text: String) {
    val tokens = MaterialTheme.nuvio
    Text(
        text = text,
        modifier = Modifier.padding(top = NuvioTokens.Space.s8, bottom = 2.dp),
        style = MaterialTheme.typography.labelLarge,
        color = tokens.colors.textMuted,
        fontWeight = FontWeight.SemiBold,
    )
}

@Composable
private fun LiveTvCategoryResultCard(
    categoryName: String,
    channelCount: Int,
    onClick: () -> Unit,
) {
    val tokens = MaterialTheme.nuvio
    Surface(
        modifier = Modifier.fillMaxWidth().appGlassBackdrop(tokens.shapes.compactCard),
        onClick = onClick,
        color = tokens.colors.surface,
        shape = tokens.shapes.compactCard,
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(tokens.shapes.avatar)
                    .background(tokens.colors.overlaySelected),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Folder,
                    contentDescription = null,
                    tint = tokens.colors.accent,
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = categoryName,
                    style = MaterialTheme.typography.titleMedium,
                    color = tokens.colors.textPrimary,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = pluralStringResource(Res.plurals.live_tv_category_channel_count, channelCount, channelCount),
                    style = MaterialTheme.typography.bodySmall,
                    color = tokens.colors.textMuted,
                    maxLines = 1,
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = tokens.colors.textMuted,
            )
        }
    }
}

private fun LazyListScope.liveTvChannelList(
    channels: List<LiveTvChannel>,
    groupKey: String?,
    favoriteChannelIds: Set<String>,
    uncategorizedGroupName: String,
    onFavoriteClick: (LiveTvChannel) -> Unit,
    onPlayClick: (LiveTvChannel) -> Unit,
    epgPrograms: Map<String, List<LiveTvEpgProgram>> = emptyMap(),
    nowMillis: Long = 0L,
    onGuideClick: (LiveTvChannel) -> Unit = {},
    onRemoveRecent: ((LiveTvChannel) -> Unit)? = null,
) {
    itemsIndexed(
        items = channels,
        key = { _, channel -> "channel:${groupKey.orEmpty()}:${channel.id}" },
    ) { index, channel ->
        LiveTvChannelCard(
            channel = channel,
            categoryName = categoryNameForChannel(channel, uncategorizedGroupName).takeIf { groupKey == null || groupKey == LIVE_TV_FAVORITES_GROUP },
            isFirst = groupKey == null && index == 0,
            isLast = index == channels.lastIndex,
            isFavorite = channel.id in favoriteChannelIds,
            onFavoriteClick = { onFavoriteClick(channel) },
            onPlayClick = { onPlayClick(channel) },
            programs = epgPrograms[channel.id].orEmpty(),
            nowMillis = nowMillis,
            onGuideClick = { onGuideClick(channel) },
            onRemove = onRemoveRecent?.let { remove -> { remove(channel) } },
        )
    }
}

@Composable
private fun LiveTvChannelCard(
    channel: LiveTvChannel,
    categoryName: String?,
    isFirst: Boolean,
    isLast: Boolean,
    isFavorite: Boolean,
    onFavoriteClick: () -> Unit,
    onPlayClick: () -> Unit,
    programs: List<LiveTvEpgProgram> = emptyList(),
    nowMillis: Long = 0L,
    onGuideClick: () -> Unit = {},
    onRemove: (() -> Unit)? = null,
) {
    val tokens = MaterialTheme.nuvio
    val label = remember(channel.name) { liveTvChannelLabel(channel.name) }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .liveTvCardSegment(isFirst = isFirst, isLast = isLast)
            .clickable(onClick = onPlayClick),
    ) {
        if (!isFirst) Box(Modifier.fillMaxWidth().height(1.dp).background(tokens.colors.borderSubtle))
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            ChannelLogo(channel = channel)
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = label.name,
                    style = MaterialTheme.typography.titleMedium,
                    color = tokens.colors.textPrimary,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                val note = listOfNotNull(categoryName).plus(label.tags).joinToString(" · ")
                if (note.isNotEmpty()) LiveTvCategoryLine(categoryName = note)
                if (programs.isNotEmpty()) {
                    LiveTvEpgNowNext(
                        programs = programs,
                        nowMillis = nowMillis,
                        onClick = onGuideClick,
                    )
                }
            }
            if (onRemove != null) {
                IconButton(onClick = onRemove, modifier = Modifier.size(32.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Remove from Recently Watched",
                        tint = tokens.colors.textMuted,
                    )
                }
            }
            IconButton(onClick = onFavoriteClick, modifier = if (onRemove != null) Modifier.size(32.dp) else Modifier) {
                Icon(
                    imageVector = if (isFavorite) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                    contentDescription = null,
                    tint = if (isFavorite) tokens.colors.warning else tokens.colors.textMuted,
                )
            }
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(tokens.shapes.avatar)
                    .background(tokens.colors.overlaySelected)
                    .clickable(onClick = onPlayClick),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = null,
                    tint = tokens.colors.accent,
                )
            }
        }
    }
}

@Composable
private fun LiveTvCategoryLine(categoryName: String) {
    val tokens = MaterialTheme.nuvio
    Row(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(RoundedCornerShape(99.dp))
                .background(tokens.colors.accent),
        )
        Text(
            text = categoryName,
            style = MaterialTheme.typography.bodySmall,
            color = tokens.colors.textMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun ChannelLogo(
    channel: LiveTvChannel,
    modifier: Modifier = Modifier.size(64.dp),
    shape: RoundedCornerShape = RoundedCornerShape(14.dp),
    iconTint: Color = MaterialTheme.nuvio.colors.textMuted,
    borderColor: Color? = null,
) {
    val tokens = MaterialTheme.nuvio
    val boxModifier = modifier
        .clip(shape)
        .background(LiveTvTileColor)
        .then(
            if (borderColor != null) {
                Modifier.border(
                    width = NuvioTokens.Border.thin,
                    color = borderColor,
                    shape = shape,
                )
            } else {
                Modifier
            },
        )

    val game = LocalLiveTvChannelGames.current[channel.id]
    Box(
        modifier = boxModifier,
        contentAlignment = Alignment.Center,
    ) {
        if (channel.logoUrl.isNullOrBlank() && game != null) {
            LiveTvChannelGameLogo(event = game, modifier = Modifier.fillMaxSize().padding(6.dp))
        } else if (!channel.logoUrl.isNullOrBlank()) {
            AsyncImage(
                model = channel.logoUrl,
                contentDescription = channel.name,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(8.dp),
                contentScale = ContentScale.Fit,
            )
        } else {
            Icon(
                imageVector = Icons.Rounded.Tv,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(28.dp),
            )
        }
    }
}

private enum class LiveTvSection(val label: StringResource) {
    Channels(Res.string.live_tv_section_channels),
    Guide(Res.string.live_tv_section_guide),
    Sports(Res.string.live_tv_section_sports_hub),
    OnDemand(Res.string.live_tv_section_on_demand),
}

private data class LiveTvChannelChipCounts(
    val all: Int,
    val recents: Int,
    val favorites: Int,
    val categories: Map<String, Int>,
)

private enum class LiveTvChannelFilterMode {
    All,
    Recents,
    Favorites,
    Category,
}

private data class LiveTvCategoryFilterOption(
    val label: String,
    val mode: LiveTvChannelFilterMode,
    val categoryName: String? = null,
)

private data class LiveTvChannelGroup(
    val key: String,
    val name: String,
    val channels: List<LiveTvChannel>,
    val expandedByDefault: Boolean = false,
)

private fun groupLiveTvChannels(
    channels: List<LiveTvChannel>,
    uncategorizedLabel: String,
    favoriteChannelIds: Set<String>,
    favoritesLabel: String,
): List<LiveTvChannelGroup> {
    val uncategorizedKey = uncategorizedLabel.lowercase()
    val byCategory = channels.groupBy { categoryNameForChannel(it, uncategorizedLabel).lowercase() }
    val categories = byCategory
        .map { (key, items) ->
            LiveTvChannelGroup(
                key = key,
                name = categoryNameForChannel(items.first(), uncategorizedLabel),
                channels = items,
                expandedByDefault = byCategory.size == 1,
            )
        }
        .sortedWith(compareBy<LiveTvChannelGroup> { it.key == uncategorizedKey }.thenBy { it.key })
    val favorites = channels.filter { it.id in favoriteChannelIds }
    if (favorites.isEmpty()) return categories
    return listOf(LiveTvChannelGroup(LIVE_TV_FAVORITES_GROUP, favoritesLabel, favorites, expandedByDefault = true)) + categories
}

private fun buildLiveTvCategoryFilterOptions(
    channels: List<LiveTvChannel>,
    allChannelsLabel: String,
    favoritesLabel: String,
    uncategorizedLabel: String,
): List<LiveTvCategoryFilterOption> {
    val categories = (channels
        .mapNotNull { channel -> channel.group?.trim()?.takeIf(String::isNotBlank) } +
        com.nuvio.app.totaleclipse.TotalEclipseLiveLayout.customMembers.keys) // Total Eclipse: your categories
        .distinctBy { it.lowercase() }
        .filterNot { category ->
            category.equals(allChannelsLabel, ignoreCase = true) ||
                category.equals(favoritesLabel, ignoreCase = true) ||
                category.equals(uncategorizedLabel, ignoreCase = true)
        }
        // Total Eclipse: HomeTV's category order first (types, locals, international), then A–Z.
        .sortedWith(compareBy({ com.nuvio.app.totaleclipse.TotalEclipseLiveGroups.rank(it) }, { it.lowercase() }))

    return buildList {
        add(LiveTvCategoryFilterOption(allChannelsLabel, LiveTvChannelFilterMode.All))
        add(LiveTvCategoryFilterOption(favoritesLabel, LiveTvChannelFilterMode.Favorites))
        add(LiveTvCategoryFilterOption(uncategorizedLabel, LiveTvChannelFilterMode.Category, uncategorizedLabel))
        categories.forEach { category ->
            add(LiveTvCategoryFilterOption(category, LiveTvChannelFilterMode.Category, category))
        }
    }
}

private fun filterLiveTvChannels(
    channels: List<LiveTvChannel>,
    favoriteChannelIds: Set<String>,
    recentChannelIds: List<String>,
    filterMode: LiveTvChannelFilterMode,
    selectedCategoryName: String?,
    searchQuery: String,
    uncategorizedGroupName: String,
    epgPrograms: Map<String, List<LiveTvEpgProgram>> = emptyMap(),
): List<LiveTvChannel> {
    // Total Eclipse: Global Search's rules (spaces and punctuation ignored, shows in the next
    // 24 h match too); channels whose name matches come before channels matched by a show.
    val needle = com.nuvio.app.totaleclipse.TotalEclipseLiveTabSearch.needle(searchQuery)
    val nowMillis = kotlin.time.Clock.System.now().toEpochMilliseconds()
    val searchRank = HashMap<String, Int>()
    val recentOrder = recentChannelIds.withIndex().associate { (index, id) -> id to index }
    // Total Eclipse: one of your categories lists its channels (moved or added) in your order.
    val customOrder = if (filterMode == LiveTvChannelFilterMode.Category) {
        com.nuvio.app.totaleclipse.TotalEclipseLiveLayout.membersOf(selectedCategoryName)
            ?.withIndex()?.associate { (index, id) -> id to index }
    } else null
    val filtered = channels
        .asSequence()
        .filter { channel ->
            when (filterMode) {
                LiveTvChannelFilterMode.All -> true
                LiveTvChannelFilterMode.Recents -> channel.id in recentOrder
                LiveTvChannelFilterMode.Favorites -> channel.id in favoriteChannelIds
                LiveTvChannelFilterMode.Category -> selectedCategoryName == null ||
                    categoryNameForChannel(channel, uncategorizedGroupName).equals(selectedCategoryName, ignoreCase = true) ||
                    customOrder?.containsKey(channel.id) == true
            }
        }
        .filter { channel ->
            val rank = com.nuvio.app.totaleclipse.TotalEclipseLiveTabSearch.matchRank(
                channel = channel,
                category = categoryNameForChannel(channel, uncategorizedGroupName),
                programs = epgPrograms[channel.id],
                needle = needle,
                nowMillis = nowMillis,
            )
            if (rank != null) searchRank[channel.id] = rank
            rank != null
        }
    return if (filterMode == LiveTvChannelFilterMode.Recents) {
        filtered.sortedBy { recentOrder[it.id] ?: Int.MAX_VALUE }.toList()
    } else if (customOrder != null && needle.isEmpty()) {
        filtered.sortedWith(
            compareBy<LiveTvChannel> { customOrder[it.id] ?: Int.MAX_VALUE }.thenBy(String.CASE_INSENSITIVE_ORDER) { it.name },
        ).toList()
    } else {
        filtered.sortedWith(
            compareBy<LiveTvChannel> { searchRank[it.id] ?: 0 }
                .thenBy { if (needle.isEmpty()) 0 else if (it.id in favoriteChannelIds) -1 else recentOrder[it.id] ?: Int.MAX_VALUE }
                .thenBy(String.CASE_INSENSITIVE_ORDER) { it.name },
        ).toList()
    }
}

private fun categoryNameForChannel(
    channel: LiveTvChannel,
    uncategorizedGroupName: String,
): String = channel.group?.trim()?.takeIf(String::isNotBlank) ?: uncategorizedGroupName
