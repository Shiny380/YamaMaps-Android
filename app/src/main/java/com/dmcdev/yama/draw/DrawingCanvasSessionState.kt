package com.dmcdev.yama.draw

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.dmcdev.yama.cloud.CloudOnlyPlanOrigin
import com.dmcdev.yama.draw.cloud.GeoJsonPublishedAuthor

/**
 * In-memory owner for drawing session state that should survive configuration changes
 * without being serialized into the saved-state Bundle.
 */
class DrawingCanvasSessionState {
    val canvasState = DrawingCanvasState()
    val wipCanvasesByRegion = mutableStateMapOf<String, CanvasDraft>()

    var loadedCanvasRegionId by mutableStateOf<String?>(null)
    var lastOpenedMapRegionKey by mutableStateOf<String?>(null)
    var currentCanvasSourceId by mutableStateOf<String?>(null)
    var currentCloudOnlyOrigin by mutableStateOf<CloudOnlyPlanOrigin?>(null)
    var currentCanvasCommunityPublished by mutableStateOf(false)
    var currentCanvasCommunityPublishedAuthor by mutableStateOf<GeoJsonPublishedAuthor?>(null)
    var currentCanvasInfo by mutableStateOf<CanvasInfo?>(null)
    var currentCanvasBaseline by mutableStateOf<CanvasDraftBaseline>(CanvasDraftBaseline.Empty)
    var isCurrentCanvasTransient by mutableStateOf(false)

    var currentCanvasName: String?
        get() = currentCanvasInfo?.title
        set(value) {
            currentCanvasInfo = normalizeCanvasInfo(
                title = value,
                notes = currentCanvasInfo?.notes.orEmpty(),
            )
        }

    var currentCanvasNotes: String
        get() = currentCanvasInfo?.notes.orEmpty()
        set(value) {
            currentCanvasInfo = normalizeCanvasInfo(
                title = currentCanvasInfo?.title,
                notes = value,
            )
        }

    fun cacheCurrentDraft(regionId: String? = loadedCanvasRegionId) {
        if (isCurrentCanvasTransient) return
        regionId ?: return
        wipCanvasesByRegion[regionId] = snapshotCurrentDraft()
    }

    fun snapshotCurrentDraft(
        sourceCanvasId: String? = currentCanvasSourceId,
        cloudOnlyOrigin: CloudOnlyPlanOrigin? = currentCloudOnlyOrigin,
        isCommunityPublished: Boolean = currentCanvasCommunityPublished,
        communityPublishedAuthor: GeoJsonPublishedAuthor? = currentCanvasCommunityPublishedAuthor,
        name: String? = currentCanvasName,
        notes: String = currentCanvasNotes,
        baseline: CanvasDraftBaseline = currentCanvasBaseline,
    ): CanvasDraft = CanvasDraft(
        sourceCanvasId = sourceCanvasId,
        cloudOnlyOrigin = cloudOnlyOrigin,
        isCommunityPublished = isCommunityPublished,
        communityPublishedAuthor = communityPublishedAuthor.takeIf { isCommunityPublished },
        info = normalizeCanvasInfo(
            title = name,
            notes = notes,
        ) ?: CanvasInfo(),
        drawings = canvasState.snapshotDrawings(),
        history = canvasState.snapshotHistory(),
        baseline = baseline,
    )

    fun loadDraftForRegion(regionId: String) {
        val draft = wipCanvasesByRegion[regionId] ?: CanvasDraft()
        canvasState.loadCanvas(
            savedDrawings = draft.drawings,
            historySnapshot = draft.history,
        )
        currentCanvasSourceId = draft.sourceCanvasId
        currentCloudOnlyOrigin = draft.cloudOnlyOrigin
        currentCanvasCommunityPublished = draft.isCommunityPublished
        currentCanvasCommunityPublishedAuthor = draft.communityPublishedAuthor
        currentCanvasInfo = draft.info.takeUnless(CanvasInfo::isEmpty)
        currentCanvasBaseline = draft.baseline
        isCurrentCanvasTransient = false
    }

    fun clearActiveCanvas(resetHistory: Boolean = true) {
        canvasState.clear(resetHistory = resetHistory)
        currentCanvasSourceId = null
        currentCloudOnlyOrigin = null
        currentCanvasCommunityPublished = false
        currentCanvasCommunityPublishedAuthor = null
        currentCanvasInfo = null
        currentCanvasBaseline = CanvasDraftBaseline.Empty
        isCurrentCanvasTransient = false
    }

    fun markCurrentCanvasPersistent() {
        currentCloudOnlyOrigin = null
        currentCanvasCommunityPublished = false
        currentCanvasCommunityPublishedAuthor = null
        isCurrentCanvasTransient = false
    }

    /** Promotes an open cloud-only plan after its remote copy has been restored locally. */
    fun promoteCloudOnlyPlanToSavedCanvas(savedCanvas: SavedCanvas) {
        val canvasId = savedCanvas.id
        val baseline = baselineFromSavedCanvas(savedCanvas)
        if (currentCanvasSourceId == canvasId ||
            currentCloudOnlyOrigin?.documentId == canvasId
        ) {
            currentCanvasSourceId = canvasId
            currentCloudOnlyOrigin = null
            currentCanvasCommunityPublished = false
            currentCanvasCommunityPublishedAuthor = null
            currentCanvasInfo = savedCanvas.info
            currentCanvasBaseline = baseline
            isCurrentCanvasTransient = false
        }
        wipCanvasesByRegion.keys.toList().forEach { regionId ->
            val draft = wipCanvasesByRegion[regionId] ?: return@forEach
            if (draft.sourceCanvasId == canvasId ||
                draft.cloudOnlyOrigin?.documentId == canvasId
            ) {
                wipCanvasesByRegion[regionId] = draft.copy(
                    sourceCanvasId = canvasId,
                    cloudOnlyOrigin = null,
                    isCommunityPublished = false,
                    communityPublishedAuthor = null,
                    info = savedCanvas.info,
                    baseline = baseline,
                )
            }
        }
    }

    fun replaceCanvasSourceId(
        oldCanvasId: String,
        newCanvasId: String,
    ) {
        if (oldCanvasId == newCanvasId) return
        if (currentCanvasSourceId == oldCanvasId) {
            currentCanvasSourceId = newCanvasId
            currentCanvasBaseline = when (val baseline = currentCanvasBaseline) {
                is CanvasDraftBaseline.Saved -> {
                    if (baseline.canvasId == oldCanvasId) {
                        baseline.copy(canvasId = newCanvasId)
                    } else {
                        baseline
                    }
                }

                else -> baseline
            }
        }
        wipCanvasesByRegion.keys.toList().forEach { regionId ->
            val draft = wipCanvasesByRegion[regionId] ?: return@forEach
            if (draft.sourceCanvasId == oldCanvasId) {
                val updatedBaseline = when (val baseline = draft.baseline) {
                    is CanvasDraftBaseline.Saved -> {
                        if (baseline.canvasId == oldCanvasId) {
                            baseline.copy(canvasId = newCanvasId)
                        } else {
                            baseline
                        }
                    }

                    else -> baseline
                }
                wipCanvasesByRegion[regionId] = draft.copy(
                    sourceCanvasId = newCanvasId,
                    baseline = updatedBaseline,
                )
            }
        }
    }

    private fun normalizeCanvasInfo(
        title: String?,
        notes: String,
    ): CanvasInfo? {
        val info = CanvasInfo(
            title = title?.takeUnless(String::isBlank),
            notes = notes,
        )
        return info.takeUnless(CanvasInfo::isEmpty)
    }
}
