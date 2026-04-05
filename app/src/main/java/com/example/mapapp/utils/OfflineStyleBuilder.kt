package com.example.mapapp.utils

import android.content.Context
import android.net.Uri
import android.util.Log
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

private const val OFFLINE_STYLE_DIR = "offline_styles"
private const val TAG = "OfflineStyleBuilder"

fun buildFilteredStyleJson(
    styleJson: String,
    selectedSourceIds: Set<String>
): String? {
    if (selectedSourceIds.isEmpty()) {
        Log.w(TAG, "buildFilteredStyleJson called with no selected sources")
        return null
    }

    val root = JSONObject(styleJson)
    val originalSources = root.optJSONObject("sources") ?: return null

    val filteredSources = JSONObject()
    val allowedSourceIds = mutableSetOf<String>()
    for (sourceId in selectedSourceIds) {
        if (originalSources.has(sourceId)) {
            filteredSources.put(sourceId, originalSources.get(sourceId))
            allowedSourceIds.add(sourceId)
        }
    }
    val missingSourceIds = selectedSourceIds - allowedSourceIds
    if (missingSourceIds.isNotEmpty()) {
        Log.w(TAG, "Selected sources missing from style: $missingSourceIds")
    }
    if (allowedSourceIds.isEmpty()) {
        Log.w(TAG, "None of the selected sources are present in the loaded style")
        return null
    }

    root.put("sources", filteredSources)

    val originalLayers = root.optJSONArray("layers") ?: JSONArray()
    val filteredLayers = JSONArray()
    val allLayers = mutableListOf<JSONObject>()
    val allLayerIds = mutableSetOf<String>()
    for (i in 0 until originalLayers.length()) {
        val layer = originalLayers.optJSONObject(i) ?: continue
        allLayers.add(layer)
        layer.optString("id").takeIf { it.isNotBlank() }?.let(allLayerIds::add)
    }

    val keptLayerIds = mutableSetOf<String>()
    for (layer in allLayers) {
        val sourceId = layer.optString("source")
        val keep = sourceId.isEmpty() || allowedSourceIds.contains(sourceId)
        if (keep) {
            filteredLayers.put(layer)
            layer.optString("id").takeIf { it.isNotBlank() }?.let(keptLayerIds::add)
        }
    }

    val sanitizedLayers = JSONArray()
    val removedRefLayers = mutableListOf<String>()
    for (i in 0 until filteredLayers.length()) {
        val layer = filteredLayers.optJSONObject(i) ?: continue
        val layerId = layer.optString("id")
        val refLayerId = layer.optString("ref")
        if (refLayerId.isNotBlank() && !keptLayerIds.contains(refLayerId)) {
            removedRefLayers += if (layerId.isNotBlank()) "$layerId -> $refLayerId" else "(unnamed) -> $refLayerId"
            continue
        }
        sanitizedLayers.put(layer)
    }
    if (removedRefLayers.isNotEmpty()) {
        Log.w(
            TAG,
            "Removing ${removedRefLayers.size} layers with dangling ref targets after filtering: $removedRefLayers"
        )
    }
    root.put("layers", sanitizedLayers)

    val layerGroups = root.optJSONObject("layer-groups")
    if (layerGroups != null) {
        val filteredGroups = JSONObject()
        val keys = layerGroups.keys()
        while (keys.hasNext()) {
            val groupId = keys.next()
            val group = layerGroups.optJSONObject(groupId) ?: continue
            val groupLayers = group.optJSONArray("layers") ?: continue

            val newGroupLayers = JSONArray()
            for (idx in 0 until groupLayers.length()) {
                val layerId = groupLayers.optString(idx)
                if (keptLayerIds.contains(layerId)) {
                    newGroupLayers.put(layerId)
                }
            }

            if (newGroupLayers.length() > 0) {
                val newGroup = JSONObject(group.toString())
                newGroup.put("layers", newGroupLayers)
                filteredGroups.put(groupId, newGroup)
            }
        }
        root.put("layer-groups", filteredGroups)
    }

    Log.d(
        TAG,
        "Filtered style summary: keptSources=${allowedSourceIds.size}/${originalSources.length()}, " +
                "keptLayers=${sanitizedLayers.length()}/${allLayers.size}, selectedSources=$selectedSourceIds"
    )
    return root.toString()
}

fun saveOfflineStyleJson(
    context: Context,
    regionId: String,
    styleJson: String
): String {
    val dir = File(context.filesDir, OFFLINE_STYLE_DIR)
    if (!dir.exists()) {
        dir.mkdirs()
    }

    val sanitizedRegionId = regionId.replace(Regex("[^a-zA-Z0-9._-]"), "_")
    val timePart = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss"))
    val file = File(dir, "${sanitizedRegionId}_$timePart.json")
    file.writeText(styleJson)
    return Uri.fromFile(file).toString()
}
