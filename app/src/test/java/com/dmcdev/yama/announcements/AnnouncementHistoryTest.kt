package com.dmcdev.yama.announcements

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AnnouncementHistoryTest {
    private fun announcement(id: Int, format: String = "markdown") = Announcement(
        id = id,
        title = "Announcement $id",
        summary = "Description",
        contentFormat = format,
        bodyMarkdown = if (format == "markdown") "**Body**" else null,
        expiresAt = null,
        minAndroidVersionCode = null,
    )

    @Test
    fun cachedHistoryIsNewestFirstAndBoundedByLocalReadCursor() {
        val cached = AnnouncementCache(
            acknowledgedThrough = 5,
            pendingAcknowledgements = listOf(5),
            items = listOf(
                announcement(3),
                announcement(6),
                announcement(2, format = "html"),
                announcement(5),
                announcement(1),
            ),
        )

        assertEquals(listOf(5, 3, 1), cachedAnnouncementHistory(cached).map { it.id })
    }

    @Test
    fun onlyFullPageHasNextCursor() {
        val full = (1..20).reversed().map(::announcement)
        assertEquals(1, historyNextBeforeId(full, 20))
        assertNull(historyNextBeforeId(full.dropLast(1), 20))
        assertNull(historyNextBeforeId(emptyList(), 20))
    }

    @Test
    fun cachingHistoryPreservesAcknowledgementsAndOtherCachedPages() {
        val original = AnnouncementCache(
            acknowledgedThrough = 40,
            pendingAcknowledgements = listOf(39, 40),
            items = listOf(announcement(41)),
        )
        val combined = original.appendFetched(listOf(announcement(40), announcement(38)))
        assertEquals(listOf(39, 40), combined.pendingAcknowledgements)
        assertEquals(40, combined.acknowledgedThrough)
        assertEquals(listOf(38, 40, 41), combined.items.map { it.id })
    }
}
