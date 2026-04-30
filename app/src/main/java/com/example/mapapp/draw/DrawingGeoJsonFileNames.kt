package com.example.mapapp.draw

import com.example.mapapp.utils.normalizeFileNameWithExtension
import com.example.mapapp.utils.stripOptionalFileExtension
import java.time.LocalDate

fun buildDrawingExportFileName(
    regionId: String?,
    canvasName: String?,
    selectedDrawingId: Long?,
    scope: ExportScope,
    format: DrawingExportFormat,
    exportDate: LocalDate = LocalDate.now(),
): String {
    val fileNameParts = buildList {
        add(sanitizeDrawingExportFileNamePart(regionId, fallback = "region"))
        add(sanitizeDrawingExportFileNamePart(canvasName, fallback = "canvas"))
        if (scope == ExportScope.SelectedDrawing && selectedDrawingId != null) {
            add("drawing-$selectedDrawingId")
        }
        add(exportDate.toString())
    }

    return "${fileNameParts.joinToString(separator = "_")}${format.fileExtension}"
}

fun buildGeoJsonExportFileName(
    regionId: String?,
    canvasName: String?,
    selectedDrawingId: Long?,
    scope: ExportScope,
    exportDate: LocalDate = LocalDate.now(),
): String = buildDrawingExportFileName(
    regionId = regionId,
    canvasName = canvasName,
    selectedDrawingId = selectedDrawingId,
    scope = scope,
    format = DrawingExportFormat.GeoJson,
    exportDate = exportDate,
)

fun normalizeDrawingExportFileName(
    fileName: String,
    format: DrawingExportFormat,
): String {
    return normalizeFileNameWithExtension(
        stripDrawingExportFileExtension(fileName),
        format.fileExtension,
    )
}

fun normalizeGeoJsonFileName(fileName: String): String {
    return normalizeDrawingExportFileName(fileName, DrawingExportFormat.GeoJson)
}

fun stripGeoJsonFileExtension(fileName: String): String =
    stripDrawingExportFileExtension(fileName)

fun stripDrawingExportFileExtension(fileName: String): String = DrawingExportFormat.entries
    .fold(fileName.trim()) { normalizedFileName, format ->
        stripOptionalFileExtension(normalizedFileName, format.fileExtension)
    }

private fun sanitizeDrawingExportFileNamePart(
    value: String?,
    fallback: String,
): String {
    val sanitized = value
        ?.trim()
        ?.replace(Regex("[^A-Za-z0-9._-]+"), "-")
        ?.trim('-', '_', '.')

    return sanitized?.takeIf { it.isNotEmpty() } ?: fallback
}
