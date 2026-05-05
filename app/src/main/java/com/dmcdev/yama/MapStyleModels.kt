package com.dmcdev.yama
import com.dmcdev.yama.offline.*
import com.dmcdev.yama.settings.*
import com.dmcdev.yama.feedback.*
import com.dmcdev.yama.files.*


import android.os.Parcelable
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
    val isRaster: Boolean = false,
    val layers: MutableList<LayerProps>,
    val legend: SourceLegend? = null,
) : Parcelable

@Parcelize
data class LayerGroup(
    val id: String,
    val label: String,
    var isRaster: Boolean = false,
    val layers: MutableList<LayerProps>,
    var visible: Boolean = true,
    var opacity: Float = 0.6f,
) : Parcelable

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
