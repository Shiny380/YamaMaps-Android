package com.dmcdev.yama.draw.cloud

import com.dmcdev.yama.draw.CanvasInfo
import com.dmcdev.yama.draw.SavedCanvas
import com.dmcdev.yama.draw.SavedCanvasCloudDeleteState
import com.dmcdev.yama.draw.SavedCanvasCloudState
import com.dmcdev.yama.draw.SavedCanvasPublishState
import com.dmcdev.yama.draw.SavedCanvasStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class CanvasPublishControllerTest {
    @Test
    fun refreshPublishState_populatesLocalPublishSnapshot() = runTest {
        val canvas = savedCanvas(
            cloud = SavedCanvasCloudState(
                syncEnabled = true,
                cloudDocumentId = "doc-1",
            ),
        )
        val store = CanvasPublishFakeSavedCanvasStore(canvas)
        val dataSource = FakePublishDataSource(
            publishMetadataByDocumentId = mapOf(
                "doc-1" to publishMetadata(
                    sourceDocumentId = "doc-1",
                    slug = "ridge-line",
                ),
            ),
        )

        val updatedCanvas = CanvasPublishController(store, dataSource)
            .refreshPublishState(canvas)

        assertEquals("pub-1", updatedCanvas.publish.publishedDocumentId)
        assertEquals("ridge-line", updatedCanvas.publish.publishedSlug)
        assertEquals("public", updatedCanvas.publish.publishedVisibility)
        assertEquals(42L, updatedCanvas.publish.publishedSizeBytes)
        assertEquals(updatedCanvas.publish, store.requireCanvas(canvas.id).publish)
    }

    @Test
    fun refreshPublishState_clearsSnapshotWhenPublishMetadataMissing() = runTest {
        val canvas = savedCanvas(
            cloud = SavedCanvasCloudState(
                syncEnabled = true,
                cloudDocumentId = "doc-1",
            ),
            publish = SavedCanvasPublishState(
                publishedDocumentId = "pub-1",
                publishedSlug = "old-slug",
            ),
        )
        val store = CanvasPublishFakeSavedCanvasStore(canvas)
        val dataSource = FakePublishDataSource(
            publishMetadataFailures = mapOf(
                "doc-1" to GeoJsonCloudException.NotFound(null),
            ),
        )

        val updatedCanvas = CanvasPublishController(store, dataSource)
            .refreshPublishState(canvas)

        assertNull(updatedCanvas.publish.publishedDocumentId)
        assertNull(updatedCanvas.publish.publishedSlug)
        assertTrue(store.requireCanvas(canvas.id).publish.publishedDocumentId == null)
    }

    @Test
    fun publishDocument_usesRestorableCloudDocumentIdForSoftDeletedPlans() = runTest {
        val canvas = savedCanvas(
            cloud = SavedCanvasCloudState(
                syncEnabled = false,
                deleteState = SavedCanvasCloudDeleteState.SOFT_DELETED_PUBLISHED,
                restorableCloudDocumentId = "doc-restorable",
            ),
        )
        val store = CanvasPublishFakeSavedCanvasStore(canvas)
        val dataSource = FakePublishDataSource(
            publishMetadataByDocumentId = mapOf(
                "doc-restorable" to publishMetadata(
                    sourceDocumentId = "doc-restorable",
                    slug = "restored-publish",
                ),
            ),
        )
        val controller = CanvasPublishController(store, dataSource)

        val updatedCanvas = controller.publishDocument(
            savedCanvas = canvas,
            request = GeoJsonPublishUpsertRequest(
                title = "Published",
                description = "Notes",
                visibility = GeoJsonPublishedVisibility.UNLISTED,
            ),
        )

        assertEquals("doc-restorable", dataSource.lastPublishedDocumentId)
        assertEquals("restored-publish", updatedCanvas.publish.publishedSlug)
        assertEquals("unlisted", dataSource.lastPublishRequest?.visibility?.wireValue)
    }

    @Test
    fun publishDocument_keepsImmediatePublishMirrorWhenMetadataRefreshFails() = runTest {
        val canvas = savedCanvas(
            cloud = SavedCanvasCloudState(
                syncEnabled = true,
                cloudDocumentId = "doc-1",
            ),
        )
        val store = CanvasPublishFakeSavedCanvasStore(canvas)
        val dataSource = FakePublishDataSource(
            publishMetadataFailures = mapOf(
                "doc-1" to GeoJsonCloudException.NetworkFailure(IOException("offline")),
            ),
        )

        val updatedCanvas = CanvasPublishController(store, dataSource)
            .publishDocument(
                savedCanvas = canvas,
                request = GeoJsonPublishUpsertRequest(
                    title = "Published",
                    description = "Notes",
                    visibility = GeoJsonPublishedVisibility.UNLISTED,
                ),
            )

        assertEquals("pub-1", updatedCanvas.publish.publishedDocumentId)
        assertEquals("slug-1", updatedCanvas.publish.publishedSlug)
        assertEquals(3, updatedCanvas.publish.publishedSourceVersion)
        assertEquals("unlisted", updatedCanvas.publish.publishedVisibility)
        assertEquals(updatedCanvas.publish, store.requireCanvas(canvas.id).publish)
    }
}

private class CanvasPublishFakeSavedCanvasStore(initialCanvas: SavedCanvas) : SavedCanvasStore {
    private val canvases = linkedMapOf(initialCanvas.id to initialCanvas)

    override suspend fun loadAllCanvases(userId: String): List<SavedCanvas> =
        canvases.values.toList()

    override suspend fun loadCanvas(
        userId: String,
        regionId: String,
        canvasId: String,
    ): SavedCanvas? = canvases[canvasId]

    override suspend fun saveCanvas(
        canvas: SavedCanvas,
        previousCanvasId: String?,
    ): SavedCanvas {
        previousCanvasId?.let { canvases.remove(it) }
        canvases[canvas.id] = canvas
        return canvas
    }

    fun requireCanvas(canvasId: String): SavedCanvas = requireNotNull(canvases[canvasId])
}

private class FakePublishDataSource(
    private val publishMetadataByDocumentId: Map<String, GeoJsonPublishMetadata> = emptyMap(),
    private val publishMetadataFailures: Map<String, Throwable> = emptyMap(),
) : GeoJsonPublishCloudDataSource {
    var lastPublishedDocumentId: String? = null
    var lastPublishRequest: GeoJsonPublishUpsertRequest? = null

    override suspend fun getPublishMetadata(documentId: String): GeoJsonPublishMetadata {
        publishMetadataFailures[documentId]?.let { throw it }
        return requireNotNull(publishMetadataByDocumentId[documentId])
    }

    override suspend fun publishOrRebuildDocument(
        documentId: String,
        requestBody: GeoJsonPublishUpsertRequest?,
    ): GeoJsonPublishUpsertResponse {
        lastPublishedDocumentId = documentId
        lastPublishRequest = requestBody
        return GeoJsonPublishUpsertResponse(
            publishedDocumentId = "pub-1",
            sourceDocumentId = documentId,
            sourceVersion = 3,
            slug = "slug-1",
            visibility = requestBody?.visibility ?: GeoJsonPublishedVisibility.PUBLIC,
            created = true,
        )
    }

    override suspend fun patchPublishMetadata(
        documentId: String,
        requestBody: GeoJsonPublishMetadataPatchRequest,
    ) = Unit

    override suspend fun unpublishDocument(documentId: String) = Unit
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

private fun publishMetadata(
    sourceDocumentId: String,
    slug: String,
): GeoJsonPublishMetadata = GeoJsonPublishMetadata(
    id = "pub-1",
    sourceDocumentId = sourceDocumentId,
    sourceVersion = 3,
    userId = "user-1",
    title = "Published",
    description = "Desc",
    slug = slug,
    sizeBytes = 42,
    bbox = null,
    centroid = null,
    visibility = GeoJsonPublishedVisibility.PUBLIC,
    moderationStatus = "active",
    reportCount = 0,
    createdAt = "2026-06-16T00:00:00Z",
    updatedAt = "2026-06-16T00:00:00Z",
)

private fun runTest(block: suspend () -> Unit) {
    kotlinx.coroutines.runBlocking {
        block()
    }
}
