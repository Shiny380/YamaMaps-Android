package com.dmcdev.yama
import com.dmcdev.yama.offline.*
import com.dmcdev.yama.settings.*
import com.dmcdev.yama.feedback.*
import com.dmcdev.yama.files.*


import android.os.Parcelable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import kotlinx.parcelize.Parcelize
import org.json.JSONArray
import org.json.JSONObject

private const val STYLE_LEGEND_TAG = "StyleLegend"
const val COLOR_SCALE_LEGEND_TYPE = "color-scale"
private const val COLOUR_SCALE_LEGEND_TYPE = "colour-scale"

sealed interface SourceLegend : Parcelable

@Parcelize
data class ColorScaleLegend(
    val type: String = COLOR_SCALE_LEGEND_TYPE,
    val title: String,
    val unit: String? = null,
    val items: List<ColorScaleLegendItem>,
) : SourceLegend

@Parcelize
data class ColorScaleLegendItem(
    val label: String,
    val color: String,
) : Parcelable

fun parseSourceLegend(sourceJson: JSONObject): SourceLegend? {
    if (!sourceJson.has("legend")) return null

    val legendValue = sourceJson.opt("legend") ?: return null
    val legendObject = when (legendValue) {
        is JSONObject -> legendValue
        is String -> {
            val trimmed = legendValue.trim()
            if (!trimmed.startsWith("{")) return null
            runCatching { JSONObject(trimmed) }
                .onFailure { exception ->
                    logLegendWarning("Ignoring malformed legend JSON string", exception)
                }
                .getOrNull() ?: return null
        }

        else -> return null
    }

    return when (val type = legendObject.optString("type").trim().lowercase()) {
        COLOR_SCALE_LEGEND_TYPE, COLOUR_SCALE_LEGEND_TYPE -> parseColorScaleLegend(legendObject)
        else -> {
            if (type.isNotEmpty()) {
                logLegendWarning("Ignoring unsupported legend type: $type")
            }
            null
        }
    }
}

private fun parseColorScaleLegend(legendObject: JSONObject): ColorScaleLegend? {
    val title = legendObject.optString("title").trim()
    if (title.isEmpty()) {
        logLegendWarning("Ignoring color-scale legend without a title")
        return null
    }

    val itemsJson = legendObject.optJSONArray("items")
    if (itemsJson == null || itemsJson.length() == 0) {
        logLegendWarning("Ignoring color-scale legend without items")
        return null
    }

    val items = parseColorScaleLegendItems(itemsJson)
    if (items.isEmpty()) {
        logLegendWarning("Ignoring color-scale legend with no valid items")
        return null
    }

    return ColorScaleLegend(
        title = title,
        unit = legendObject.optString("unit").trim().ifEmpty { null },
        items = items,
    )
}

private fun parseColorScaleLegendItems(itemsJson: JSONArray): List<ColorScaleLegendItem> =
    buildList {
        for (index in 0 until itemsJson.length()) {
            val item = itemsJson.optJSONObject(index) ?: continue
            val label = item.optString("label").trim()
            val color = item.optString("color").trim()
            if (label.isEmpty() || color.isEmpty()) {
                logLegendWarning("Skipping color-scale legend item missing label or color")
                continue
            }
            add(ColorScaleLegendItem(label = label, color = color))
        }
    }

private fun logLegendWarning(message: String, exception: Throwable? = null) {
    if (exception == null) {
//        Log.e(STYLE_LEGEND_TAG," $message")
    } else {
//        Log.e(STYLE_LEGEND_TAG, "$message (${exception.message})")
    }
}

fun resolveVisibleSourceLegends(
    tileSources: Map<String, TileSource>,
    layerGroups: Map<String, LayerGroup>,
): List<TileSource> {
    if (tileSources.isEmpty() || layerGroups.isEmpty()) return emptyList()

    val visibleLayerIds = layerGroups.values
        .asSequence()
        .filter { it.visible }
        .flatMap { group -> group.layers.asSequence().map { layer -> layer.id } }
        .toSet()
    if (visibleLayerIds.isEmpty()) return emptyList()

    return tileSources.values
        .asSequence()
        .filter { source -> source.legend != null }
        .filter { source -> source.layers.any { layer -> visibleLayerIds.contains(layer.id) } }
        .sortedBy { it.label.lowercase() }
        .toList()
}

fun selectFirstVisibleColorScaleLegend(visibleSourceLegends: List<TileSource>): ColorScaleLegend? =
    visibleSourceLegends
        .asSequence()
        .mapNotNull { it.legend as? ColorScaleLegend }
        .firstOrNull()

fun parseLegendColor(colorValue: String): Color? {
    val normalized = colorValue.trim().removePrefix("#")
    val argb = when (normalized.length) {
        6 -> normalized.toLongOrNull(16)?.let { 0xFF000000 or it }
        8 -> normalized.toLongOrNull(16)
        else -> null
    } ?: return null

    return Color(argb)
}

fun legendTextColor(backgroundColor: Color): Color =
    if (backgroundColor.luminance() > 0.5f) Color.Black else Color.White
