package com.dmcdev.yama.draw

import org.json.JSONObject

internal const val DRAWING_NAME_PROPERTY = "name"
internal const val DRAWING_NOTES_PROPERTY = "notes"

internal fun JSONObject.appendDrawingInfoProperties(drawing: MapDrawing) {
    drawing.name
        .takeIf(String::isNotBlank)
        ?.let { put(DRAWING_NAME_PROPERTY, it) }
    drawing.notes
        .takeIf(String::isNotBlank)
        ?.let { put(DRAWING_NOTES_PROPERTY, it) }
}

internal fun JSONObject?.toDrawingInfo(): CanvasInfo = CanvasInfo(
    title = optTrimmedStringOrNull(DRAWING_NAME_PROPERTY),
    notes = optBlankStringAsEmpty(DRAWING_NOTES_PROPERTY),
)

internal fun JSONObject?.optTrimmedStringOrNull(name: String): String? =
    this?.optString(name)
        ?.trim()
        ?.takeIf(String::isNotEmpty)

private fun JSONObject?.optBlankStringAsEmpty(name: String): String =
    this?.optString(name)
        .orEmpty()
        .takeUnless(String::isBlank)
        .orEmpty()
