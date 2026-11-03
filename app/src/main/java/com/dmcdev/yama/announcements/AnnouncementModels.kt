package com.dmcdev.yama.announcements

import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

/** IDs are ordered read cursors, shared by every device for the same account. */
internal data class Announcement(
    val id: Int,
    val title: String,
    val summary: String,
    val contentFormat: String,
    val bodyMarkdown: String?,
    val expiresAt: String?,
    val minAndroidVersionCode: Int?,
    /** Optional so cache snapshots written by older app versions still load. */
    val publishedAt: String? = null,
) {
    /** Device-local publication date; absent for older cached records. */
    fun publicationDateLabel(
        zone: ZoneId = ZoneId.systemDefault(),
        locale: Locale = Locale.getDefault(),
    ): String? = publishedAt?.let { timestamp ->
        runCatching {
            val date = OffsetDateTime.parse(timestamp).toInstant().atZone(zone)
            DateTimeFormatter
                .ofLocalizedDate(FormatStyle.MEDIUM)
                .withLocale(locale)
                .format(date)
        }.getOrNull()
    }

    fun isExpired(now: Instant): Boolean = expiresAt?.let {
        runCatching { !OffsetDateTime.parse(it).toInstant().isAfter(now) }.getOrDefault(false)
    } ?: false
}

internal data class AnnouncementCache(
    val acknowledgedThrough: Int = 0,
    val pendingAcknowledgements: List<Int> = emptyList(),
    val items: List<Announcement> = emptyList(),
) {
    fun recordAcknowledgement(id: Int): AnnouncementCache {
        require(id > 0)
        if (id <= acknowledgedThrough) return this
        return copy(
            acknowledgedThrough = id,
            pendingAcknowledgements = (pendingAcknowledgements + id).distinct().sorted(),
        )
    }

    fun confirmServerCursor(cursor: Int): AnnouncementCache {
        require(cursor >= 0)
        return copy(
            acknowledgedThrough = maxOf(acknowledgedThrough, cursor),
            pendingAcknowledgements = pendingAcknowledgements.filter { it > cursor },
        )
    }

    fun appendFetched(fetched: List<Announcement>): AnnouncementCache = copy(
        items = (items + fetched).associateBy(Announcement::id)
            .toSortedMap().values.toList(),
    )

    /** Replace the successfully scanned unread range, preserving acknowledged
     *  history and any acknowledgement committed during an in-flight fetch. */
    fun reconcileUnread(scanStartId: Int, fetched: List<Announcement>): AnnouncementCache {
        val protectedThrough = maxOf(scanStartId, acknowledgedThrough)
        return copy(items = items.filter { it.id <= protectedThrough })
            .appendFetched(fetched)
    }
}

/**
 * Do not skip a version-incompatible announcement: it blocks all later IDs.
 * HTML is deliberately not supported in slice 1 and likewise cannot be skipped.
 */
internal fun pendingMarkdownAnnouncements(
    state: AnnouncementCache,
    installedVersionCode: Int,
    now: Instant = Instant.now(),
): List<Announcement> = buildList {
    for (announcement in state.items.sortedBy(Announcement::id)) {
        if (announcement.id <= state.acknowledgedThrough || announcement.isExpired(now)) continue
        if ((announcement.minAndroidVersionCode ?: 0) > installedVersionCode) break
        if (announcement.contentFormat != "markdown" || announcement.bodyMarkdown.isNullOrBlank()) break
        add(announcement)
    }
}
