package com.dmcdev.yama.draw.savedplan

import java.text.DateFormat
import java.time.Instant
import java.util.Date

private fun savedCanvasDateTimeFormatter(): DateFormat =
    DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT)

internal fun formatSavedCanvasDateTime(timestampMs: Long): String =
    savedCanvasDateTimeFormatter().format(Date(timestampMs))

internal fun String.toSavedCanvasDateTime(): String = runCatching {
    formatSavedCanvasDateTime(Instant.parse(this).toEpochMilli())
}.getOrElse { this }
