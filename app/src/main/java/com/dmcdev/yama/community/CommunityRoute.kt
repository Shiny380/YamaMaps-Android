package com.dmcdev.yama.community

import android.widget.Toast
import androidx.compose.animation.core.animate
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.paging.LoadState
import androidx.paging.compose.collectAsLazyPagingItems
import androidx.paging.compose.itemKey
import com.dmcdev.yama.cloud.PendingTransientMapOpenRequest
import com.dmcdev.yama.draw.cloud.GeoJsonPublishedReportReason
import com.dmcdev.yama.offline.NavRegion
import com.dmcdev.yama.offline.OfflineRegionItem
import com.dmcdev.yama.profile.ProfileAvatarPreview
import com.dmcdev.yama.ui.PublishedAuthorSummary
import com.dmcdev.yama.ui.publishedAuthorUsername
import com.dmcdev.yama.utils.formatDocumentSize
import java.text.DateFormat
import java.time.OffsetDateTime
import java.time.format.DateTimeFormatter
import java.util.Date

private const val COMMUNITY_FILTERS_SETTLE_THRESHOLD = 0.5f
private const val COMMUNITY_CHIPS_REVEAL_START_FRACTION = 0.35f

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun CommunityRoute(
    userId: String?,
    onlineRegion: NavRegion?,
    offlineRegion: OfflineRegionItem?,
    communityViewModel: CommunityViewModel,
    onOpenPublishedDocumentRequested: (PendingTransientMapOpenRequest) -> Unit,
    avatarUrlForPath: (String?) -> String? = { null },
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val currentRegionFilter = remember(onlineRegion, offlineRegion) {
        resolveCommunityRegionFilter(onlineRegion, offlineRegion)
    }
    val titleQuery by communityViewModel.titleQuery.collectAsState()
    val useRegionFilter by communityViewModel.useRegionFilter.collectAsState()
    val infoSheetState by communityViewModel.infoSheetState.collectAsState()
    val reportDialogState by communityViewModel.reportDialogState.collectAsState()
    val activeActionSlug by communityViewModel.activeActionSlug.collectAsState()
    val ownedPublishedSlugs by communityViewModel.ownedPublishedSlugs.collectAsState()
    val isSearchFiltersExpanded by communityViewModel.isSearchFiltersExpanded.collectAsState()
    val focusManager = LocalFocusManager.current
    val effectiveRegionFilter = currentRegionFilter.takeIf { useRegionFilter }
    val communityPlans = communityViewModel.communityPlans.collectAsLazyPagingItems()
    val communityListState = rememberLazyListState()
    var filtersCollapsePx by remember { mutableFloatStateOf(0f) }
    var filtersExpandedHeightPx by remember { mutableFloatStateOf(0f) }
    val filtersCollapseFraction = calculateCollapseFraction(
        collapsedPx = filtersCollapsePx,
        expandedHeightPx = filtersExpandedHeightPx,
    )
    val communityScrollConnection =
        remember(
            communityViewModel,
            focusManager,
            isSearchFiltersExpanded,
            filtersCollapsePx,
            filtersExpandedHeightPx
        ) {
            object : NestedScrollConnection {
                override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                    if (source != NestedScrollSource.UserInput) return Offset.Zero
                    val maxCollapsePx = filtersExpandedHeightPx
                    if (maxCollapsePx <= 0f) return Offset.Zero

                    return when {
                        available.y < 0f && isSearchFiltersExpanded -> {
                            val remainingCollapsePx = maxCollapsePx - filtersCollapsePx
                            val consumedCollapsePx =
                                (-available.y).coerceAtMost(remainingCollapsePx)
                            if (consumedCollapsePx > 0f) {
                                if (filtersCollapsePx == 0f) {
                                    focusManager.clearFocus(force = true)
                                }
                                filtersCollapsePx += consumedCollapsePx
                                Offset(x = 0f, y = -consumedCollapsePx)
                            } else {
                                Offset.Zero
                            }
                        }

                        available.y > 0f && filtersCollapsePx > 0f -> {
                            val consumedExpandPx = available.y.coerceAtMost(filtersCollapsePx)
                            filtersCollapsePx -= consumedExpandPx
                            Offset(x = 0f, y = consumedExpandPx)
                        }

                        else -> Offset.Zero
                    }
                }

                @Suppress("SameReturnValue")
                override suspend fun onPostFling(
                    consumed: Velocity,
                    available: Velocity
                ): Velocity {
                    val maxCollapsePx = filtersExpandedHeightPx
                    if (maxCollapsePx <= 0f || filtersCollapsePx <= 0f || !isSearchFiltersExpanded) {
                        return Velocity.Zero
                    }
                    val targetCollapsePx =
                        if (filtersCollapsePx >= maxCollapsePx * COMMUNITY_FILTERS_SETTLE_THRESHOLD) {
                            maxCollapsePx
                        } else {
                            0f
                        }
                    animate(
                        initialValue = filtersCollapsePx,
                        targetValue = targetCollapsePx,
                    ) { value, _ ->
                        filtersCollapsePx = value
                    }
                    if (targetCollapsePx >= maxCollapsePx) {
                        communityViewModel.collapseSearchFilters()
                        filtersCollapsePx = 0f
                    }
                    return Velocity.Zero
                }
            }
        }

    var hasCompletedInitialLoad by rememberSaveable { mutableStateOf(false) }
    var previousQueryKey by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingManualRefreshTopReset by rememberSaveable { mutableStateOf(false) }

    val refreshLoadState = communityPlans.loadState.refresh
    val appendLoadState = communityPlans.loadState.append
    val queryResetKey = remember(userId, titleQuery, useRegionFilter, effectiveRegionFilter) {
        listOf(
            userId.orEmpty(),
            titleQuery,
            useRegionFilter.toString(),
            effectiveRegionFilter?.regionId.orEmpty(),
            effectiveRegionFilter?.bbox?.toQueryValue().orEmpty(),
        ).joinToString("|")
    }

    LaunchedEffect(userId, currentRegionFilter) {
        communityViewModel.updateUserId(userId)
        communityViewModel.updateCurrentRegionFilter(currentRegionFilter)
    }

    LaunchedEffect(queryResetKey) {
        when {
            previousQueryKey == null -> previousQueryKey = queryResetKey
            previousQueryKey != queryResetKey -> {
                previousQueryKey = queryResetKey
                hasCompletedInitialLoad = false
                communityListState.scrollToItem(0)
            }
        }
    }

    LaunchedEffect(userId, refreshLoadState) {
        if (userId.isNullOrBlank()) {
            hasCompletedInitialLoad = false
            pendingManualRefreshTopReset = false
        } else if (refreshLoadState !is LoadState.Loading) {
            hasCompletedInitialLoad = true
            if (pendingManualRefreshTopReset) {
                pendingManualRefreshTopReset = false
                communityListState.scrollToItem(0)
            }
        }
    }

    LaunchedEffect(isSearchFiltersExpanded) {
        if (!isSearchFiltersExpanded) {
            filtersCollapsePx = 0f
        }
    }

    LaunchedEffect(communityViewModel) {
        communityViewModel.events.collect { event ->
            when (event) {
                is CommunityUiEvent.OpenPublishedDocument -> {
                    onOpenPublishedDocumentRequested(event.request)
                }

                is CommunityUiEvent.ShowToast -> {
                    Toast.makeText(context, event.message, Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    val pullRefreshState = rememberPullToRefreshState()

    Scaffold(
        modifier = modifier,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                title = { Text("Community") },
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            CommunitySearchHeader(
                titleQuery = titleQuery,
                isExpanded = isSearchFiltersExpanded,
                collapseFraction = filtersCollapseFraction,
                currentRegionFilter = currentRegionFilter,
                useRegionFilter = useRegionFilter,
                onTitleQueryChange = communityViewModel::onTitleQueryChange,
                onTitleSearchFocusChanged = { isFocused ->
                    if (isFocused) {
                        filtersCollapsePx = 0f
                        communityViewModel.expandSearchFilters()
                    }
                },
                onToggleExpanded = {
                    filtersCollapsePx = 0f
                    if (isSearchFiltersExpanded) {
                        focusManager.clearFocus(force = true)
                        communityViewModel.collapseSearchFilters()
                    } else {
                        communityViewModel.expandSearchFilters()
                    }
                },
                onUseRegionFilterChange = communityViewModel::onUseRegionFilterChange,
                filtersContentHeightPx = filtersExpandedHeightPx,
                onFiltersContentMeasured = { measuredHeightPx ->
                    filtersExpandedHeightPx = maxOf(filtersExpandedHeightPx, measuredHeightPx)
                },
            )
            when {
                userId.isNullOrBlank() -> {
                    CommunityEmptyState(
                        message = "Sign in to browse community plans.",
                        modifier = Modifier.weight(1f),
                    )
                }

                !hasCompletedInitialLoad && refreshLoadState is LoadState.Loading && communityPlans.itemCount == 0 -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator()
                    }
                }

                else -> {
                    PullToRefreshBox(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        state = pullRefreshState,
                        isRefreshing = hasCompletedInitialLoad && refreshLoadState is LoadState.Loading,
                        onRefresh = {
                            pendingManualRefreshTopReset = true
                            communityPlans.refresh()
                        },
                    ) {
                        when {
                            refreshLoadState is LoadState.Error && communityPlans.itemCount == 0 -> {
                                CommunityErrorState(
                                    message = refreshLoadState.toCommunityMessage(
                                        fallback = "Couldn't load community plans right now.",
                                    ),
                                )
                            }

                            refreshLoadState !is LoadState.Loading && communityPlans.itemCount == 0 -> {
                                CommunityEmptyState(
                                    message = buildCommunityEmptyMessage(effectiveRegionFilter != null),
                                )
                            }

                            else -> {
                                LazyColumn(
                                    modifier = Modifier.nestedScroll(communityScrollConnection),
                                    state = communityListState,
                                    verticalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    if (refreshLoadState is LoadState.Error && communityPlans.itemCount > 0) {
                                        item("community-refresh-error") {
                                            CommunityPagingMessageRow(
                                                message = refreshLoadState.toCommunityMessage(
                                                    fallback = "Couldn't refresh community plans. Pull to retry.",
                                                ),
                                            )
                                        }
                                    }
                                    items(
                                        count = communityPlans.itemCount,
                                        key = communityPlans.itemKey { it.slug },
                                    ) { index ->
                                        communityPlans[index]?.let { item ->
                                            CommunityPlanCard(
                                                item = item,
                                                isActionInProgress = activeActionSlug == item.slug,
                                                canSaveToLocal = canSavePublishedDocumentToLocal(
                                                    slug = item.slug,
                                                    ownedPublishedSlugs = ownedPublishedSlugs,
                                                ),
                                                onOpen = {
                                                    communityViewModel.onOpenPublishedDocumentOnMap(
                                                        item.slug
                                                    )
                                                },
                                                onInfo = { communityViewModel.openInfoSheet(item.slug) },
                                                onSaveToLocal = {
                                                    communityViewModel.onSavePublishedDocumentToLocal(
                                                        item.slug
                                                    )
                                                },
                                                onReport = {
                                                    communityViewModel.showReportDialog(
                                                        slug = item.slug,
                                                        title = item.title,
                                                    )
                                                },
                                                avatarUrlForPath = avatarUrlForPath,
                                            )
                                        }
                                    }
                                    when (appendLoadState) {
                                        is LoadState.Loading -> {
                                            item("community-append-loading") {
                                                CommunityAppendLoadingRow()
                                            }
                                        }

                                        is LoadState.Error -> {
                                            item("community-append-error") {
                                                CommunityPagingMessageRow(
                                                    message = appendLoadState.toCommunityMessage(
                                                        fallback = "Couldn't load more community plans. Pull to retry.",
                                                    ),
                                                )
                                            }
                                        }

                                        else -> Unit
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    infoSheetState?.let { state ->
        CommunityInfoSheet(
            state = state,
            avatarUrlForPath = avatarUrlForPath,
            onDismiss = communityViewModel::dismissInfoSheet,
            onRetry = { communityViewModel.openInfoSheet(state.slug) },
        )
    }

    reportDialogState?.let { state ->
        CommunityReportDialog(
            title = state.title,
            selectedReason = state.selectedReason,
            details = state.details,
            isSubmitting = state.isSubmitting,
            onReasonSelected = communityViewModel::onReportReasonSelected,
            onDetailsChange = communityViewModel::onReportDetailsChange,
            onDismiss = communityViewModel::dismissReportDialog,
            onSubmit = communityViewModel::submitReport,
        )
    }
}

@Composable
private fun CommunitySearchHeader(
    titleQuery: String,
    isExpanded: Boolean,
    collapseFraction: Float,
    currentRegionFilter: CommunityRegionFilter?,
    useRegionFilter: Boolean,
    onTitleQueryChange: (String) -> Unit,
    onTitleSearchFocusChanged: (Boolean) -> Unit,
    onToggleExpanded: () -> Unit,
    onUseRegionFilterChange: (Boolean) -> Unit,
    filtersContentHeightPx: Float,
    onFiltersContentMeasured: (Float) -> Unit,
) {
    val density = LocalDensity.current
    var chipsContentHeightPx by remember { mutableFloatStateOf(0f) }
    val chipsRevealFraction = calculateChipsRevealFraction(collapseFraction)

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CommunityTitleSearchField(
                value = titleQuery,
                modifier = Modifier.weight(1f),
                onValueChange = onTitleQueryChange,
                onFocusChanged = onTitleSearchFocusChanged,
            )
            IconButton(onClick = onToggleExpanded) {
                Icon(
                    imageVector = Icons.Default.MoreVert,
                    contentDescription = if (isExpanded) {
                        "Hide community filters"
                    } else {
                        "Show community filters"
                    },
                )
            }
        }

        CommunityActiveFilterSummary(
            titleQuery = titleQuery,
            currentRegionFilter = currentRegionFilter,
            useRegionFilter = useRegionFilter,
            revealFraction = if (isExpanded) chipsRevealFraction else 1f,
            onChipClick = if (isExpanded) null else onToggleExpanded,
            onMeasured = { measuredHeightPx ->
                chipsContentHeightPx = maxOf(chipsContentHeightPx, measuredHeightPx)
            },
            modifier = if (isExpanded) {
                val visibleHeightDp = with(density) {
                    (chipsContentHeightPx * chipsRevealFraction).coerceAtLeast(0f).toDp()
                }
                Modifier
                    .fillMaxWidth()
                    .height(visibleHeightDp)
                    .clipToBounds()
            } else {
                Modifier.fillMaxWidth()
            },
        )

        if (isExpanded) {
            val filtersSectionModifier =
                if (collapseFraction > 0f && filtersContentHeightPx > 0f) {
                    val visibleHeightDp = with(density) {
                        (filtersContentHeightPx * (1f - collapseFraction)).coerceAtLeast(0f).toDp()
                    }
                    Modifier
                        .height(visibleHeightDp)
                        .clipToBounds()
                } else {
                    Modifier
                }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(filtersSectionModifier)
                    .graphicsLayer {
                        alpha = 1f - collapseFraction
                    },
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp, vertical = 8.dp)
                        .onSizeChanged { size ->
                            onFiltersContentMeasured(size.height.toFloat())
                        },
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        text = "Filters",
                        style = MaterialTheme.typography.titleSmall,
                    )
                    CommunityRegionFilterRow(
                        currentRegionFilter = currentRegionFilter,
                        useRegionFilter = useRegionFilter,
                        onUseRegionFilterChange = onUseRegionFilterChange,
                    )
                }
            }
        }
    }
}

private fun calculateCollapseFraction(
    collapsedPx: Float,
    expandedHeightPx: Float,
): Float = if (expandedHeightPx > 0f) {
    (collapsedPx / expandedHeightPx).coerceIn(0f, 1f)
} else {
    0f
}

private fun calculateChipsRevealFraction(collapseFraction: Float): Float =
    ((collapseFraction - COMMUNITY_CHIPS_REVEAL_START_FRACTION) /
            (1f - COMMUNITY_CHIPS_REVEAL_START_FRACTION)).coerceIn(0f, 1f)

@Composable
private fun CommunityTitleSearchField(
    value: String,
    onValueChange: (String) -> Unit,
    onFocusChanged: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        singleLine = true,
        textStyle = MaterialTheme.typography.bodyMedium.copy(
            color = MaterialTheme.colorScheme.onSurface,
        ),
        modifier = modifier
            .onFocusChanged { state ->
                onFocusChanged(state.isFocused)
            }
            .padding(horizontal = 4.dp, vertical = 8.dp),
        decorationBox = { innerTextField ->
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(contentAlignment = Alignment.CenterStart) {
                    if (value.isBlank()) {
                        Text(
                            text = "Search",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    innerTextField()
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }
        },
    )
}

@Composable
private fun CommunityRegionFilterRow(
    currentRegionFilter: CommunityRegionFilter?,
    useRegionFilter: Boolean,
    onUseRegionFilterChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "Current region",
            style = MaterialTheme.typography.labelLarge,
        )
        Box(
            modifier = Modifier.weight(1f),
            contentAlignment = Alignment.CenterStart,
        ) {
            currentRegionFilter?.let { regionFilter ->
                CommunityFilterChip(
                    label = regionFilter.label,
                    maxLines = 1,
                )
            } ?: Text(
                text = "No active region available",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Switch(
            checked = useRegionFilter && currentRegionFilter != null,
            onCheckedChange = onUseRegionFilterChange,
            enabled = currentRegionFilter != null,
        )
    }
}

@Composable
private fun CommunityFilterChip(
    label: String,
    modifier: Modifier = Modifier,
    maxLines: Int = Int.MAX_VALUE,
    onClick: (() -> Unit)? = null,
) {
    Card(
        modifier = if (onClick != null) {
            modifier.clickable(onClick = onClick)
        } else {
            modifier
        },
    ) {
        Text(
            text = label,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = maxLines,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun CommunityActiveFilterSummary(
    titleQuery: String,
    currentRegionFilter: CommunityRegionFilter?,
    useRegionFilter: Boolean,
    revealFraction: Float,
    onMeasured: (Float) -> Unit,
    modifier: Modifier = Modifier,
    onChipClick: (() -> Unit)? = null,
) {
    val chips = remember(titleQuery, currentRegionFilter, useRegionFilter) {
        buildList {
            titleQuery.trim().takeIf(String::isNotEmpty)?.let { query ->
                add("Search: $query")
            }
            if (useRegionFilter && currentRegionFilter != null) {
                add("Region: ${currentRegionFilter.label}")
            }
        }
    }
    if (chips.isEmpty()) return

    SubcomposeLayout(
        modifier = modifier.graphicsLayer {
            alpha = revealFraction
        },
    ) { constraints ->
        val contentConstraints = androidx.compose.ui.unit.Constraints(
            minWidth = 0,
            maxWidth = constraints.maxWidth,
            minHeight = 0,
        )
        val placeables = subcompose("chips") {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                chips.forEach { label ->
                    CommunityFilterChip(
                        label = label,
                        onClick = onChipClick,
                    )
                }
            }
        }.map { it.measure(contentConstraints) }

        val measuredWidth = placeables.maxOfOrNull { it.width } ?: constraints.minWidth
        val measuredHeight = placeables.maxOfOrNull { it.height } ?: 0
        onMeasured(measuredHeight.toFloat())

        val layoutWidth = measuredWidth.coerceIn(constraints.minWidth, constraints.maxWidth)
        val layoutHeight = measuredHeight.coerceIn(
            minimumValue = constraints.minHeight,
            maximumValue = constraints.maxHeight,
        )

        layout(layoutWidth, layoutHeight) {
            placeables.forEach { it.place(0, 0) }
        }
    }
}

@Composable
private fun CommunityPlanCard(
    item: CommunityListItem,
    isActionInProgress: Boolean,
    canSaveToLocal: Boolean,
    onOpen: () -> Unit,
    onInfo: () -> Unit,
    onSaveToLocal: () -> Unit,
    onReport: () -> Unit,
    avatarUrlForPath: (String?) -> String?,
) {
    var isMenuExpanded by remember { mutableStateOf(false) }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = !isActionInProgress, onClick = onOpen),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    text = item.description.ifBlank { "No description" },
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                )
                CommunityPlanAuthorSummary(
                    author = item.author,
                    avatarUrlForPath = avatarUrlForPath,
                    updatedAt = item.updatedAt,
                )
            }
            if (isActionInProgress) {
                CircularProgressIndicator(
                    modifier = Modifier.align(Alignment.CenterVertically),
                )
            }
            Row(
                modifier = Modifier.align(Alignment.CenterVertically),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = { isMenuExpanded = true }) {
                    Icon(
                        imageVector = Icons.Default.MoreVert,
                        contentDescription = "Published plan actions",
                    )
                }
                DropdownMenu(
                    expanded = isMenuExpanded,
                    onDismissRequest = { isMenuExpanded = false },
                ) {
                    if (canSaveToLocal) {
                        DropdownMenuItem(
                            text = { Text("Report") },
                            onClick = {
                                isMenuExpanded = false
                                onReport()
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("Save to local") },
                            onClick = {
                                isMenuExpanded = false
                                onSaveToLocal()
                            },
                        )
                    }
                    DropdownMenuItem(
                        text = { Text("Info") },
                        onClick = {
                            isMenuExpanded = false
                            onInfo()
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun CommunityPlanAuthorSummary(
    author: CommunityAuthor?,
    avatarUrlForPath: (String?) -> String?,
    updatedAt: String,
) {
    val hasProfile = !author?.username.isNullOrBlank() || !author?.displayName.isNullOrBlank()
    if (hasProfile) {
        PublishedAuthorSummary(
            displayName = author?.displayName,
            username = author?.username,
            avatarModel = avatarUrlForPath(author?.avatarPath),
            secondaryText = updatedAt.toDisplayDate(),
        )
        return
    }

    Row(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Surface(
            modifier = Modifier.size(40.dp),
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceVariant,
        ) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Filled.Person,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Column(
            modifier = Modifier.height(40.dp),
            verticalArrangement = Arrangement.SpaceEvenly,
        ) {
            Text(
                text = "Anon User",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = updatedAt.toDisplayDate(),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun CommunityAppendLoadingRow() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        CircularProgressIndicator()
    }
}

@Composable
private fun CommunityPagingMessageRow(
    message: String,
) {
    Text(
        text = message,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun CommunityEmptyState(
    message: String,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun CommunityErrorState(
    message: String,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CommunityInfoSheet(
    state: CommunityInfoSheetState,
    avatarUrlForPath: (String?) -> String?,
    onDismiss: () -> Unit,
    onRetry: () -> Unit,
) {
    var previewAvatarModel by remember { mutableStateOf<Any?>(null) }

    androidx.compose.material3.ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            when {
                state.isLoading -> {
                    Text(
                        text = "Published plan info",
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 24.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator()
                    }
                }

                state.errorMessage != null -> {
                    Text(
                        text = "Published plan info",
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        text = state.errorMessage,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                    )
                    TextButton(onClick = onRetry) {
                        Text("Retry")
                    }
                }

                state.detail != null -> {
                    val detail = state.detail
                    val avatarModel = avatarUrlForPath(detail.author?.avatarPath)
                    PublishedAuthorSummary(
                        displayName = detail.author?.displayName,
                        username = detail.author?.username,
                        avatarModel = avatarModel,
                        secondaryText = publishedAuthorUsername(detail.author?.username),
                        avatarSize = 44.dp,
                        onAvatarClick = avatarModel?.let { model ->
                            { previewAvatarModel = model }
                        },
                    )
                    HorizontalDivider()
                    Text(
                        text = detail.title,
                        style = MaterialTheme.typography.titleMedium,
                    )
                    val formattedSize = formatDocumentSize(detail.sizeBytes)
                    val hasMetadata = formattedSize != null ||
                            detail.updatedAt != null ||
                            detail.createdAt != null
                    Text(
                        text = detail.description,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (hasMetadata) {
                        HorizontalDivider()
                    }
                    formattedSize?.let {
                        CommunityInfoField("Size", it)
                    }
                    detail.updatedAt?.let {
                        CommunityInfoField("Updated", it.toDisplayDateTime())
                    }
                    detail.createdAt?.let {
                        CommunityInfoField("Published", it.toDisplayDateTime())
                    }
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
        }
    }

    previewAvatarModel?.let { model ->
        ProfileAvatarPreview(
            model = model,
            onDismiss = { previewAvatarModel = null },
        )
    }
}

@Composable
private fun CommunityInfoField(
    label: String,
    value: String,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun CommunityReportDialog(
    title: String,
    selectedReason: GeoJsonPublishedReportReason,
    details: String,
    isSubmitting: Boolean,
    onReasonSelected: (GeoJsonPublishedReportReason) -> Unit,
    onDetailsChange: (String) -> Unit,
    onDismiss: () -> Unit,
    onSubmit: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Report $title?") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                GeoJsonPublishedReportReason.entries.forEach { reason ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onReasonSelected(reason) },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(
                            selected = selectedReason == reason,
                            onClick = { onReasonSelected(reason) },
                        )
                        Text(text = reason.wireValue.replaceFirstChar(Char::uppercaseChar))
                    }
                }
                OutlinedTextField(
                    value = details,
                    onValueChange = onDetailsChange,
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 3,
                    label = { Text("Details (optional)") },
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Sentences,
                    ),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onSubmit, enabled = !isSubmitting) {
                Text(if (isSubmitting) "Submitting..." else "Submit")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isSubmitting) {
                Text("Cancel")
            }
        },
    )
}

private fun buildCommunityEmptyMessage(isRegionFiltered: Boolean): String = if (isRegionFiltered) {
    "No published plans match the current region filter."
} else {
    "No published plans match the current filters."
}

private fun LoadState.Error.toCommunityMessage(fallback: String): String =
    error.message?.takeIf { it.isNotBlank() } ?: fallback

private val CommunityCardDateFormatter: DateTimeFormatter =
    DateTimeFormatter.ofPattern("d MMMM yyyy")

private fun String.toDisplayDate(): String = runCatching {
    OffsetDateTime.parse(this).format(CommunityCardDateFormatter)
}.getOrElse { this }

private fun String.toDisplayDateTime(): String = runCatching {
    DateFormat.getDateTimeInstance().format(Date.from(OffsetDateTime.parse(this).toInstant()))
}.getOrElse { this }
