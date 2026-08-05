package com.dmcdev.yama


import android.os.Parcelable
import com.dmcdev.yama.subscriptions.EntitlementAccessLevel
import kotlinx.parcelize.Parcelize

@Parcelize
data class MapStyle(
    val id: String,
    val label: String,
) : Parcelable

@Parcelize
data class TileSource(
    val id: String,
    val label: String,
    val type: String? = null,
    val isRaster: Boolean = false,
    val layers: MutableList<LayerProps>,
    val legend: SourceLegend? = null,
    val provider: String? = null,
) : Parcelable

@Parcelize
data class LayerGroup(
    val id: String,
    val label: String,
    var isRaster: Boolean = false,
    val layers: MutableList<LayerProps>,
    var visible: Boolean = true,
    var opacity: Float = 0.6f,
    val avoidOverlap: Boolean = false,
    val access: EntitlementAccessLevel = EntitlementAccessLevel.FREE,
    val displayOrder: Int = DEFAULT_DISPLAY_ORDER,
) : Parcelable {
    companion object {
        const val DEFAULT_DISPLAY_ORDER = Int.MAX_VALUE
    }
}

fun orderedLayerGroups(layerGroups: Map<String, LayerGroup>): List<LayerGroup> =
    layerGroups.values.sortedWith(
        compareBy<LayerGroup> { it.displayOrder }
            .thenBy { it.id }
    )

@Parcelize
data class LayerProps(
    val id: String,
) : Parcelable

data class TilesetEnabled(
    val tileSource: TileSource,
    var enabled: Boolean,
)

data class ResolvedStyleSelection(
    val styleId: String?,
    val styleUri: String,
)

data class OfflineRegionMetadata(
    val regionId: String? = null,
    val sourceRegionId: String? = null,
    val sourceRegionName: String? = null,
    val userLabel: String? = null,
    val styleId: String? = null,
)

data class StyleStateBucket(
    val selectedStyleId: String? = null,
    val requestedStyleUri: String? = null,
    val loadedStyleUri: String? = null,
    val loadedStyleJson: String? = null,
    val tileSettings: Map<String, TileSource> = emptyMap(),
    val layerGroups: Map<String, LayerGroup> = emptyMap(),
)
