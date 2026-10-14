package com.dmcdev.yama.draw.cloud

import com.dmcdev.yama.draw.SavedCanvas
import com.dmcdev.yama.draw.SavedCanvasPublishState
import com.dmcdev.yama.draw.SavedCanvasStore

interface GeoJsonPublishCloudDataSource {
    suspend fun getPublishMetadata(documentId: String): GeoJsonPublishMetadata

    suspend fun publishOrRebuildDocument(
        documentId: String,
        requestBody: GeoJsonPublishUpsertRequest? = null,
        expectedVersion: Int? = null,
    ): GeoJsonPublishUpsertResponse

    suspend fun patchPublishMetadata(
        documentId: String,
        requestBody: GeoJsonPublishMetadataPatchRequest,
    )

    suspend fun unpublishDocument(documentId: String)
}

class CanvasPublishController(
    private val canvasStore: SavedCanvasStore,
    private val publishApi: GeoJsonPublishCloudDataSource,
) {
    suspend fun refreshPublishState(savedCanvas: SavedCanvas): SavedCanvas =
        withLatestPublishDocumentId(savedCanvas) { latest, documentId ->
            try {
                val metadata = publishApi.getPublishMetadata(documentId)
                persistPublishState(
                    latest,
                    metadata.toSavedCanvasPublishState(),
                )
            } catch (_: GeoJsonCloudException.NotFound) {
                clearPublishState(latest)
            }
        } ?: clearPublishState(requireLatestCanvas(savedCanvas))

    suspend fun publishDocument(
        savedCanvas: SavedCanvas,
        request: GeoJsonPublishUpsertRequest,
    ): SavedCanvas {
        val latest = requireLatestCanvas(savedCanvas)
        val documentId = requirePublishDocumentId(latest)
        val response = publishApi.publishOrRebuildDocument(
            documentId = documentId,
            requestBody = request,
            expectedVersion = latest.cloud.cloudVersion,
        )
        val partiallyUpdated = persistPublishState(
            latest,
            latest.publish.mergePublishUpsertResponse(response),
        )
        return refreshPublishStateAfterPublish(partiallyUpdated)
    }

    suspend fun rebuildPublishedSnapshot(savedCanvas: SavedCanvas): SavedCanvas {
        val latest = requireLatestCanvas(savedCanvas)
        val documentId = requirePublishDocumentId(latest)
        val response = publishApi.publishOrRebuildDocument(
            documentId = documentId,
            expectedVersion = latest.cloud.cloudVersion,
        )
        val partiallyUpdated = persistPublishState(
            latest,
            latest.publish.mergePublishUpsertResponse(response),
        )
        return refreshPublishStateAfterPublish(partiallyUpdated)
    }

    suspend fun patchPublishMetadata(
        savedCanvas: SavedCanvas,
        request: GeoJsonPublishMetadataPatchRequest,
    ): SavedCanvas {
        val latest = requireLatestCanvas(savedCanvas)
        val documentId = requirePublishDocumentId(latest)
        publishApi.patchPublishMetadata(
            documentId = documentId,
            requestBody = request,
        )
        return refreshPublishState(latest)
    }

    suspend fun unpublishDocument(savedCanvas: SavedCanvas): SavedCanvas {
        val latest = requireLatestCanvas(savedCanvas)
        val documentId = requirePublishDocumentId(latest)
        publishApi.unpublishDocument(documentId)
        return clearPublishState(latest)
    }

    private suspend fun requireLatestCanvas(savedCanvas: SavedCanvas): SavedCanvas =
        canvasStore.loadCanvas(
            userId = savedCanvas.userId,
            regionId = savedCanvas.regionId,
            canvasId = savedCanvas.id,
        ) ?: throw IllegalStateException("This plan is no longer available locally.")

    private suspend fun persistPublishState(
        savedCanvas: SavedCanvas,
        publishState: SavedCanvasPublishState,
    ): SavedCanvas = canvasStore.saveCanvas(
        canvas = savedCanvas.copy(publish = publishState),
    )

    private suspend fun clearPublishState(savedCanvas: SavedCanvas): SavedCanvas =
        canvasStore.saveCanvas(
            canvas = savedCanvas.copy(publish = SavedCanvasPublishState()),
        )

    private suspend fun refreshPublishStateAfterPublish(savedCanvas: SavedCanvas): SavedCanvas =
        runCatching { refreshPublishState(savedCanvas) }
            .getOrElse { savedCanvas }

    private suspend fun <T> withLatestPublishDocumentId(
        savedCanvas: SavedCanvas,
        block: suspend (SavedCanvas, String) -> T,
    ): T? {
        val latest = requireLatestCanvas(savedCanvas)
        val documentId = latest.publishDocumentIdOrNull() ?: return null
        return block(latest, documentId)
    }

    private fun requirePublishDocumentId(savedCanvas: SavedCanvas): String =
        savedCanvas.publishDocumentIdOrNull()
            ?: throw IllegalStateException("Enable or restore private sync before managing publish state.")
}

private fun SavedCanvas.publishDocumentIdOrNull(): String? =
    cloud.cloudDocumentId?.takeIf(String::isNotBlank)

private fun GeoJsonPublishMetadata.toSavedCanvasPublishState(): SavedCanvasPublishState =
    SavedCanvasPublishState(
        publishedDocumentId = id,
        publishedSlug = slug,
        publishedTitle = title,
        publishedDescription = description,
        publishedVisibility = visibility.wireValue,
        publishedModerationStatus = moderationStatus,
        publishedSourceVersion = sourceVersion,
        publishedSizeBytes = sizeBytes,
        publishedBbox = bbox?.toList().orEmpty(),
        publishedCentroid = centroid?.toList().orEmpty(),
        publishedReportCount = reportCount,
        publishedCreatedAt = createdAt,
        publishedUpdatedAt = updatedAt,
    )

private fun SavedCanvasPublishState.mergePublishUpsertResponse(
    response: GeoJsonPublishUpsertResponse,
): SavedCanvasPublishState = copy(
    publishedDocumentId = response.publishedDocumentId,
    publishedSlug = response.slug,
    publishedVisibility = response.visibility.wireValue,
    publishedSourceVersion = response.sourceVersion,
)
