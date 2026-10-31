package com.dmcdev.yama.announcements

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.io.IOException
import java.util.UUID

private class FakeHistoryRemote(
    var cursor: Int,
    val records: List<Announcement>,
) : AnnouncementRemote {
    var online = true
    val requestedBefore = mutableListOf<Int?>()
    val acknowledged = mutableListOf<Int>()

    override suspend fun serverCursor(): Int {
        if (!online) throw IOException("offline")
        return cursor
    }

    override suspend fun fetchAfter(id: Int, limit: Int): List<Announcement> = emptyList()

    override suspend fun fetchHistory(
        throughId: Int,
        beforeId: Int?,
        limit: Int,
    ): List<Announcement> {
        if (!online) throw IOException("offline")
        requestedBefore += beforeId
        return records.filter { it.id <= throughId && (beforeId == null || it.id < beforeId) }
            .sortedByDescending(Announcement::id)
            .take(limit)
    }

    override suspend fun acknowledge(id: Int): Int {
        acknowledged += id
        return id
    }
}

@RunWith(AndroidJUnit4::class)
class AnnouncementHistoryInstrumentedTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    private fun item(id: Int) = Announcement(
        id = id,
        title = "Announcement $id",
        summary = "Description $id",
        contentFormat = "markdown",
        bodyMarkdown = "**Announcement $id**",
        expiresAt = null,
        minAndroidVersionCode = null,
    )

    @Test
    fun historyPaginatesWithoutAcknowledgingAndReopensFromCacheOffline() = runBlocking {
        val user = "announcement-history-test-${UUID.randomUUID()}"
        val file = File(File(context.filesDir, "announcement_state"),
            "${AnnouncementLocalStore.fileKey(user)}.json")
        try {
            val remote = FakeHistoryRemote(45, (1..45).map(::item))
            val history = AnnouncementHistoryController(context, user) { remote }

            history.start()
            assertEquals((45 downTo 26).toList(), history.announcements.map { it.id })
            assertTrue(history.hasMore)
            history.loadNextPage()
            assertEquals((45 downTo 6).toList(), history.announcements.map { it.id })
            history.loadNextPage()
            assertEquals((45 downTo 1).toList(), history.announcements.map { it.id })
            assertFalse(history.hasMore)
            assertEquals(listOf(null, 26, 6), remote.requestedBefore)
            assertTrue(remote.acknowledged.isEmpty())

            val cached = AnnouncementLocalStore(context).read(user)
            assertEquals(45, cached.acknowledgedThrough)
            assertEquals(45, cached.items.size)
            assertTrue(cached.pendingAcknowledgements.isEmpty())

            remote.online = false
            val offline = AnnouncementHistoryController(context, user) { remote }
            offline.start()
            assertEquals((45 downTo 1).toList(), offline.announcements.map { it.id })
            assertTrue(offline.errorMessage != null)
            assertTrue(remote.acknowledged.isEmpty())
        } finally {
            file.delete()
        }
    }

    @Test
    fun offlineLocalAcknowledgementAlsoAppearsInHistory() = runBlocking {
        val user = "announcement-history-test-${UUID.randomUUID()}"
        val file = File(File(context.filesDir, "announcement_state"),
            "${AnnouncementLocalStore.fileKey(user)}.json")
        try {
            AnnouncementLocalStore(context).update(user) { state ->
                state.appendFetched(listOf(item(1), item(2))).recordAcknowledgement(1)
            }
            val remote = FakeHistoryRemote(0, emptyList()).also { it.online = false }
            val history = AnnouncementHistoryController(context, user) { remote }
            history.start()
            assertEquals(listOf(1), history.announcements.map { it.id })
            assertTrue(AnnouncementLocalStore(context).read(user).pendingAcknowledgements.contains(1))
        } finally {
            file.delete()
        }
    }
}
