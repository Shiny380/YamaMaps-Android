package com.dmcdev.yama.draw

import org.junit.Assert.assertEquals
import org.junit.Test

class SavedCanvasManagementMessagesTest {
    @Test
    fun deleteMessage_keepsCloudOutWhenCloudCopyIsRetained() {
        assertEquals("Plan deleted.", buildSavedCanvasDeleteSuccessMessage(syncedCanvas(), false))
    }

    @Test
    fun deleteMessage_includesCloudWhenCloudCopyIsDeleted() {
        assertEquals(
            "Plan deleted from device and cloud.",
            buildSavedCanvasDeleteSuccessMessage(syncedCanvas(), true),
        )
    }

    private fun syncedCanvas() = SavedCanvas(
        id = "plan-1",
        userId = "user-1",
        regionId = "region-1",
        info = CanvasInfo(title = "Plan", notes = ""),
        createdAtEpochMs = 1L,
        updatedAtEpochMs = 1L,
        drawings = emptyList(),
        cloud = SavedCanvasCloudState(syncEnabled = true),
    )
}
