package com.dmcdev.yama.announcements

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.UUID

private class DelayedAnnouncementRemote : AnnouncementRemote {
    val scanning = CompletableDeferred<Unit>()
    val releaseScan = CompletableDeferred<Unit>()

    override suspend fun serverCursor() = 0

    override suspend fun fetchAfter(id: Int, limit: Int): List<Announcement> {
        scanning.complete(Unit)
        releaseScan.await()
        return emptyList()
    }

    override suspend fun fetchHistory(
        throughId: Int, beforeId: Int?, limit: Int,
    ): List<Announcement> = emptyList()

    override suspend fun acknowledge(id: Int): Int = id
}

@RunWith(AndroidJUnit4::class)
class AnnouncementCoordinatorInstrumentedTest {
    @Test
    fun localAcknowledgementWinsOverConcurrentNetworkRefresh() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val userId = "announcement-race-${UUID.randomUUID()}"
        val path = File(
            File(context.filesDir, "announcement_state"),
            "${AnnouncementLocalStore.fileKey(userId)}.json",
        )
        val original = Announcement(
            id = 1,
            title = "Offline announcement",
            summary = "Previously downloaded",
            contentFormat = "markdown",
            bodyMarkdown = "Message",
            expiresAt = null,
            minAndroidVersionCode = null,
        )

        try {
            val store = AnnouncementLocalStore(context)
            store.update(userId) { it.appendFetched(listOf(original)) }
            val remote = DelayedAnnouncementRemote()
            val coordinator = AnnouncementCoordinator(context, userId) { remote }
            coordinator.loadCached()
            assertEquals(1, coordinator.current?.id)

            val refresh = async { coordinator.refresh() }
            remote.scanning.await()
            // The server scan is suspended; the local Next/Done must not wait.
            coordinator.acknowledgeCurrent()
            assertEquals(null, coordinator.current)

            remote.releaseScan.complete(Unit)
            refresh.await()

            val saved = store.read(userId)
            assertEquals(1, saved.acknowledgedThrough)
            assertEquals(listOf(1), saved.pendingAcknowledgements)
            assertTrue(saved.items.any { it.id == 1 })
        } finally {
            path.delete()
        }
    }
}
