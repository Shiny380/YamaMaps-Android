package com.dmcdev.yama
import com.dmcdev.yama.offline.*
import com.dmcdev.yama.settings.*
import com.dmcdev.yama.feedback.*
import com.dmcdev.yama.files.*


import android.util.Log
import com.dmcdev.yama.utils.getStyleIdFromURL
import com.dmcdev.yama.utils.getStyleURL
import org.json.JSONException
import org.json.JSONObject
import org.maplibre.android.offline.OfflineRegion

const val MAP_LAYER_NAME_BASE = "base"
const val DEFAULT_MAP_STYLE = "asset://defaultstyle.json"
internal const val MAP_SCREEN_TAG = "MapScreen"

fun parseOfflineRegionMetadata(metadataJson: String?): OfflineRegionMetadata {
    if (metadataJson.isNullOrBlank()) return OfflineRegionMetadata()

    return try {
        val json = JSONObject(metadataJson)
        fun extractString(key: String): String? = json.optString(key).ifBlank { null }

        OfflineRegionMetadata(
            regionId = extractString("region_id"),
            sourceRegionId = extractString("source_region_id"),
            sourceRegionName = extractString("source_region_name"),
            userLabel = extractString("user_label"),
            styleId = extractString("style_id"),
        )
    } catch (exception: JSONException) {
        runCatching {
            Log.w(MAP_SCREEN_TAG, "Failed to parse offline region metadata", exception)
        }
        OfflineRegionMetadata()
    }
}

internal fun renameOfflineRegionMetadataUserLabel(
    metadataJson: String?,
    userLabel: String,
): String? {
    if (metadataJson.isNullOrBlank()) return null

    return try {
        JSONObject(metadataJson).apply {
            put("user_label", userLabel)
        }.toString()
    } catch (exception: JSONException) {
        runCatching {
            Log.w(MAP_SCREEN_TAG, "Failed to rewrite offline region metadata", exception)
        }
        null
    }
}

fun resolveOfflineRegionDisplayLabel(
    offlineMetadata: OfflineRegionMetadata?,
    activeRegionId: String?,
    offlineRegion: OfflineRegion?,
): String? = offlineMetadata?.sourceRegionName
    ?: offlineMetadata?.sourceRegionId
    ?: activeRegionId?.takeIf { it.isNotBlank() }
    ?: offlineMetadata?.regionId?.takeIf { it.isNotBlank() }
    ?: offlineRegion?.id?.toString()?.takeIf { it.isNotBlank() }

fun resolveCanvasRegionId(
    onlineRegion: NavRegion?,
    offlineMetadata: OfflineRegionMetadata?,
): String? = onlineRegion?.id ?: offlineMetadata?.sourceRegionId

fun resolveRecordingRegionId(
    onlineRegion: NavRegion?,
    offlineMetadata: OfflineRegionMetadata?,
    activeRegionId: String?,
    offlineRegion: OfflineRegion?,
): String? = resolveCanvasRegionId(
    onlineRegion = onlineRegion,
    offlineMetadata = offlineMetadata,
) ?: activeRegionId?.takeIf { it.isNotBlank() }
?: onlineRegion?.id?.takeIf { it.isNotBlank() }
?: offlineRegion?.id?.toString()?.takeIf { it.isNotBlank() }

fun resolveOnlineMapOpenKey(region: NavRegion?): String? =
    region?.id?.takeIf { it.isNotBlank() }?.let { "online:$it" }

fun resolveOfflineMapOpenKey(
    offlineRegion: OfflineRegion?,
    offlineMetadata: OfflineRegionMetadata?,
): String? = (offlineMetadata?.regionId ?: offlineRegion?.id?.toString())
    ?.takeIf { it.isNotBlank() }
    ?.let { "offline:$it" }

fun shouldDiscardWipForRegionOpen(
    previousMapOpenKey: String?,
    nextMapOpenKey: String?,
): Boolean = previousMapOpenKey != null &&
        nextMapOpenKey != null &&
        previousMapOpenKey != nextMapOpenKey

internal enum class RouteRecordingEntryGuardResult {
    NO_ACTIVE_REGION,
    ALLOW_EXISTING_DRAFT,
    REQUIRES_LOCATION_CHECK,
}

internal fun resolveRouteRecordingEntryGuard(
    hasActiveRegion: Boolean,
    hasRecordingDraft: Boolean,
): RouteRecordingEntryGuardResult = when {
    !hasActiveRegion -> RouteRecordingEntryGuardResult.NO_ACTIVE_REGION
    hasRecordingDraft -> RouteRecordingEntryGuardResult.ALLOW_EXISTING_DRAFT
    else -> RouteRecordingEntryGuardResult.REQUIRES_LOCATION_CHECK
}

internal enum class ActiveRegionLocationValidationResult {
    CONTINUE,
    CANCEL_OUTSIDE_ACTIVE_REGION,
    LOCATION_UNAVAILABLE,
}

internal fun resolveActiveRegionLocationValidationResult(
    hasResolvedLocation: Boolean,
    isUserInsideActiveRegion: Boolean,
): ActiveRegionLocationValidationResult = when {
    !hasResolvedLocation -> ActiveRegionLocationValidationResult.LOCATION_UNAVAILABLE
    !isUserInsideActiveRegion -> ActiveRegionLocationValidationResult.CANCEL_OUTSIDE_ACTIVE_REGION
    else -> ActiveRegionLocationValidationResult.CONTINUE
}

fun resolveOnlineStyleSelection(
    baseMapStyles: List<MapStyle>,
    preferredStyleId: String?,
): ResolvedStyleSelection? {
    val resolvedStyleId = when {
        preferredStyleId != null && baseMapStyles.isEmpty() -> preferredStyleId
        preferredStyleId != null && baseMapStyles.any { style -> style.id == preferredStyleId } -> preferredStyleId
        else -> baseMapStyles.firstOrNull()?.id
    } ?: return null

    return ResolvedStyleSelection(
        styleId = resolvedStyleId,
        styleUri = getStyleURL(resolvedStyleId),
    )
}

fun resolveOfflineStyleSelection(
    styleUri: String?,
    metadataJson: String?,
): ResolvedStyleSelection {
    val resolvedStyleUri = styleUri?.takeIf { it.isNotBlank() } ?: DEFAULT_MAP_STYLE
    val metadata = parseOfflineRegionMetadata(metadataJson)
    return ResolvedStyleSelection(
        styleId = metadata.styleId ?: getStyleIdFromURL(resolvedStyleUri),
        styleUri = resolvedStyleUri,
    )
}

fun resolveDefaultStyleSelection(): ResolvedStyleSelection = ResolvedStyleSelection(
    styleId = null,
    styleUri = DEFAULT_MAP_STYLE,
)

fun emptyOnlineStyleBucket(): StyleStateBucket = StyleStateBucket(
    requestedStyleUri = null,
)

fun StyleStateBucket.withRequestedStyle(selection: ResolvedStyleSelection): StyleStateBucket {
    if (requestedStyleUri == selection.styleUri) {
        return if (selectedStyleId == selection.styleId) {
            this
        } else {
            copy(selectedStyleId = selection.styleId)
        }
    }

    return copy(
        selectedStyleId = selection.styleId,
        requestedStyleUri = selection.styleUri,
        loadedStyleUri = null,
        loadedStyleJson = null,
        tileSettings = emptyMap(),
        layerGroups = emptyMap(),
    )
}

fun StyleStateBucket.clearRequestedStyle(): StyleStateBucket = copy(
    requestedStyleUri = null,
    loadedStyleUri = null,
    loadedStyleJson = null,
    tileSettings = emptyMap(),
    layerGroups = emptyMap(),
)

fun StyleStateBucket.withLoadedStyle(
    styleUri: String,
    styleJson: String?,
    styleId: String?,
    parsedTileSettings: Map<String, TileSource>,
    parsedLayerGroups: Map<String, LayerGroup>,
): StyleStateBucket = copy(
    selectedStyleId = styleId,
    loadedStyleUri = styleUri,
    loadedStyleJson = styleJson,
    tileSettings = parsedTileSettings,
    layerGroups = parsedLayerGroups,
)

fun resolveBaseMapChoice(
    baseMapStyles: List<MapStyle>,
    styleId: String?,
): MapStyle? = styleId?.let { resolvedId ->
    baseMapStyles.firstOrNull { it.id == resolvedId } ?: MapStyle(
        id = resolvedId,
        label = resolvedId,
    )
}

fun resolveDefaultSelectedSourcesForOfflineDownload(
    tileSources: Map<String, TileSource>,
    layerGroups: Map<String, LayerGroup>,
): Set<String> {
    if (tileSources.isEmpty() || layerGroups.isEmpty()) return emptySet()

    val sourceByLayerId = buildMap {
        tileSources.forEach { (sourceId, source) ->
            source.layers.forEach { layer -> put(layer.id, sourceId) }
        }
    }
    val visibleGroups = layerGroups.values.filter { it.visible }
    if (visibleGroups.isEmpty()) return emptySet()

    val selectedSources = mutableSetOf<String>()
    visibleGroups.forEach { group ->
        group.layers.forEach { layer ->
            sourceByLayerId[layer.id]?.let(selectedSources::add)
        }
    }

    if (selectedSources.isNotEmpty()) return selectedSources

    val normalizedSources = tileSources.mapValues { (_, source) ->
        normalizeSelectionTokens(source.id, source.label)
    }
    visibleGroups.forEach { group ->
        val groupTokens = normalizeSelectionTokens(group.id, group.label)
        normalizedSources.forEach { (sourceId, sourceTokens) ->
            val hasMatch = groupTokens.any { token ->
                sourceTokens.any { sourceToken ->
                    token == sourceToken ||
                            token.contains(sourceToken) ||
                            sourceToken.contains(token)
                }
            }
            if (hasMatch) selectedSources.add(sourceId)
        }
    }

    return selectedSources
}

private fun normalizeSelectionTokens(vararg values: String): Set<String> = values
    .flatMap { value ->
        value.lowercase()
            .replace(Regex("[^a-z0-9]+"), " ")
            .split(" ")
            .filter { it.length > 2 }
    }
    .toSet()
