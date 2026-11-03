package com.dmcdev.yama.offline

import android.content.Intent
import android.os.Parcelable
import android.util.Log
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBackIosNew
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import com.dmcdev.yama.ConnectionStatusBanner
import com.dmcdev.yama.R
import com.dmcdev.yama.subscriptions.EntitlementAccessLevel
import com.dmcdev.yama.utils.MapUiPreferencesStore
import kotlinx.parcelize.Parcelize
import org.json.JSONObject
import org.maplibre.android.geometry.LatLngBounds
import java.net.URI
import java.util.Locale

private const val MAP_SCREEN_LOG_TAG = "MapScreen"
private val ISO_COUNTRY_CODES = Locale.getISOCountries().toSet()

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

enum class RegionNameDisplayMode(val label: String) {
    NATIVE_ENGLISH("Native + English"),
    ENGLISH_ONLY("English only"),
    NATIVE_ONLY("Native only"),
    ENGLISH_NATIVE("English + Native"),
}

data class RegionDisplayPreferences(
    val nameMode: RegionNameDisplayMode = RegionNameDisplayMode.NATIVE_ENGLISH,
    val showFlags: Boolean = true,
)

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
    val nameNonLatin: String? = null,
    val countryCode: String? = null,
) : Parcelable {
    val displayName: String
        get() = nameNonLatin?.trim()?.takeIf { it.isNotEmpty() }?.let { "$it  ·  $name" } ?: name

    val flagEmoji: String?
        get() {
            val code = countryCode?.trim()?.uppercase(Locale.ROOT) ?: return null
            if (code !in ISO_COUNTRY_CODES) return null
            return code.map { letter ->
                String(Character.toChars(0x1F1E6 + (letter - 'A')))
            }.joinToString("")
        }

    val displayLabel: String
        get() = formattedDisplayLabel(RegionDisplayPreferences())

    fun formattedDisplayLabel(preferences: RegionDisplayPreferences): String {
        val nativeName = nameNonLatin?.trim()?.takeIf { it.isNotEmpty() }
        val names = when (preferences.nameMode) {
            RegionNameDisplayMode.NATIVE_ENGLISH ->
                nativeName?.let { "$it  ·  $name" } ?: name

            RegionNameDisplayMode.ENGLISH_NATIVE ->
                nativeName?.let { "$name  ·  $it" } ?: name

            RegionNameDisplayMode.ENGLISH_ONLY -> name
            RegionNameDisplayMode.NATIVE_ONLY -> nativeName ?: name
        }
        return if (preferences.showFlags) flagEmoji?.let { "$it $names" } ?: names else names
    }
}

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
        nameNonLatin = if (json.isNull("name:nonlatin")) null
        else json.optString("name:nonlatin").trim().ifEmpty { null },
        countryCode = if (json.isNull("country_code")) null
        else json.optString("country_code").trim().uppercase(Locale.ROOT).ifEmpty { null },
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
    onPinClick: (PinnedOnlineRegion) -> Unit = {},
    onPinnedRegionClick: (PinnedOnlineRegion) -> Unit = {},
    onUnpinClick: (PinnedOnlineRegion) -> Unit = {},
    onReorderPins: (Int, Int) -> Unit = { _, _ -> },
    onBackClick: () -> Unit = {},
    isRegionEnabled: (NavRegion) -> Boolean = { it.available },
    isRegionLocked: (NavRegion) -> Boolean = { false },
    showTopBar: Boolean = true,
) {
    val context = LocalContext.current
    val displayPreferences by remember(context) {
        MapUiPreferencesStore.regionDisplayPreferencesFlow(context)
    }.collectAsState(initial = RegionDisplayPreferences())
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
            displayPreferences = displayPreferences,
        )
    }
    if (showTopBar) {
        Scaffold(
            modifier = modifier,
            topBar = {
                TopAppBar(title = {
                    Text(
                        displayRegion?.formattedDisplayLabel(displayPreferences) ?: ""
                    )
                }, navigationIcon = {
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
    onPinClick: (PinnedOnlineRegion) -> Unit = {},
    onPinnedRegionClick: (PinnedOnlineRegion) -> Unit = {},
    onUnpinClick: (PinnedOnlineRegion) -> Unit = {},
    onReorderPins: (Int, Int) -> Unit = { _, _ -> },
    onBackClick: () -> Unit = {},
    isRegionEnabled: (NavRegion) -> Boolean = { it.available },
    isRegionLocked: (NavRegion) -> Boolean = { false },
    showInlineHeader: Boolean = false,
    displayPreferences: RegionDisplayPreferences = RegionDisplayPreferences(),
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
                                    title = displayRegion.formattedDisplayLabel(displayPreferences),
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
                                        displayPreferences = displayPreferences,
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
                                    displayPreferences = displayPreferences,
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
                                val pin = createOnlineRegionPin(regionProviders, region)
                                NavRegionItem(
                                    region = region,
                                    displayPreferences = displayPreferences,
                                    isEnabled = isRegionEnabled(region),
                                    isLocked = isRegionLocked(region),
                                    onClick = onRegionClick,
                                    onInfoClick = onInfoClick,
                                    isPinned = pin?.let {
                                        isOnlineRegionPinned(
                                            pinnedOnlineRegions,
                                            it
                                        )
                                    } ?: false,
                                    onPinClick = { _ -> pin?.let(onPinClick) },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
    if (showPinReorderSheet) {
        ModalBottomSheet(onDismissRequest = { showPinReorderSheet = false }) {
            PinnedRegionReorderSheet(
                pins = resolvedPins,
                displayPreferences = displayPreferences,
                onReorder = onReorderPins,
                onUnpinClick = onUnpinClick,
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
    displayPreferences: RegionDisplayPreferences,
    isRegionEnabled: (NavRegion) -> Boolean,
    isRegionLocked: (NavRegion) -> Boolean,
    onRegionClick: (NavRegion) -> Unit,
    onInfoClick: (NavRegion) -> Unit,
    pinnedOnlineRegions: List<PinnedOnlineRegion>,
    onPinClick: (PinnedOnlineRegion) -> Unit,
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
                // Restrict identity to the provider whose row was tapped.
                val pin = createOnlineRegionPin(listOf(provider), region)
                NavRegionItem(
                    region = region,
                    displayPreferences = displayPreferences,
                    isEnabled = isRegionEnabled(region),
                    isLocked = isRegionLocked(region),
                    onClick = onRegionClick,
                    onInfoClick = onInfoClick,
                    isPinned = pin?.let { isOnlineRegionPinned(pinnedOnlineRegions, it) } ?: false,
                    onPinClick = { _ -> pin?.let(onPinClick) },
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
    displayPreferences: RegionDisplayPreferences = RegionDisplayPreferences(),
) {
    val showInfoButton = region.subRegions.isEmpty() && region.available
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (isEnabled) 1f else 0.6f),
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
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    modifier = Modifier.weight(1f, fill = false),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = region.formattedDisplayLabel(displayPreferences),
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (region.subRegions.isNotEmpty()) {
                        Spacer(modifier = Modifier.width(4.dp))
                        Icon(
                            Icons.Default.ChevronRight,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                if (!region.available) {
                    Text(
                        "Coming soon", style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else if (isLocked) {
                    Text(
                        "Pro", style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
            if (showInfoButton) {
                IconButton(onClick = { onInfoClick(region) }) {
                    Icon(
                        Icons.Default.Info, contentDescription = "Region info",
                        modifier = Modifier.requiredSize(24.dp)
                    )
                }
            }
            if (region.available) {
                IconButton(onClick = { onPinClick(region) }) {
                    Icon(
                        imageVector = if (isPinned) Icons.Filled.PushPin else Icons.Outlined.PushPin,
                        contentDescription = if (isPinned) "Unpin region" else "Pin region",
                        modifier = Modifier.requiredSize(18.dp),
                        tint = if (isPinned) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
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
    val displayPreferences by remember(context) {
        MapUiPreferencesStore.regionDisplayPreferencesFlow(context)
    }.collectAsState(initial = RegionDisplayPreferences())
    val info = region.info
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(region.formattedDisplayLabel(displayPreferences))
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
