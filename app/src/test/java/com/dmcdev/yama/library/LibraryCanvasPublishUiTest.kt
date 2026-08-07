package com.dmcdev.yama.library

import com.dmcdev.yama.draw.CanvasInfo
import com.dmcdev.yama.draw.SavedCanvas
import com.dmcdev.yama.draw.SavedCanvasCloudDeleteState
import com.dmcdev.yama.draw.SavedCanvasCloudState
import com.dmcdev.yama.draw.SavedCanvasPublishState
import com.dmcdev.yama.draw.savedplan.shouldAutoRefreshPublishState
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LibraryCanvasPublishUiTest {
    @Test
    fun shouldAutoRefreshPublishState_returnsFalseForSyncedUnpublishedPlan() {
        val canvas = savedCanvas(
            cloud = SavedCanvasCloudState(
                syncEnabled = true,
                cloudDocumentId = "doc-1",
            ),
        )

        assertFalse(shouldAutoRefreshPublishState(canvas))
    }

    @Test
    fun shouldAutoRefreshPublishState_returnsTrueForPublishedPlan() {
        val canvas = savedCanvas(
            cloud = SavedCanvasCloudState(
                syncEnabled = true,
                cloudDocumentId = "doc-1",
            ),
            publish = SavedCanvasPublishState(
                publishedSlug = "ridge-line-a1",
            ),
        )

        assertTrue(shouldAutoRefreshPublishState(canvas))
    }

    @Test
    fun shouldAutoRefreshPublishState_returnsTrueForRestorablePublishedPlan() {
        val canvas = savedCanvas(
            cloud = SavedCanvasCloudState(
                syncEnabled = false,
                deleteState = SavedCanvasCloudDeleteState.SOFT_DELETED_PUBLISHED,
                restorableCloudDocumentId = "doc-1",
            ),
        )

        assertTrue(shouldAutoRefreshPublishState(canvas))
    }
}

private fun savedCanvas(
    cloud: SavedCanvasCloudState,
    publish: SavedCanvasPublishState = SavedCanvasPublishState(),
): SavedCanvas = SavedCanvas(
    id = "canvas-1",
    userId = "user-1",
    regionId = "region-1",
    info = CanvasInfo(title = "Canvas"),
    createdAtEpochMs = 1L,
    updatedAtEpochMs = 2L,
    drawings = emptyList(),
    cloud = cloud,
    publish = publish,
)
