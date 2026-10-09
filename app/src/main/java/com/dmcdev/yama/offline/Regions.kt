package com.dmcdev.yama.offline

import android.content.Intent
import android.os.Parcelable
import android.util.Log
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBackIosNew
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.zIndex
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.sign
import androidx.core.net.toUri
import com.dmcdev.yama.ConnectionStatusBanner
import com.dmcdev.yama.R
import com.dmcdev.yama.subscriptions.EntitlementAccessLevel
import kotlinx.parcelize.Parcelize
import org.json.JSONObject
import org.maplibre.android.geometry.LatLngBounds
import java.net.URI

private const val MAP_SCREEN_LOG_TAG = "MapScreen"

@Parcelize
data class NavRegionConditionsReport(
    val name: String? = null,
    val description: String? = null,
    val url: String,
) : Parcelable

@Parcelize
data class NavRegionInfo(
    val description: String? = null,
    val demPrecision: String? = null,
    val conditionsReport: NavRegionConditionsReport? = null,
) : Parcelable

@Parcelize
data class NavRegion(
    val id: String,
    val name: String,
    val bounds: LatLngBounds?,
    val available: Boolean = true,
    val subRegions: List<NavRegion> = emptyList(),
    val availableStyleIds: List<String> = emptyList(),
    val defaultStyleId: String? = null,
    val info: NavRegionInfo? = null,
    val access: EntitlementAccessLevel = EntitlementAccessLevel.FREE,
) : Parcelable

// Helper function to flatten the region hierarchy for save/restore
fun flattenRegions(region: NavRegion): List<NavRegion> {
    return listOf(region) + region.subRegions.flatMap { flattenRegions(it) }
}

fun parseNavRegion(json: JSONObject): NavRegion? {
    // tile_id is optional; hierarchy navigation uses names.
    val id = json.optString("tile_id")
    val name = json.optString("name")
    if (name.isEmpty()) {
        Log.e(MAP_SCREEN_LOG_TAG, "Region name is missing in JSON object")
        return null
    }
    val boundsObject = json.optJSONObject("bounds")
    val subRegionsArray = json.optJSONArray("subRegions")
    val available = json.optBoolean("available", true)
    val subRegions = mutableListOf<NavRegion>()
    if (subRegionsArray != null) {
        for (i in 0 until subRegionsArray.length()) {
            parseNavRegion(subRegionsArray.getJSONObject(i))?.let {
                subRegions.add(it)
            }
        }
    }
    val bounds = boundsObject?.let {
        LatLngBounds.from(
            it.optDouble("north", 0.0),
            it.optDouble("east", 0.0),
            it.optDouble("south", 0.0),
            it.optDouble("west", 0.0)
        )
    }
    if (bounds == null && subRegions.isEmpty() && available) {
        Log.e(MAP_SCREEN_LOG_TAG, "Leaf region bounds are missing for '$name'")
        return null
    }
    val availableStyleIds = json.optJSONArray("available_styles")
        ?.let { stylesArray ->
            buildList {
                for (index in 0 until stylesArray.length()) {
                    stylesArray.optString(index)
                        .trim()
                        .takeIf { it.isNotEmpty() }
                        ?.let(::add)
                }
            }
        }
        .orEmpty()
    val defaultStyleId = json.optString("default_style")
        .trim()
        .ifEmpty { null }
    val info = parseNavRegionInfo(json.optJSONObject("info"))
    return NavRegion(
        id = id,
        name = name,
        bounds = bounds,
        available = available,
        subRegions = subRegions,
        availableStyleIds = availableStyleIds,
        defaultStyleId = defaultStyleId,
        info = info,
        access = EntitlementAccessLevel.fromServerValue(
            if (json.isNull("access")) null else json.optString("access")
        ),
    )
}

private fun parseNavRegionInfo(json: JSONObject?): NavRegionInfo? {
    if (json == null) return null
    val description = json.optString("description").trim().ifEmpty { null }
    val demPrecision = json.optString("dem_precision").trim().ifEmpty { null }
    val conditionsReport = parseNavRegionConditionsReport(json.optJSONObject("conditions_report"))
    if (description == null && demPrecision == null && conditionsReport == null) {
        return null
    }
    return NavRegionInfo(
        description = description,
        demPrecision = demPrecision,
        conditionsReport = conditionsReport,
    )
}

private fun parseNavRegionConditionsReport(json: JSONObject?): NavRegionConditionsReport? {
    if (json == null) return null
    val url = json.optString("url").trim().takeIf(::isValidExternalHttpUrl) ?: return null
    return NavRegionConditionsReport(
        name = json.optString("name").trim().ifEmpty { null },
        description = json.optString("description").trim().ifEmpty { null },
        url = url,
    )
}

private fun isValidExternalHttpUrl(url: String): Boolean {
    val parsedUri = runCatching { URI(url) }.getOrNull() ?: return false
    val scheme = parsedUri.scheme?.lowercase() ?: return false
    val host = parsedUri.host?.trim().orEmpty()
    return (scheme == "http" || scheme == "https") && host.isNotEmpty()
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RegionNavigationList(
    modifier: Modifier = Modifier,
    currentRegion: NavRegion?,
    regionHistoryCount: Int,
    regionProviders: List<MapRegionProvider> = emptyList(),
    rootNavRegion: NavRegion? = null,
    hasServerConnectionIssue: Boolean = false,
    isLoadingInitial: Boolean = false,
    isRefreshing: Boolean = false,
    onRefreshPulled: suspend () -> Unit = {},
    onRegionClick: (NavRegion) -> Unit = {},
    onRootProviderRegionClick: (String, NavRegion) -> Unit = { _, _ -> },
    onInfoClick: (NavRegion) -> Unit = {},
    pinnedOnlineRegions: List<PinnedOnlineRegion> = emptyList(),
    onPinClick: (NavRegion) -> Unit = {},
    onPinnedRegionClick: (PinnedOnlineRegion) -> Unit = {},
    onUnpinClick: (PinnedOnlineRegion) -> Unit = {},
    onReorderPins: (Int, Int) -> Unit = { _, _ -> },
    onBackClick: () -> Unit = {},
    isRegionEnabled: (NavRegion) -> Boolean = { it.available },
    isRegionLocked: (NavRegion) -> Boolean = { false },
    showTopBar: Boolean = true,
) {
    val displayRegion = currentRegion ?: rootNavRegion
    val content: @Composable (PaddingValues) -> Unit = { padding ->
        RegionNavigationContent(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize(),
            currentRegion = currentRegion,
            regionHistoryCount = regionHistoryCount,
            regionProviders = regionProviders,
            rootNavRegion = rootNavRegion,
            hasServerConnectionIssue = hasServerConnectionIssue,
            isLoadingInitial = isLoadingInitial,
            isRefreshing = isRefreshing,
            onRefreshPulled = onRefreshPulled,
            onRegionClick = onRegionClick,
            onRootProviderRegionClick = onRootProviderRegionClick,
            onInfoClick = onInfoClick,
            pinnedOnlineRegions = pinnedOnlineRegions,
            onPinClick = onPinClick,
            onPinnedRegionClick = onPinnedRegionClick,
            onUnpinClick = onUnpinClick,
            onReorderPins = onReorderPins,
            onBackClick = onBackClick,
            isRegionEnabled = isRegionEnabled,
            isRegionLocked = isRegionLocked,
            showInlineHeader = !showTopBar,
        )
    }
    if (showTopBar) {
        Scaffold(
            modifier = modifier,
            topBar = {
                TopAppBar(title = { Text(displayRegion?.name ?: "") }, navigationIcon = {
                    if (regionHistoryCount > 1) {
                        IconButton(onClick = onBackClick) {
                            Icon(Icons.Default.ArrowBackIosNew, contentDescription = "Back")
                        }
                    }
                })
            },
        ) { padding ->
            content(padding)
        }
    } else {
        Box(modifier = modifier.fillMaxSize()) {
            content(PaddingValues())
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RegionNavigationContent(
    modifier: Modifier = Modifier,
    currentRegion: NavRegion?,
    regionHistoryCount: Int,
    regionProviders: List<MapRegionProvider> = emptyList(),
    rootNavRegion: NavRegion? = null,
    hasServerConnectionIssue: Boolean = false,
    isLoadingInitial: Boolean = false,
    isRefreshing: Boolean = false,
    onRefreshPulled: suspend () -> Unit = {},
    onRegionClick: (NavRegion) -> Unit = {},
    onRootProviderRegionClick: (String, NavRegion) -> Unit = { _, _ -> },
    onInfoClick: (NavRegion) -> Unit = {},
    pinnedOnlineRegions: List<PinnedOnlineRegion> = emptyList(),
    onPinClick: (NavRegion) -> Unit = {},
    onPinnedRegionClick: (PinnedOnlineRegion) -> Unit = {},
    onUnpinClick: (PinnedOnlineRegion) -> Unit = {},
    onReorderPins: (Int, Int) -> Unit = { _, _ -> },
    onBackClick: () -> Unit = {},
    isRegionEnabled: (NavRegion) -> Boolean = { it.available },
    isRegionLocked: (NavRegion) -> Boolean = { false },
    showInlineHeader: Boolean = false,
) {
    var refreshTrigger by remember { mutableIntStateOf(0) }
    var showPinReorderSheet by remember { mutableStateOf(false) }
    val displayRegion = currentRegion
    val visibleRegions = displayRegion?.subRegions ?: emptyList()
    val resolvedPins = if (displayRegion == null) {
        pinnedOnlineRegions.mapNotNull { resolveOnlineRegionPin(it, regionProviders) }
    } else emptyList()

    LaunchedEffect(refreshTrigger) {
        if (refreshTrigger > 0) {
            onRefreshPulled()
        }
    }

    BackHandler(enabled = regionHistoryCount > 1) {
        onBackClick()
    }

    val pullRefreshState = rememberPullToRefreshState()

    Box(modifier = modifier) {
        if (isLoadingInitial && rootNavRegion == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator()
            }
        } else if (rootNavRegion == null) {
            PullToRefreshBox(
                modifier = Modifier
                    .fillMaxSize(),
                state = pullRefreshState,
                isRefreshing = isRefreshing,
                onRefresh = { refreshTrigger++ },
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    if (hasServerConnectionIssue) {
                        ConnectionStatusBanner(
                            translucent = false,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                    }
                    Spacer(modifier = Modifier.weight(1f))
                    Text("Error loading map configuration.")
                    Spacer(modifier = Modifier.height(8.dp))
                    Text("Pull down to refresh")
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        } else {
            PullToRefreshBox(
                modifier = Modifier
                    .fillMaxSize(),
                state = pullRefreshState,
                isRefreshing = isRefreshing,
                onRefresh = { refreshTrigger++ },
            ) {
                Box(
                    modifier = Modifier
                        .background(MaterialTheme.colorScheme.surface)
                        .clickable(
                            interactionSource = null, indication = null, onClick = {})
                ) {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        if (showInlineHeader && displayRegion != null) {
                            item {
                                RegionNavigationInlineHeader(
                                    title = displayRegion.name,
                                    canNavigateBack = regionHistoryCount > 1,
                                    onBackClick = onBackClick,
                                )
                            }
                        }
                        if (hasServerConnectionIssue) {
                            item {
                                ConnectionStatusBanner(
                                    translucent = false,
                                    modifier = Modifier.padding(bottom = 4.dp),
                                )
                            }
                        }
                        if (displayRegion == null) {
                            if (resolvedPins.isNotEmpty()) {
                                item(key = "pinned-online-regions") {
                                    PinnedOnlineRegionsGrid(
                                        pins = resolvedPins,
                                        isRegionLocked = isRegionLocked,
                                        onPinnedRegionClick = onPinnedRegionClick,
                                        onUnpinClick = onUnpinClick,
                                        onReorderRequested = { showPinReorderSheet = true },
                                    )
                                }
                            }
                            items(regionProviders, key = { it.id }) { provider ->
                                ProviderRegionSection(
                                    modifier = Modifier.padding(vertical = 12.dp),
                                    provider = provider,
                                    isRegionEnabled = isRegionEnabled,
                                    isRegionLocked = isRegionLocked,
                                    onRegionClick = { region ->
                                        onRootProviderRegionClick(provider.id, region)
                                    },
                                    onInfoClick = onInfoClick,
                                    pinnedOnlineRegions = pinnedOnlineRegions,
                                    onPinClick = onPinClick,
                                )
                            }
                        } else {
                            items(visibleRegions) { region ->
                                NavRegionItem(
                                    region = region,
                                    isEnabled = isRegionEnabled(region),
                                    isLocked = isRegionLocked(region),
                                    onClick = onRegionClick,
                                    onInfoClick = onInfoClick,
                                    isPinned = createOnlineRegionPin(regionProviders, region)?.let {
                                        isOnlineRegionPinned(pinnedOnlineRegions, it)
                                    } ?: false,
                                    onPinClick = onPinClick,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
    if (showPinReorderSheet && resolvedPins.isNotEmpty()) {
        ModalBottomSheet(onDismissRequest = { showPinReorderSheet = false }) {
            PinnedRegionReorderSheet(
                pins = resolvedPins,
                onReorder = onReorderPins,
                onDone = { showPinReorderSheet = false },
            )
        }
    }
}

@Composable
private fun RegionNavigationInlineHeader(
    title: String,
    canNavigateBack: Boolean,
    onBackClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (canNavigateBack) {
            IconButton(onClick = onBackClick) {
                Icon(Icons.Default.ArrowBackIosNew, contentDescription = "Back")
            }
        }
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
        )
    }
}

@Composable
private fun ProviderRegionSection(
    modifier: Modifier = Modifier,
    provider: MapRegionProvider,
    isRegionEnabled: (NavRegion) -> Boolean,
    isRegionLocked: (NavRegion) -> Boolean,
    onRegionClick: (NavRegion) -> Unit,
    onInfoClick: (NavRegion) -> Unit,
    pinnedOnlineRegions: List<PinnedOnlineRegion>,
    onPinClick: (NavRegion) -> Unit,
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = provider.name,
            style = MaterialTheme.typography.titleMedium,
        )
        HorizontalDivider()
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            provider.navRegions.forEach { region ->
                NavRegionItem(
                    region = region,
                    isEnabled = isRegionEnabled(region),
                    isLocked = isRegionLocked(region),
                    onClick = onRegionClick,
                    onInfoClick = onInfoClick,
                    isPinned = createOnlineRegionPin(listOf(provider), region)?.let {
                        isOnlineRegionPinned(pinnedOnlineRegions, it)
                    } ?: false,
                    onPinClick = onPinClick,
                )
            }
        }
    }
}

@Composable
fun NavRegionItem(
    region: NavRegion,
    isEnabled: Boolean,
    isLocked: Boolean,
    onClick: (NavRegion) -> Unit,
    onInfoClick: (NavRegion) -> Unit,
    isPinned: Boolean = false,
    onPinClick: (NavRegion) -> Unit = {},
) {
    val showInfoButton = region.subRegions.isEmpty() && region.available
    Card(
        modifier = Modifier.fillMaxWidth().alpha(if (isEnabled) 1f else 0.6f),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .clickable(enabled = region.available) { onClick(region) }
                    .padding(start = 16.dp, top = 24.dp, end = 4.dp, bottom = 24.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = region.name,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (!region.available) {
                    Text("Coming soon", style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else if (isLocked) {
                    Text("Pro", style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error)
                }
            }
            if (showInfoButton) {
                IconButton(onClick = { onInfoClick(region) }) {
                    Icon(Icons.Default.Info, contentDescription = "Region info",
                        modifier = Modifier.requiredSize(24.dp))
                }
            }
            IconButton(onClick = { onPinClick(region) }) {
                Icon(
                    imageVector = if (isPinned) Icons.Filled.PushPin else Icons.Outlined.PushPin,
                    contentDescription = if (isPinned) "Unpin region" else "Pin region",
                    modifier = Modifier.requiredSize(24.dp),
                    tint = if (isPinned) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PinnedOnlineRegionsGrid(
    pins: List<ResolvedPinnedOnlineRegion>,
    isRegionLocked: (NavRegion) -> Boolean,
    onPinnedRegionClick: (PinnedOnlineRegion) -> Unit,
    onUnpinClick: (PinnedOnlineRegion) -> Unit,
    onReorderRequested: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Pinned", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            TextButton(onClick = onReorderRequested) { Text("Edit") }
        }
        pins.chunked(2).forEach { rowPins ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                rowPins.forEach { entry ->
                    key(entry.pin) {
                        var showMenu by remember { mutableStateOf(false) }
                        Box(modifier = Modifier.weight(1f)) {
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .combinedClickable(
                                        onClick = { if (entry.region.available) onPinnedRegionClick(entry.pin) },
                                        onLongClick = { showMenu = true },
                                    ),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 68.dp)
                                        .padding(horizontal = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        entry.region.name,
                                        style = MaterialTheme.typography.titleSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                    if (isRegionLocked(entry.region)) {
                                        Text("Pro", style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.error)
                                    }
                                }
                            }
                            DropdownMenu(
                                expanded = showMenu,
                                onDismissRequest = { showMenu = false },
                            ) {
                                DropdownMenuItem(
                                    text = { Text("Reorder pins") },
                                    onClick = {
                                        showMenu = false
                                        onReorderRequested()
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text("Unpin") },
                                    onClick = {
                                        showMenu = false
                                        onUnpinClick(entry.pin)
                                    },
                                )
                            }
                        }
                    }
                }
                if (rowPins.size == 1) Spacer(modifier = Modifier.weight(1f))
            }
        }
    }
}


// Reordering occurs in a separate full-width list so dragging never conflicts with
// the two-column grid or with the outer pull-to-refresh gesture.
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PinnedRegionReorderSheet(
    pins: List<ResolvedPinnedOnlineRegion>,
    onReorder: (Int, Int) -> Unit,
    onDone: () -> Unit,
) {
    val latestPins by rememberUpdatedState(pins.map { it.pin })
    val latestOnReorder by rememberUpdatedState(onReorder)
    var draggingPin by remember { mutableStateOf<PinnedOnlineRegion?>(null) }
    var dragIndex by remember { mutableIntStateOf(-1) }
    var dragOffset by remember { mutableStateOf(0f) }
    val rowSpacing = 8.dp
    val rowMinHeight = 64.dp
    val rowStepPx = with(LocalDensity.current) { (rowMinHeight + rowSpacing).toPx() }

    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Reorder pins", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
            TextButton(onClick = onDone) { Text("Done") }
        }
        Text(
            "Press and hold a handle, then drag to reorder.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(bottom = 12.dp),
        )
        LazyColumn(
            verticalArrangement = Arrangement.spacedBy(rowSpacing),
            modifier = Modifier.fillMaxWidth().heightIn(max = 460.dp),
            contentPadding = PaddingValues(bottom = 24.dp),
        ) {
            items(pins, key = { it.pin }) { entry ->
                val pin = entry.pin
                val isDragging = draggingPin == pin
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .zIndex(if (isDragging) 1f else 0f)
                        .graphicsLayer { translationY = if (isDragging) dragOffset else 0f },
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().heightIn(min = rowMinHeight).padding(start = 16.dp, end = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            entry.region.name,
                            modifier = Modifier.weight(1f),
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Icon(
                            imageVector = Icons.Default.DragHandle,
                            contentDescription = "Drag to reorder ${entry.region.name}",
                            modifier = Modifier
                                .size(48.dp)
                                .pointerInput(pin) {
                                    detectDragGesturesAfterLongPress(
                                        onDragStart = {
                                            draggingPin = pin
                                            dragIndex = latestPins.indexOf(pin)
                                            dragOffset = 0f
                                        },
                                        onDragEnd = {
                                            draggingPin = null
                                            dragIndex = -1
                                            dragOffset = 0f
                                        },
                                        onDragCancel = {
                                            draggingPin = null
                                            dragIndex = -1
                                            dragOffset = 0f
                                        },
                                        onDrag = { change, amount ->
                                            change.consume()
                                            dragOffset += amount.y
                                            // Only move one slot per event; after recomposition the
                                            // updated order is used for the next drag event.
                                            if (abs(dragOffset) > rowStepPx / 2f) {
                                                val from = dragIndex
                                                val to = from + dragOffset.sign.toInt()
                                                if (from >= 0 && to in latestPins.indices) {
                                                    dragIndex = to
                                                    dragOffset -= (to - from) * rowStepPx
                                                    latestOnReorder(from, to)
                                                } else {
                                                    dragOffset = 0f
                                                }
                                            }
                                        },
                                    )
                                },
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun RegionInfoDialog(
    region: NavRegion,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val info = region.info
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(region.name)
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 360.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                info?.description?.let { description ->
                    Text(
                        text = description,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
                info?.demPrecision?.let { demPrecision ->
                    Text(
                        text = buildAnnotatedString {
                            withStyle(style = SpanStyle(fontWeight = FontWeight.Bold)) {
                                append("Elevation data: ")
                            }
                            append(demPrecision)
                        },
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
                info?.conditionsReport?.let { report ->
                    Column(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = "Conditions Report:",
                            style = MaterialTheme.typography.titleSmall,
                        )
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    runCatching {
                                        context.startActivity(
                                            Intent(Intent.ACTION_VIEW, report.url.toUri())
                                        )
                                    }
                                },
                            shape = RoundedCornerShape(16.dp),
                            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    report.name?.let { name ->
                                        Text(
                                            text = name,
                                            style = MaterialTheme.typography.titleSmall,
                                        )
                                    }
                                    report.description?.let { description ->
                                        Text(
                                            text = description,
                                            style = MaterialTheme.typography.bodyMedium,
                                            maxLines = 4,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                                Icon(
                                    painter = painterResource(id = R.drawable.iconopenin),
                                    contentDescription = "Open conditions report",
                                    modifier = Modifier.requiredSize(24.dp),
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Close")
            }
        },
    )
}
