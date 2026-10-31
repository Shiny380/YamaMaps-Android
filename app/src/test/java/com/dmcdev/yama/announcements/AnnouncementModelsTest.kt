package com.dmcdev.yama.announcements

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.ZoneId
import java.util.Locale

class AnnouncementModelsTest {
    private val now = Instant.parse("2026-10-31T00:00:00Z")

    private fun announcement(
        id: Int,
        format: String = "markdown",
        minimumBuild: Int? = null,
        expiry: String? = null,
    ) = Announcement(
        id = id,
        title = "Announcement $id",
        summary = "Summary $id",
        contentFormat = format,
        bodyMarkdown = if (format == "markdown") "Body $id" else null,
        expiresAt = expiry,
        minAndroidVersionCode = minimumBuild,
    )

    @Test
    fun pendingQueueSkipsExpiredButStopsAtFirstIncompatibleBuild() {
        val cache = AnnouncementCache(
            items = listOf(
                announcement(1, expiry = "2026-10-30T00:00:00Z"),
                announcement(2),
                announcement(3, minimumBuild = 22),
                announcement(4),
            ),
        )
        assertEquals(
            listOf(2),
            pendingMarkdownAnnouncements(cache, installedVersionCode = 21, now = now)
                .map(Announcement::id),
        )
    }

    @Test
    fun htmlBlocksQueueUntilHtmlSliceIsImplemented() {
        val cache = AnnouncementCache(
            items = listOf(announcement(1), announcement(2, format = "html"), announcement(3)),
        )
        assertEquals(
            listOf(1),
            pendingMarkdownAnnouncements(cache, installedVersionCode = 21, now = now)
                .map(Announcement::id),
        )
    }

    @Test
    fun localAcknowledgementsAdvanceUiWithoutServerAndRetainUploadQueue() {
        val initial = AnnouncementCache(items = listOf(announcement(1), announcement(2)))
        val first = initial.recordAcknowledgement(1)
        assertEquals(1, first.acknowledgedThrough)
        assertEquals(listOf(1), first.pendingAcknowledgements)
        assertEquals(
            listOf(2),
            pendingMarkdownAnnouncements(first, installedVersionCode = 21, now = now)
                .map(Announcement::id),
        )
        val second = first.recordAcknowledgement(2).recordAcknowledgement(2)
        assertEquals(listOf(1, 2), second.pendingAcknowledgements)

        val synced = second.confirmServerCursor(1)
        assertEquals(2, synced.acknowledgedThrough)
        assertEquals(listOf(2), synced.pendingAcknowledgements)
        assertTrue(synced.confirmServerCursor(2).pendingAcknowledgements.isEmpty())
    }

    @Test
    fun newerServerCursorDoesNotRegressLocalCursor() {
        val local = AnnouncementCache()
            .recordAcknowledgement(1)
            .confirmServerCursor(3)
        assertEquals(3, local.acknowledgedThrough)
        assertTrue(local.pendingAcknowledgements.isEmpty())
        assertEquals(3, local.confirmServerCursor(0).acknowledgedThrough)
    }

    @Test
    fun successfulScanPrunesInactiveUnreadNoticesWithoutDiscardingReadHistory() {
        val cache = AnnouncementCache(
            acknowledgedThrough = 1,
            pendingAcknowledgements = listOf(1),
            items = listOf(announcement(1), announcement(2, format = "html"), announcement(3)),
        )
        val updated = cache.reconcileUnread(scanStartId = 1, fetched = listOf(announcement(3)))
        assertEquals(listOf(1, 3), updated.items.map { it.id })
        assertEquals(listOf(1), updated.pendingAcknowledgements)
        assertEquals(1, updated.acknowledgedThrough)
    }

    @Test
    fun paginationMergeDeduplicatesAndSortsById() {
        val cache = AnnouncementCache(items = listOf(announcement(3), announcement(1)))
            .appendFetched(listOf(announcement(3), announcement(2)))
        assertEquals(listOf(1, 2, 3), cache.items.map(Announcement::id))
    }

    @Test
    fun publishedDateUsesDeviceTimeZoneAndHandlesLegacyEntries() {
        val published = announcement(7).copy(publishedAt = "2026-10-30T18:45:00.123Z")
        assertEquals(
            "31 Oct 2026",
            published.publicationDateLabel(ZoneId.of("Australia/Sydney"), Locale.UK),
        )
        assertEquals(null, announcement(8).publicationDateLabel())
        assertEquals(null, announcement(9).copy(publishedAt = "invalid").publicationDateLabel())
    }

    @Test
    fun expiryBoundaryIsInclusive() {
        assertTrue(announcement(1, expiry = "2026-10-31T00:00:00Z").isExpired(now))
        assertFalse(announcement(2, expiry = "2026-11-01T00:00:00Z").isExpired(now))
    }
}
