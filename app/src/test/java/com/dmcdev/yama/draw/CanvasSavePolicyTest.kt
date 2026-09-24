package com.dmcdev.yama.draw

import com.dmcdev.yama.cloud.CloudOnlyPlanOrigin
import com.dmcdev.yama.draw.cloud.GeoJsonDocumentPermission
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CanvasSavePolicyTest {
    @Test
    fun resolveCanvasSaveMode_returnsStandard_forOrdinaryCanvas() {
        assertEquals(
            CanvasSaveMode.STANDARD,
            resolveCanvasSaveMode(savedCanvas = null, cloudOnlyOrigin = null),
        )
    }

    @Test
    fun resolveCanvasSaveMode_returnsCloudPlan_forEditableCloudOnlyPlan() {
        assertEquals(
            CanvasSaveMode.CLOUD_PLAN,
            resolveCanvasSaveMode(
                savedCanvas = null,
                cloudOnlyOrigin = cloudOrigin(GeoJsonDocumentPermission.EDITOR),
            ),
        )
    }

    @Test
    fun resolveCanvasSaveMode_returnsCopyOnly_forViewerCloudOnlyPlan() {
        assertEquals(
            CanvasSaveMode.COPY_ONLY,
            resolveCanvasSaveMode(
                savedCanvas = null,
                cloudOnlyOrigin = cloudOrigin(GeoJsonDocumentPermission.VIEWER),
            ),
        )
    }

    @Test
    fun resolveCanvasSaveMode_returnsCopyOnly_forViewerSharedSavedPlan() {
        assertEquals(
            CanvasSaveMode.COPY_ONLY,
            resolveCanvasSaveMode(
                savedCanvas = sharedSavedCanvas(GeoJsonDocumentPermission.VIEWER),
                cloudOnlyOrigin = null,
            ),
        )
    }

    @Test
    fun resolveCanvasSaveMode_returnsStandard_forEditableSharedSavedPlan() {
        assertEquals(
            CanvasSaveMode.STANDARD,
            resolveCanvasSaveMode(
                savedCanvas = sharedSavedCanvas(GeoJsonDocumentPermission.EDITOR),
                cloudOnlyOrigin = null,
            ),
        )
    }

    @Test
    fun copyOnlySaveMode_forcesCreateCopyDestination() {
        assertEquals(
            CloudOnlySaveDestination.CREATE_LOCAL_COPY,
            CanvasSaveMode.COPY_ONLY.resolveDestination(
                CloudOnlySaveDestination.UPDATE_CLOUD_PLAN,
            ),
        )
        assertEquals(
            CloudOnlySaveDestination.UPDATE_CLOUD_PLAN,
            CanvasSaveMode.CLOUD_PLAN.resolveDestination(
                CloudOnlySaveDestination.UPDATE_CLOUD_PLAN,
            ),
        )
    }

    @Test
    fun resolveCanvasIdForSave_returnsExistingId_whenNameIsUnchanged() {
        assertEquals(
            "canvas-1",
            resolveCanvasIdForSave(
                currentCanvasId = "canvas-1",
                currentCanvasName = "Field notes",
                requestedName = "Field notes",
            ),
        )
    }

    @Test
    fun resolveCanvasIdForSave_ignoresWhitespaceChanges_whenMatchingName() {
        assertEquals(
            "canvas-1",
            resolveCanvasIdForSave(
                currentCanvasId = "canvas-1",
                currentCanvasName = "Field notes",
                requestedName = "  Field notes  ",
            ),
        )
    }

    @Test
    fun resolveCanvasIdForSave_returnsNull_whenNameChanges() {
        assertNull(
            resolveCanvasIdForSave(
                currentCanvasId = "canvas-1",
                currentCanvasName = "Field notes",
                requestedName = "Field notes copy",
            ),
        )
    }

    @Test
    fun resolveCanvasIdForSave_returnsNull_whenThereIsNoExistingCanvas() {
        assertNull(
            resolveCanvasIdForSave(
                currentCanvasId = null,
                currentCanvasName = null,
                requestedName = "New canvas",
            ),
        )
    }

    private fun cloudOrigin(
        permission: GeoJsonDocumentPermission,
    ): CloudOnlyPlanOrigin = CloudOnlyPlanOrigin(
        documentId = "cloud-1",
        version = 1,
        sizeBytes = 10,
        publishedSlug = null,
        ownerUserId = "owner-1",
        permission = permission,
    )

    private fun sharedSavedCanvas(
        permission: GeoJsonDocumentPermission,
    ): SavedCanvas = SavedCanvas(
        id = "saved-1",
        userId = "user-1",
        regionId = "region-1",
        info = CanvasInfo(title = "Shared"),
        createdAtEpochMs = 1,
        updatedAtEpochMs = 1,
        drawings = emptyList(),
        cloud = SavedCanvasCloudState(
            syncEnabled = true,
            cloudDocumentId = "cloud-1",
            ownerUserId = "owner-1",
            permission = permission,
            syncStatus = SavedCanvasCloudSyncStatus.CLEAN,
        ),
    )
}
