package com.dmcdev.yama.map.layer

import com.dmcdev.yama.LayerGroup
import com.dmcdev.yama.MapViewModel
import com.dmcdev.yama.StyleStateBucket
import com.dmcdev.yama.map.featureTypel.MapMode
import com.dmcdev.yama.orderedLayerGroups
import org.maplibre.android.maps.MapView

internal data class MapScreenLayerController(
    val closeLayersAndApply: () -> Unit,
    val updateLayerVisibility: (String, Boolean) -> Unit,
    val updateExclusiveLayerVisibility: (String, Boolean) -> Unit,
    val updateLayerOpacity: (String, Float) -> Unit,
    val updateAllowLayering: (Boolean) -> Unit,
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

    fun canMutateLayerGroup(groupId: String): Boolean {
        val currentGroup = currentLayerGroups()[groupId] ?: return false
        return mapViewModel.canAccessLayerGroup(currentGroup)
    }

    fun updateRenderedLayerGroup(
        groupId: String,
        transform: (LayerGroup) -> LayerGroup,
    ): Map<String, LayerGroup> {
        val currentGroups = currentLayerGroups()
        val updatedGroups = updateLayerGroups(
            currentGroups = currentGroups,
            groupId = groupId,
            transform = transform,
        )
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

    fun persistAllowLayeringOverride(
        allowLayering: Boolean,
    ) {
        activeLayerOverrideKey?.let { overrideKey ->
            mapViewModel.updateAllowLayering(
                layerOverrideKey = overrideKey,
                allowLayering = allowLayering,
            )
        }
    }

    return MapScreenLayerController(
        closeLayersAndApply = {
            onCloseLayers()
            applyLayerSettings(currentLayerGroups(), mapView)
        },
        updateLayerVisibility = { groupId, isVisible ->
            if (canMutateLayerGroup(groupId)) {
                val updatedGroups =
                    updateRenderedLayerGroup(groupId) { it.copy(visible = isVisible) }
                persistLayerGroupOverride(groupId = groupId, visible = isVisible)
                applyLayerSettings(updatedGroups, mapView)
            }
        },
        updateExclusiveLayerVisibility = { groupId, isVisible ->
            if (canMutateLayerGroup(groupId)) {
                val currentGroups = currentLayerGroups()
                val update = if (isVisible) {
                    selectExclusiveLayerGroup(currentGroups, groupId)
                } else {
                    LayerGroupVisibilityUpdate(
                        groups = updateLayerGroups(
                            currentGroups = currentGroups,
                            groupId = groupId,
                            transform = { it.copy(visible = false) },
                        ),
                        changedGroupIds = setOf(groupId),
                    )
                }
                when (activeMode) {
                    MapMode.ONLINE -> onOnlineStyleStateChange(
                        currentStyleState().copy(layerGroups = update.groups)
                    )

                    MapMode.OFFLINE -> onOfflineStyleStateChange(
                        currentStyleState().copy(layerGroups = update.groups)
                    )
                }
                update.changedGroupIds.forEach { changedGroupId ->
                    persistLayerGroupOverride(
                        groupId = changedGroupId,
                        visible = update.groups.getValue(changedGroupId).visible,
                    )
                }
                applyLayerSettings(update.groups, mapView)
            }
        },
        updateLayerOpacity = { groupId, opacity ->
            if (canMutateLayerGroup(groupId)) {
                val updatedGroups = updateRenderedLayerGroup(groupId) { it.copy(opacity = opacity) }
                persistLayerGroupOverride(groupId = groupId, opacity = opacity)
                applyLayerSettings(updatedGroups, mapView)
            }
        },
        updateAllowLayering = { allowLayering ->
            persistAllowLayeringOverride(allowLayering)
            if (!allowLayering) {
                val update = normalizeExclusiveLayerGroups(currentLayerGroups())
                if (update.changedGroupIds.isNotEmpty()) {
                    when (activeMode) {
                        MapMode.ONLINE -> onOnlineStyleStateChange(
                            currentStyleState().copy(layerGroups = update.groups)
                        )

                        MapMode.OFFLINE -> onOfflineStyleStateChange(
                            currentStyleState().copy(layerGroups = update.groups)
                        )
                    }
                    update.changedGroupIds.forEach { changedGroupId ->
                        persistLayerGroupOverride(
                            groupId = changedGroupId,
                            visible = update.groups.getValue(changedGroupId).visible,
                        )
                    }
                    applyLayerSettings(update.groups, mapView)
                }
            }
        },
    )
}

internal data class LayerGroupVisibilityUpdate(
    val groups: Map<String, LayerGroup>,
    val changedGroupIds: Set<String>,
)

internal fun selectExclusiveLayerGroup(
    currentGroups: Map<String, LayerGroup>,
    selectedGroupId: String,
    canAccessLayerGroup: (LayerGroup) -> Boolean = { true },
): LayerGroupVisibilityUpdate {
    val selectedGroup = currentGroups[selectedGroupId]
        ?: return LayerGroupVisibilityUpdate(currentGroups, emptySet())
    if (!canAccessLayerGroup(selectedGroup)) {
        return LayerGroupVisibilityUpdate(currentGroups, emptySet())
    }

    val changedGroupIds = mutableSetOf<String>()
    val updatedGroups = currentGroups.mapValues { (groupId, group) ->
        if (!group.avoidOverlap) {
            return@mapValues group
        }

        val shouldBeVisible = groupId == selectedGroupId
        if (group.visible == shouldBeVisible) {
            group
        } else {
            changedGroupIds += groupId
            group.copy(
                layers = group.layers.toMutableList(),
                visible = shouldBeVisible,
            )
        }
    }
    return LayerGroupVisibilityUpdate(updatedGroups, changedGroupIds)
}

internal fun normalizeExclusiveLayerGroups(
    currentGroups: Map<String, LayerGroup>,
): LayerGroupVisibilityUpdate {
    val firstVisibleGroupId = orderedLayerGroups(currentGroups)
        .firstOrNull { it.avoidOverlap && it.visible }
        ?.id
        ?: return LayerGroupVisibilityUpdate(currentGroups, emptySet())

    return selectExclusiveLayerGroup(currentGroups, firstVisibleGroupId)
}

internal fun updateLayerGroups(
    currentGroups: Map<String, LayerGroup>,
    groupId: String,
    canAccessLayerGroup: (LayerGroup) -> Boolean = { true },
    transform: (LayerGroup) -> LayerGroup,
): Map<String, LayerGroup> {
    val currentGroup = currentGroups[groupId] ?: return currentGroups
    if (!canAccessLayerGroup(currentGroup)) {
        return currentGroups
    }
    val updatedGroup = transform(
        currentGroup.copy(
            layers = currentGroup.layers.toMutableList(),
        )
    )
    return currentGroups + (groupId to updatedGroup)
}
