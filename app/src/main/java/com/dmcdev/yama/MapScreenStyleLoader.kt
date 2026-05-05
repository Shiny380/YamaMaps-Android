package com.dmcdev.yama
import com.dmcdev.yama.offline.*
import com.dmcdev.yama.settings.*
import com.dmcdev.yama.feedback.*
import com.dmcdev.yama.files.*


import android.util.Log
import com.dmcdev.yama.utils.getStyleIdFromURL
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style

internal fun createMapScreenStyleLoadedCallback(
    currentStyleUri: String?,
    activeMode: MapMode,
    onlineStyleState: StyleStateBucket,
    offlineStyleState: StyleStateBucket,
    currentMapOpenKey: String?,
    onlineRegion: NavRegion?,
    persistedOnlineStyleId: String?,
    mapViewModel: MapViewModel,
    mapView: MapView,
    onOnlineStyleStateChange: (StyleStateBucket) -> Unit,
    onOfflineStyleStateChange: (StyleStateBucket) -> Unit,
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
        runCatching { parseStyleJson(loadedStyle) }
            .onSuccess { pair ->
                parsedTileSettings = pair.first
                parsedLayerGroups = pair.second
            }
            .onFailure { exception ->
                Log.w(
                    MAP_SCREEN_TAG,
                    "Failed to parse loaded style for $styleUri; ignoring stale callback",
                    exception,
                )
            }
    }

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
            if (onlineRegion != null && persistedOnlineStyleId != resolvedStyleId) {
                mapViewModel.setOnlineStyleId(resolvedStyleId)
            }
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
}
