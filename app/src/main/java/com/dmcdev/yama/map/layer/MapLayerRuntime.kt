package com.dmcdev.yama.map.layer

import android.util.Log
import com.dmcdev.yama.LayerGroup
import com.dmcdev.yama.LayerProps
import com.dmcdev.yama.MAP_SCREEN_TAG
import com.dmcdev.yama.TileSource
import com.dmcdev.yama.parseSourceLegend
import org.json.JSONException
import org.json.JSONObject
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.layers.PropertyFactory

fun parseStyleJson(
    style: Style,
): Pair<Map<String, TileSource>, Map<String, LayerGroup>> = parseStyleJson(style.json)

internal fun parseStyleJson(
    styleJson: String,
): Pair<Map<String, TileSource>, Map<String, LayerGroup>> {
    val parsedSources = mutableMapOf<String, TileSource>()
    val parsedGroups = mutableMapOf<String, LayerGroup>()
    val parsedGroupsTmp = mutableMapOf<String, List<String>>()

    fun String.toHumanReadable() = this.replace(Regex("[_-]"), " ").split(" ")
        .joinToString(" ") { it.replaceFirstChar(Char::uppercase) }

    try {
        val rootObject = JSONObject(styleJson)

        val jsonSources = rootObject.getJSONObject("sources")
        for (key in jsonSources.keys()) {
            val source = jsonSources.getJSONObject(key)
            val sourceType = source.optString("type").ifEmpty { null }
            val isRaster = sourceType == "raster"
            parsedSources[key] = TileSource(
                id = key,
                label = key.toHumanReadable(),
                type = sourceType,
                isRaster = isRaster,
                layers = mutableListOf(),
                legend = parseSourceLegend(source),
                provider = source.optJSONObject("metadata")
                    ?.optString("provider")
                    ?.trim()
                    ?.ifEmpty { null },
            )
        }

        if (!rootObject.has("layer-groups")) {
            return Pair(parsedSources, parsedGroups)
        }
        val jsonLayerGroups = rootObject.getJSONObject("layer-groups")
        for (key in jsonLayerGroups.keys()) {
            val group = jsonLayerGroups.getJSONObject(key)
            val label = group.getString("label")
            val jsonLayers = group.getJSONArray("layers")
            parsedGroupsTmp[key] = buildList {
                for (index in 0 until jsonLayers.length()) {
                    add(jsonLayers.getString(index))
                }
            }
            parsedGroups[key] = LayerGroup(
                id = key,
                label = label,
                isRaster = false,
                layers = mutableListOf(),
                avoidOverlap = group.optBoolean("avoid_overlap", false),
            )
        }

        val jsonLayers = rootObject.getJSONArray("layers")
        for (index in 0 until jsonLayers.length()) {
            val layer = jsonLayers.getJSONObject(index)

            val sourceName = layer.optString("source")
            if (sourceName.isEmpty()) {
                continue
            }
            val layerSource = parsedSources[sourceName]!!

            val id = layer.getString("id")
            val layerGroupTmp = parsedGroupsTmp.filter { it.value.contains(id) }
            if (layerGroupTmp.isEmpty()) {
                continue
            }
            val layerGroup = parsedGroups[layerGroupTmp.keys.first()]!!

            val layout = layer.optJSONObject("layout")
            val visibility = layout?.optString("visibility", "visible") ?: "visible"
            layerGroup.visible = visibility == "visible"

            var opacity = 0.6f
            val paint = layer.optJSONObject("paint")
            val rasterOpacityJson = paint?.opt("raster-opacity")

            if (rasterOpacityJson is Number) {
                opacity = rasterOpacityJson.toFloat()
            } else if (rasterOpacityJson is JSONObject) {
                rasterOpacityJson.optJSONArray("stops")?.let { stops ->
                    if (stops.length() > 0) {
                        val lastStop = stops.optJSONArray(stops.length() - 1)
                        lastStop?.let {
                            if (it.length() == 2) {
                                opacity = it.optDouble(1, opacity.toDouble()).toFloat()
                            }
                        }
                    }
                }
            }
            layerGroup.opacity = opacity

            if (layerSource.isRaster && layerSource.layers.isNotEmpty()) {
                throw Exception("more than one layer for a raster source")
            } else if (layerSource.isRaster) {
                layerGroup.isRaster = true
            }

            layerSource.layers.add(LayerProps(id))
            layerGroup.layers.add(LayerProps(id))
        }
    } catch (exception: JSONException) {
        Log.e(MAP_SCREEN_TAG, "Error parsing server style JSON", exception)
    }
    val tileSources = parsedSources.filter { sourceEntry ->
        sourceEntry.value.layers.isNotEmpty() || sourceEntry.value.type == "raster-dem"
    }
    val layerGroups = parsedGroups.filter { it.value.layers.isNotEmpty() }
    return Pair(tileSources, layerGroups)
}

fun applyLayerSettings(
    settings: Map<String, LayerGroup>,
    mapView: MapView,
) {
    mapView.getMapAsync { map ->
        map.getStyle { style ->
            for (entry in settings) {
                val layerGroup = entry.value
                for (layer in layerGroup.layers) {
                    val currentLayer = style.getLayer(layer.id)
                    val visible = if (layerGroup.visible) "visible" else "none"
                    currentLayer!!.setProperties(
                        PropertyFactory.rasterOpacity(layerGroup.opacity),
                        PropertyFactory.visibility(visible),
                    )
                }
            }
        }
    }
}
