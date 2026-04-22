package com.example.mapapp.draw

import java.time.LocalDate

fun buildGeoJsonExportFileName(
    regionId: String?,
    canvasName: String?,
    selectedDrawingId: Long?,
    scope: ExportScope,
    exportDate: LocalDate = LocalDate.now(),
): String {
    val fileNameParts = buildList {
        add(sanitizeGeoJsonFileNamePart(regionId, fallback = "region"))
        add(sanitizeGeoJsonFileNamePart(canvasName, fallback = "canvas"))
        if (scope == ExportScope.SelectedDrawing && selectedDrawingId != null) {
            add("drawing-$selectedDrawingId")
        }
        add(exportDate.toString())
    }

    return "${fileNameParts.joinToString(separator = "_")}.geojson"
}

fun normalizeGeoJsonFileName(fileName: String): String {
    val trimmedName = fileName.trim()
    return if (trimmedName.endsWith(".geojson", ignoreCase = true)) {
        trimmedName
    } else {
        "$trimmedName.geojson"
    }
}

private fun sanitizeGeoJsonFileNamePart(
    value: String?,
    fallback: String,
): String {
    val sanitized = value
        ?.trim()
        ?.replace(Regex("[^A-Za-z0-9._-]+"), "-")
        ?.trim('-', '_', '.')

    return sanitized?.takeIf { it.isNotEmpty() } ?: fallback
}
