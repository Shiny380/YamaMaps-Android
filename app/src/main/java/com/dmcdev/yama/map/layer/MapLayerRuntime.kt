package com.dmcdev.yama.map.layer

import android.util.Log
import com.dmcdev.yama.LayerGroup
import com.dmcdev.yama.LayerProps
import com.dmcdev.yama.MAP_SCREEN_TAG
import com.dmcdev.yama.TileSource
import com.dmcdev.yama.parseSourceLegend
import com.dmcdev.yama.subscriptions.EntitlementAccessLevel
import org.json.JSONException
import org.json.JSONObject
import org.maplibre.android.maps.MapView
import org.maplibre.android.style.layers.PropertyFactory

internal fun parseStyleJson(
    styleJson: String,
): Pair<Map<String, TileSource>, Map<String, LayerGroup>> {
    val parsedSources = mutableMapOf<String, TileSource>()
    val parsedGroups = linkedMapOf<String, LayerGroup>()
    val layerGroupIdByLayerId = mutableMapOf<String, String>()

    try {
        val rootObject = JSONObject(styleJson)
        val sourceLabels = rootObject.optJSONObject("source-labels")

        val jsonSources = rootObject.getJSONObject("sources")
        for (key in jsonSources.keys()) {
            val source = jsonSources.getJSONObject(key)
            val sourceType = source.optString("type").ifEmpty { null }
            val isRaster = sourceType == "raster"
            parsedSources[key] = TileSource(
                id = key,
                label = resolveSourceLabel(key, sourceLabels),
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
        val orderedLayerGroupEntries = jsonLayerGroups.keys().asSequence()
            .map { groupId -> groupId to jsonLayerGroups.getJSONObject(groupId) }
            .sortedWith(
                compareBy<Pair<String, JSONObject>> { (_, group) -> group.displayOrder() }
                    .thenBy { (groupId, _) -> groupId }
            )

        for ((groupId, group) in orderedLayerGroupEntries) {
            val label = group.getString("label")
            val jsonLayers = group.getJSONArray("layers")
            for (index in 0 until jsonLayers.length()) {
                layerGroupIdByLayerId.putIfAbsent(jsonLayers.getString(index), groupId)
            }
            parsedGroups[groupId] = LayerGroup(
                id = groupId,
                label = label,
                isRaster = false,
                layers = mutableListOf(),
                visible = false,
                avoidOverlap = group.optBoolean("avoid_overlap", false),
                access = EntitlementAccessLevel.fromServerValue(group.optString("access")),
                displayOrder = group.displayOrder(),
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
            val layerGroupId = layerGroupIdByLayerId[id] ?: continue
            val layerGroup = parsedGroups.getValue(layerGroupId)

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
    return Pair(tileSources, parsedGroups)
}

internal fun resolveSourceLabel(
    sourceId: String,
    sourceLabels: JSONObject?,
): String {
    val customLabel = (sourceLabels?.opt(sourceId) as? String)
        ?.trim()
        ?.takeIf { it.isNotEmpty() }
    return customLabel ?: sourceId.toHumanReadableSourceLabel()
}

private fun String.toHumanReadableSourceLabel(): String =
    replace(Regex("[_-]"), " ")
        .split(" ")
        .filter(String::isNotEmpty)
        .joinToString(" ") { word -> word.replaceFirstChar(Char::uppercase) }

private fun JSONObject.displayOrder(): Int =
    (opt("display_order") as? Number)?.toInt() ?: LayerGroup.DEFAULT_DISPLAY_ORDER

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
