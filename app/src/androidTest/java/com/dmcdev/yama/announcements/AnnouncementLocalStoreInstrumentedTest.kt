package com.dmcdev.yama.announcements

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class AnnouncementLocalStoreInstrumentedTest {
    @Test
    fun localAcknowledgementAndContentSurviveStoreRecreationAndStayPerUser() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val userId = "announcement-test-${UUID.randomUUID()}"
        val otherUser = "announcement-test-${UUID.randomUUID()}"
        val directory = File(context.filesDir, "announcement_state")

        try {
            val original = AnnouncementLocalStore(context)
            original.update(userId) { state ->
                state.copy(
                    items = listOf(
                        Announcement(
                            id = 12,
                            title = "Offline map update",
                            summary = "A new map is available",
                            contentFormat = "markdown",
                            bodyMarkdown = "![Map](https://yamamaps.com/map.png)",
                            expiresAt = null,
                            minAndroidVersionCode = null,
                            publishedAt = "2026-10-31T02:00:00Z",
                        ),
                    ),
                ).recordAcknowledgement(12)
            }

            val reopened = AnnouncementLocalStore(context)
            val persisted = reopened.read(userId)
            assertEquals(12, persisted.acknowledgedThrough)
            assertEquals(listOf(12), persisted.pendingAcknowledgements)
            assertEquals(1, persisted.items.size)
            assertEquals("Offline map update", persisted.items.single().title)
            assertEquals("2026-10-31T02:00:00Z", persisted.items.single().publishedAt)
            assertTrue(reopened.read(otherUser).pendingAcknowledgements.isEmpty())

            reopened.update(userId) { it.confirmServerCursor(12) }
            assertTrue(AnnouncementLocalStore(context).read(userId).pendingAcknowledgements.isEmpty())
        } finally {
            listOf(userId, otherUser).forEach { id ->
                File(directory, "${AnnouncementLocalStore.fileKey(id)}.json").delete()
            }
        }
    }
}
