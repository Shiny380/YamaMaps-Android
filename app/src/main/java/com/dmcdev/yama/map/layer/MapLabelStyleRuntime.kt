package com.dmcdev.yama.map.layer

import android.util.Log
import org.maplibre.android.maps.Style
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.layers.SymbolLayer

private const val LABEL_STYLE_TAG = "MapLabelDisplay"

/** Only symbol text-field properties change; no style or tile reload is performed. */
internal fun applyMapLabelDisplay(
    style: Style,
    originalStyleJson: String?,
    mode: MapLabelDisplayMode,
) {
    if (originalStyleJson.isNullOrBlank()) return
    val planned = runCatching { mapLabelStyleExpressions(originalStyleJson, mode) }
        .onFailure { Log.w(LABEL_STYLE_TAG, "Unable to read original map label expressions", it) }
        .getOrNull() ?: return

    for (id in planned.skippedLayerIds) {
        Log.w(
            LABEL_STYLE_TAG,
            "Unrecognised localizable text-field in layer $id; leaving unchanged"
        )
    }

    for (layer in planned.layers) {
        runCatching {
            val symbol = style.getLayer(layer.layerId) as? SymbolLayer ?: return@runCatching
            val expression = Expression.Converter.convert(layer.expression.toString())
            symbol.setProperties(PropertyFactory.textField(expression))
        }.onFailure {
            Log.w(LABEL_STYLE_TAG, "Could not update text-field for " + layer.layerId, it)
        }
    }
}
