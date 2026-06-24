package com.dmcdev.yama.library

import java.text.DateFormat
import java.time.Instant
import java.util.Date

private fun libraryDateTimeFormatter(): DateFormat =
    DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT)

internal fun formatLibraryDateTime(timestampMs: Long): String =
    libraryDateTimeFormatter().format(Date(timestampMs))

internal fun String.toLibraryDateTime(): String = runCatching {
    formatLibraryDateTime(Instant.parse(this).toEpochMilli())
}.getOrElse { this }
