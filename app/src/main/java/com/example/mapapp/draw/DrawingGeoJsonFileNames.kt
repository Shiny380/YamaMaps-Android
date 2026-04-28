package com.example.mapapp.draw

import com.example.mapapp.utils.normalizeFileNameWithExtension
import com.example.mapapp.utils.stripOptionalFileExtension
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
    return normalizeFileNameWithExtension(fileName, ".geojson")
}

fun stripGeoJsonFileExtension(fileName: String): String =
    stripOptionalFileExtension(fileName, ".geojson")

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
