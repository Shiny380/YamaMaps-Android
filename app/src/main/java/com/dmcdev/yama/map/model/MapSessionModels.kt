package com.dmcdev.yama
import com.dmcdev.yama.offline.*
import com.dmcdev.yama.settings.*
import com.dmcdev.yama.feedback.*
import com.dmcdev.yama.files.*


data class SavedMapCamera(
    val latitude: Double,
    val longitude: Double,
    val zoom: Double,
    val bearing: Double,
    val tilt: Double,
)

data class LayerGroupOverride(
    val visible: Boolean? = null,
    val opacity: Float? = null,
)

fun resolveLayerOverrideKey(
    mapOpenKey: String?,
    styleId: String?,
    styleUri: String?,
): String? {
    val resolvedMapKey = mapOpenKey?.takeIf { it.isNotBlank() } ?: return null
    val resolvedStyleKey = styleId?.takeIf { it.isNotBlank() }
        ?: styleUri?.takeIf { it.isNotBlank() }
        ?: return null
    return "$resolvedMapKey|$resolvedStyleKey"
}

fun shouldRestoreSavedCamera(
    previousMapOpenKey: String?,
    nextMapOpenKey: String?,
    savedCamera: SavedMapCamera?,
): Boolean = previousMapOpenKey != null &&
        previousMapOpenKey == nextMapOpenKey &&
        savedCamera != null

fun mergeLayerGroupOverrides(
    parsedLayerGroups: Map<String, LayerGroup>,
    overrides: Map<String, LayerGroupOverride>,
): Map<String, LayerGroup> {
    if (parsedLayerGroups.isEmpty() || overrides.isEmpty()) return parsedLayerGroups

    return parsedLayerGroups.mapValues { (groupId, group) ->
        val override = overrides[groupId] ?: return@mapValues group
        group.copy(
            layers = group.layers.toMutableList(),
            visible = override.visible ?: group.visible,
            opacity = override.opacity ?: group.opacity,
        )
    }
}
