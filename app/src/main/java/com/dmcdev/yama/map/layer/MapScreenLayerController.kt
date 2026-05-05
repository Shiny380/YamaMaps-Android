package com.dmcdev.yama.map.layer

import com.dmcdev.yama.LayerGroup
import com.dmcdev.yama.MapViewModel
import com.dmcdev.yama.StyleStateBucket
import com.dmcdev.yama.map.model.MapMode
import org.maplibre.android.maps.MapView

internal data class MapScreenLayerController(
    val closeLayersAndApply: () -> Unit,
    val updateLayerVisibility: (String, Boolean) -> Unit,
    val updateLayerOpacity: (String, Float) -> Unit,
)

internal fun createMapScreenLayerController(
    activeMode: MapMode,
    currentOnlineStyleState: () -> StyleStateBucket,
    currentOfflineStyleState: () -> StyleStateBucket,
    activeLayerOverrideKey: String?,
    mapViewModel: MapViewModel,
    mapView: MapView,
    onOnlineStyleStateChange: (StyleStateBucket) -> Unit,
    onOfflineStyleStateChange: (StyleStateBucket) -> Unit,
    onCloseLayers: () -> Unit,
): MapScreenLayerController {
    fun currentStyleState(): StyleStateBucket = when (activeMode) {
        MapMode.ONLINE -> currentOnlineStyleState()
        MapMode.OFFLINE -> currentOfflineStyleState()
    }

    fun currentLayerGroups(): Map<String, LayerGroup> = when (activeMode) {
        MapMode.ONLINE -> currentOnlineStyleState().layerGroups
        MapMode.OFFLINE -> currentOfflineStyleState().layerGroups
    }

    fun updateRenderedLayerGroup(
        groupId: String,
        transform: (LayerGroup) -> LayerGroup,
    ): Map<String, LayerGroup> {
        val currentGroups = currentLayerGroups()
        val updatedGroups = updateLayerGroups(currentGroups, groupId, transform)
        if (updatedGroups === currentGroups) return currentGroups

        when (activeMode) {
            MapMode.ONLINE -> onOnlineStyleStateChange(
                currentStyleState().copy(layerGroups = updatedGroups)
            )

            MapMode.OFFLINE -> onOfflineStyleStateChange(
                currentStyleState().copy(layerGroups = updatedGroups)
            )
        }
        return updatedGroups
    }

    fun persistLayerGroupOverride(
        groupId: String,
        visible: Boolean? = null,
        opacity: Float? = null,
    ) {
        activeLayerOverrideKey?.let { overrideKey ->
            mapViewModel.updateLayerGroupOverride(
                layerOverrideKey = overrideKey,
                groupId = groupId,
                visible = visible,
                opacity = opacity,
            )
        }
    }

    return MapScreenLayerController(
        closeLayersAndApply = {
            onCloseLayers()
            applyLayerSettings(currentLayerGroups(), mapView)
        },
        updateLayerVisibility = { groupId, isVisible ->
            val updatedGroups = updateRenderedLayerGroup(groupId) { it.copy(visible = isVisible) }
            persistLayerGroupOverride(groupId = groupId, visible = isVisible)
            applyLayerSettings(updatedGroups, mapView)
        },
        updateLayerOpacity = { groupId, opacity ->
            val updatedGroups = updateRenderedLayerGroup(groupId) { it.copy(opacity = opacity) }
            persistLayerGroupOverride(groupId = groupId, opacity = opacity)
            applyLayerSettings(updatedGroups, mapView)
        },
    )
}

internal fun updateLayerGroups(
    currentGroups: Map<String, LayerGroup>,
    groupId: String,
    transform: (LayerGroup) -> LayerGroup,
): Map<String, LayerGroup> {
    val currentGroup = currentGroups[groupId] ?: return currentGroups
    val updatedGroup = transform(
        currentGroup.copy(
            layers = currentGroup.layers.toMutableList(),
        )
    )
    return currentGroups + (groupId to updatedGroup)
}
