package com.dmcdev.yama.map.screen

import android.util.Log
import com.dmcdev.yama.DEFAULT_MAP_STYLE
import com.dmcdev.yama.LayerGroup
import com.dmcdev.yama.MAP_SCREEN_TAG
import com.dmcdev.yama.MapViewModel
import com.dmcdev.yama.StyleStateBucket
import com.dmcdev.yama.TileSource
import com.dmcdev.yama.map.featureTypel.MapMode
import com.dmcdev.yama.map.featureTypel.mergeLayerGroupOverrides
import com.dmcdev.yama.map.featureTypel.resolveLayerOverrideKey
import com.dmcdev.yama.map.layer.MapLabelDisplayMode
import com.dmcdev.yama.map.layer.applyLayerSettings
import com.dmcdev.yama.map.layer.applyMapLabelDisplay
import com.dmcdev.yama.map.layer.parseStyleJson
import com.dmcdev.yama.utils.getStyleIdFromURL
import com.dmcdev.yama.withLoadedStyle
import org.json.JSONObject
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style

internal fun createMapScreenStyleLoadedCallback(
    currentStyleUri: String?,
    activeMode: MapMode,
    onlineStyleState: StyleStateBucket,
    offlineStyleState: StyleStateBucket,
    currentMapOpenKey: String?,
    mapViewModel: MapViewModel,
    mapView: MapView,
    onOnlineStyleStateChange: (StyleStateBucket) -> Unit,
    onOfflineStyleStateChange: (StyleStateBucket) -> Unit,
    onRasterDemSourceIdChange: (String?) -> Unit,
    onRasterDemElevationChange: (Double?) -> Unit,
    onLocationStyleLoaded: () -> Unit,
    currentMapLabelDisplayMode: () -> MapLabelDisplayMode = { MapLabelDisplayMode.NATIVE_ENGLISH },
): (Style) -> Unit = onStyleLoaded@{ loadedStyle ->
    val styleUri = runCatching { loadedStyle.uri }
        .onFailure { exception ->
            Log.w(
                MAP_SCREEN_TAG,
                "Ignoring stale style callback while current request=$currentStyleUri",
                exception,
            )
        }
        .getOrNull() ?: return@onStyleLoaded

    if (styleUri != currentStyleUri) {
        Log.d(
            MAP_SCREEN_TAG,
            "Ignoring outdated style callback for $styleUri while current request=$currentStyleUri"
        )
        return@onStyleLoaded
    }

    val styleJson = runCatching { loadedStyle.json }
        .onFailure { exception ->
            Log.w(
                MAP_SCREEN_TAG,
                "Failed to read style json for $styleUri; treating callback as stale",
                exception,
            )
        }
        .getOrNull()

    Log.d(
        MAP_SCREEN_TAG,
        "onStyleLoaded: style.uri=$styleUri, isDefault=${styleUri == DEFAULT_MAP_STYLE}"
    )
    var parsedTileSettings = emptyMap<String, TileSource>()
    var parsedLayerGroups = emptyMap<String, LayerGroup>()
    if (styleUri != DEFAULT_MAP_STYLE) {
        if (!isUsableLoadedStyleJson(styleUri, styleJson)) {
            Log.w(MAP_SCREEN_TAG, "Ignoring style with missing or invalid JSON: $styleUri")
            return@onStyleLoaded
        }
        val validatedStyleJson = styleJson?.takeIf { it.isNotBlank() }
            ?: return@onStyleLoaded
        val parsed = runCatching { parseStyleJson(validatedStyleJson) }
            .onFailure { exception ->
                Log.w(MAP_SCREEN_TAG, "Failed to parse style JSON for $styleUri", exception)
            }
            .getOrNull() ?: return@onStyleLoaded
        parsedTileSettings = parsed.first
        parsedLayerGroups = parsed.second
        // Our online styles expose configurable layers; an empty result is not ready.
        if (activeMode == MapMode.ONLINE &&
            styleUri.contains("/be/styles/") &&
            parsedLayerGroups.isEmpty()
        ) {
            Log.w(MAP_SCREEN_TAG, "Ignoring online style without layer groups: $styleUri")
            return@onStyleLoaded
        }
    }
    val rasterDemSourceId = resolveRasterDemSourceId(parsedTileSettings)
    Log.d(
        MAP_SCREEN_TAG,
        if (rasterDemSourceId == null) {
            "No raster-dem source found for style $styleUri"
        } else {
            "Using raster-dem source $rasterDemSourceId for style $styleUri"
        }
    )
    onRasterDemSourceIdChange(rasterDemSourceId)
    onRasterDemElevationChange(null)

    val resolvedStyleId = when (activeMode) {
        MapMode.ONLINE -> getStyleIdFromURL(styleUri) ?: onlineStyleState.selectedStyleId
        MapMode.OFFLINE -> offlineStyleState.selectedStyleId ?: getStyleIdFromURL(styleUri)
    }
    val layerOverrideKey = resolveLayerOverrideKey(
        mapOpenKey = currentMapOpenKey,
        styleId = resolvedStyleId,
        styleUri = styleUri,
    )
    val mergedLayerGroups = mergeLayerGroupOverrides(
        parsedLayerGroups = parsedLayerGroups,
        overrides = mapViewModel.getLayerOverridesForKey(layerOverrideKey),
    )

    when (activeMode) {
        MapMode.ONLINE -> {
            onOnlineStyleStateChange(
                onlineStyleState.withLoadedStyle(
                    styleUri = styleUri,
                    styleJson = styleJson,
                    styleId = resolvedStyleId,
                    parsedTileSettings = parsedTileSettings,
                    parsedLayerGroups = mergedLayerGroups,
                )
            )
        }

        MapMode.OFFLINE -> {
            onOfflineStyleStateChange(
                offlineStyleState.withLoadedStyle(
                    styleUri = styleUri,
                    styleJson = styleJson,
                    styleId = resolvedStyleId,
                    parsedTileSettings = parsedTileSettings,
                    parsedLayerGroups = mergedLayerGroups,
                )
            )
        }
    }
    if (mergedLayerGroups.isNotEmpty()) {
        applyLayerSettings(mergedLayerGroups, mapView)
    }
    applyMapLabelDisplay(loadedStyle, styleJson, currentMapLabelDisplayMode())
    onLocationStyleLoaded()
}

internal fun isUsableLoadedStyleJson(styleUri: String, styleJson: String?): Boolean {
    if (styleUri == DEFAULT_MAP_STYLE) return true
    if (styleJson.isNullOrBlank()) return false
    return runCatching {
        val json = JSONObject(styleJson)
        json.optJSONObject("sources") != null &&
                json.optJSONArray("layers") != null &&
                (!json.has("layer-groups") || json.optJSONObject("layer-groups") != null)
    }.getOrDefault(false)
}

internal fun resolveRasterDemSourceId(tileSources: Map<String, TileSource>): String? =
    tileSources.entries.firstOrNull { it.value.type == "raster-dem" }?.key
