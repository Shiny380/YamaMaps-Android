package com.dmcdev.yama.map.screen

import com.dmcdev.yama.draw.CanvasDraft
import com.dmcdev.yama.draw.CanvasDraftBaseline
import com.dmcdev.yama.draw.CanvasInfo
import com.dmcdev.yama.draw.CanvasRepository
import com.dmcdev.yama.draw.DrawingCanvasSessionState
import com.dmcdev.yama.draw.DrawingCanvasState
import com.dmcdev.yama.draw.DrawingExportFormat
import com.dmcdev.yama.draw.DrawingGpxExporter
import com.dmcdev.yama.draw.ExportScope
import com.dmcdev.yama.draw.ExportableCanvasMetadata
import com.dmcdev.yama.draw.MapDrawing
import com.dmcdev.yama.draw.SavedCanvas
import com.dmcdev.yama.draw.buildDrawingExportFileName
import com.dmcdev.yama.draw.canExportCommittedDrawings
import com.dmcdev.yama.draw.cloud.GeoJsonPrivateDocumentListItem
import com.dmcdev.yama.draw.cloud.GEOJSON_DOCUMENT_RESTRICTION_COPY
import com.dmcdev.yama.draw.cloud.GeoJsonPublishedAuthor
import com.dmcdev.yama.draw.cloud.canCopyOrExportCloudDocument
import com.dmcdev.yama.draw.cloud.canEditCloudDocument
import com.dmcdev.yama.draw.cloud.toPrivateDocumentSummary
import com.dmcdev.yama.draw.drawingSessionExportScopes
import com.dmcdev.yama.draw.resolveInitialExportScope
import com.dmcdev.yama.draw.stripDrawingExportFileExtension
import com.dmcdev.yama.map.featureTypel.MapActivityState

internal fun openDraftCanvasInfoEditor(
    drawingCanvasSession: DrawingCanvasSessionState,
    setCanvasInfoEditor: (CanvasInfoEditorSession?) -> Unit,
    setCanvasInfoTitle: (String) -> Unit,
    setCanvasInfoNotes: (String) -> Unit,
    savedCanvas: SavedCanvas? = null,
    isEditable: Boolean = true,
    cloudOnlyPlan: GeoJsonPrivateDocumentListItem? = null,
    isCommunityPublished: Boolean = false,
    communityPublishedAuthor: GeoJsonPublishedAuthor? = null,
) {
    setCanvasInfoEditor(
        CanvasInfoEditorSession(
            target = CanvasInfoEditorTarget.Draft,
            savedCanvas = savedCanvas,
            isEditable = isEditable,
            cloudOnlyPlan = cloudOnlyPlan,
            isCommunityPublished = isCommunityPublished,
            communityPublishedAuthor = communityPublishedAuthor.takeIf { isCommunityPublished },
        )
    )
    setCanvasInfoTitle(drawingCanvasSession.currentCanvasName.orEmpty())
    setCanvasInfoNotes(drawingCanvasSession.currentCanvasNotes)
}

internal fun openCurrentCanvasInfoEditor(
    drawingCanvasSession: DrawingCanvasSessionState,
    savedCanvases: List<SavedCanvas>,
    setCanvasInfoEditor: (CanvasInfoEditorSession?) -> Unit,
    setCanvasInfoTitle: (String) -> Unit,
    setCanvasInfoNotes: (String) -> Unit,
    isDraftEditable: Boolean,
) {
    val savedCanvas = drawingCanvasSession.currentCanvasSourceId?.let { sourceId ->
        savedCanvases.firstOrNull { it.id == sourceId }
    }
    val origin = drawingCanvasSession.currentCloudOnlyOrigin
    val cloudOnlyPlan = origin?.toPrivateDocumentSummary(
        name = drawingCanvasSession.currentCanvasName.orEmpty(),
    )
    val isCommunityPublished = origin == null &&
            drawingCanvasSession.currentCanvasCommunityPublished
    openDraftCanvasInfoEditor(
        drawingCanvasSession = drawingCanvasSession,
        setCanvasInfoEditor = setCanvasInfoEditor,
        setCanvasInfoTitle = setCanvasInfoTitle,
        setCanvasInfoNotes = setCanvasInfoNotes,
        savedCanvas = savedCanvas,
        isEditable = isDraftEditable &&
                (savedCanvas?.canEditCloudDocument()
                    ?: origin?.permission?.canEditDocument
                    ?: true),
        cloudOnlyPlan = cloudOnlyPlan,
        isCommunityPublished = isCommunityPublished,
        communityPublishedAuthor = drawingCanvasSession.currentCanvasCommunityPublishedAuthor,
    )
}

internal fun openSavedCanvasInfoEditor(
    savedCanvas: SavedCanvas,
    setCanvasInfoEditor: (CanvasInfoEditorSession?) -> Unit,
    setCanvasInfoTitle: (String) -> Unit,
    setCanvasInfoNotes: (String) -> Unit,
) {
    setCanvasInfoEditor(
        CanvasInfoEditorSession(
            target = CanvasInfoEditorTarget.SavedCanvas,
            savedCanvas = savedCanvas,
            isEditable = savedCanvas.canEditCloudDocument(),
        )
    )
    setCanvasInfoTitle(savedCanvas.name)
    setCanvasInfoNotes(savedCanvas.notes)
}

internal fun dismissCanvasInfoEditor(
    setCanvasInfoEditor: (CanvasInfoEditorSession?) -> Unit,
    setCanvasInfoTitle: (String) -> Unit,
    setCanvasInfoNotes: (String) -> Unit,
) {
    setCanvasInfoEditor(null)
    setCanvasInfoTitle("")
    setCanvasInfoNotes("")
}

internal fun openSaveCanvasDialog(
    currentCanvasName: String?,
    setSaveCanvasName: (String) -> Unit,
    setShowSaveCanvasDialog: (Boolean) -> Unit,
) {
    setSaveCanvasName(currentCanvasName.orEmpty())
    setShowSaveCanvasDialog(true)
}

internal fun applyDraftCanvasInfoToSession(
    drawingCanvasSession: DrawingCanvasSessionState,
    regionId: String?,
    sourceCanvasId: String?,
    title: String,
    notes: String,
) {
    drawingCanvasSession.currentCanvasSourceId = sourceCanvasId
    drawingCanvasSession.currentCanvasName = title
    drawingCanvasSession.currentCanvasNotes = notes
    regionId ?: return
    drawingCanvasSession.wipCanvasesByRegion[regionId] = drawingCanvasSession.snapshotCurrentDraft(
        sourceCanvasId = sourceCanvasId,
        name = title,
        notes = notes,
    )
}

internal fun cacheCurrentDraft(
    drawingCanvasSession: DrawingCanvasSessionState,
    regionId: String?,
) {
    regionId ?: return
    drawingCanvasSession.cacheCurrentDraft(regionId)
}

internal fun snapshotCurrentDraft(
    drawingCanvasSession: DrawingCanvasSessionState,
    sourceCanvasId: String? = drawingCanvasSession.currentCanvasSourceId,
    name: String? = drawingCanvasSession.currentCanvasName,
): CanvasDraft = drawingCanvasSession.snapshotCurrentDraft(
    sourceCanvasId = sourceCanvasId,
    name = name,
)

internal fun loadDraftForRegion(
    drawingCanvasSession: DrawingCanvasSessionState,
    regionId: String,
    clearTrackedLine: () -> Unit,
) {
    clearTrackedLine()
    drawingCanvasSession.loadDraftForRegion(regionId)
}

internal data class CurrentCanvasPlanningAccess(
    val canEdit: Boolean,
    val canCopyOrExport: Boolean,
)

internal fun resolveCurrentCanvasPlanningAccess(
    drawingCanvasSession: DrawingCanvasSessionState,
    savedCanvases: List<SavedCanvas>,
): CurrentCanvasPlanningAccess {
    val currentSavedCanvas = drawingCanvasSession.currentCanvasSourceId?.let { sourceId ->
        savedCanvases.firstOrNull { it.id == sourceId }
    }
    val cloudOnlyOrigin = drawingCanvasSession.currentCloudOnlyOrigin
    return CurrentCanvasPlanningAccess(
        canEdit = cloudOnlyOrigin?.permission?.canEditDocument
            ?: currentSavedCanvas?.canEditCloudDocument()
            ?: true,
        canCopyOrExport = cloudOnlyOrigin?.let {
            GEOJSON_DOCUMENT_RESTRICTION_COPY !in it.restrictions
        } ?: currentSavedCanvas?.canCopyOrExportCloudDocument()
        ?: true,
    )
}

internal fun enterDrawSession(
    setDrawingCanvasVisible: (Boolean) -> Unit,
    setActivityState: (MapActivityState) -> Unit,
) {
    setDrawingCanvasVisible(true)
    setActivityState(MapActivityState.DRAW)
}

internal fun beginPlanningForActiveRegion(
    drawingCanvasSession: DrawingCanvasSessionState,
    savedCanvases: List<SavedCanvas>,
    activeCanvasRegionId: String?,
    requestCanvasCloseIfDirty: (() -> Unit) -> Unit,
    clearTrackedLine: () -> Unit,
    setDrawingCanvasVisible: (Boolean) -> Unit,
    setActivityState: (MapActivityState) -> Unit,
    onBlankCanvasStarted: () -> Unit = {},
) {
    val access = resolveCurrentCanvasPlanningAccess(
        drawingCanvasSession = drawingCanvasSession,
        savedCanvases = savedCanvases,
    )
    if (shouldStartBlankPlanForPlanning(access.canEdit, access.canCopyOrExport)) {
        requestNewCanvasWithCloseCheck(
            regionId = activeCanvasRegionId,
            requestCanvasCloseIfDirty = requestCanvasCloseIfDirty,
            clearTrackedLine = clearTrackedLine,
            clearActiveCanvas = {
                drawingCanvasSession.clearActiveCanvas(resetHistory = true)
            },
            setRegionDraft = { regionId, draft ->
                drawingCanvasSession.wipCanvasesByRegion[regionId] = draft
            },
            dismissPicker = {},
            enterDrawSession = {
                enterDrawSession(setDrawingCanvasVisible, setActivityState)
                onBlankCanvasStarted()
            },
        )
        return
    }

    beginDrawingForActiveRegion(
        drawingCanvasSession = drawingCanvasSession,
        activeCanvasRegionId = activeCanvasRegionId,
        clearTrackedLine = clearTrackedLine,
        setDrawingCanvasVisible = setDrawingCanvasVisible,
        setActivityState = setActivityState,
    )
}

internal fun beginDrawingForActiveRegion(
    drawingCanvasSession: DrawingCanvasSessionState,
    activeCanvasRegionId: String?,
    clearTrackedLine: () -> Unit,
    setDrawingCanvasVisible: (Boolean) -> Unit,
    setActivityState: (MapActivityState) -> Unit,
) {
    val regionId = activeCanvasRegionId ?: return
    loadDraftForRegion(drawingCanvasSession, regionId, clearTrackedLine)
    enterDrawSession(setDrawingCanvasVisible, setActivityState)
}

internal fun resetDrawingSessionForRegionOpen(
    drawingCanvasSession: DrawingCanvasSessionState,
    drawingCanvasState: DrawingCanvasState,
    clearTrackedLine: () -> Unit,
    discardCurrentDraft: Boolean,
    uiDrawingCanvasVisible: Boolean,
    setActivityState: (MapActivityState) -> Unit,
    setDrawingCanvasVisible: (Boolean) -> Unit,
    setPendingDiscardedCanvasRegionId: (String?) -> Unit,
    setShowCanvasPicker: (Boolean) -> Unit,
    dismissRecordingPicker: () -> Unit,
    setShowSaveCanvasDialog: (Boolean) -> Unit,
    setExportDialogContext: (ExportDialogContext?) -> Unit,
    clearPendingExportRequest: () -> Unit,
    clearPendingRecordingExportRequest: () -> Unit,
    setSkipDraftRestoreForNextRegionLoad: (Boolean) -> Unit,
) {
    val loadedRegionId = drawingCanvasSession.loadedCanvasRegionId
    if (discardCurrentDraft) {
        loadedRegionId?.let {
            drawingCanvasSession.wipCanvasesByRegion.remove(it)
            setPendingDiscardedCanvasRegionId(it)
        }
    } else {
        cacheCurrentDraft(drawingCanvasSession, loadedRegionId)
        setPendingDiscardedCanvasRegionId(null)
    }
    clearTrackedLine()
    drawingCanvasState.cancelActiveStroke()
    drawingCanvasSession.clearActiveCanvas(resetHistory = true)
    drawingCanvasSession.loadedCanvasRegionId = null
    drawingCanvasState.resetToDefaults(resetHistory = true)
    setActivityState(MapActivityState.DEFAULT)
    setDrawingCanvasVisible(uiDrawingCanvasVisible)
    setShowCanvasPicker(false)
    dismissRecordingPicker()
    setShowSaveCanvasDialog(false)
    setExportDialogContext(null)
    clearPendingExportRequest()
    clearPendingRecordingExportRequest()
    setSkipDraftRestoreForNextRegionLoad(true)
}

internal fun openCanvasPicker(
    drawingCanvasSession: DrawingCanvasSessionState,
    activeCanvasRegionId: String?,
    activityState: MapActivityState,
    setShowCanvasPicker: (Boolean) -> Unit,
) {
    val regionId = activeCanvasRegionId ?: return
    if (activityState == MapActivityState.DRAW) {
        cacheCurrentDraft(drawingCanvasSession, regionId)
    } else {
        drawingCanvasSession.wipCanvasesByRegion.putIfAbsent(regionId, CanvasDraft())
    }
    setShowCanvasPicker(true)
}

internal fun openDrawingExportDialog(
    drawings: List<MapDrawing>,
    metadata: ExportableCanvasMetadata,
    setExportDialogContext: (ExportDialogContext?) -> Unit,
    setExportFormat: (DrawingExportFormat) -> Unit,
    setExportScope: (ExportScope) -> Unit,
    setExportFileName: (String) -> Unit,
    selectedDrawingId: String? = null,
    availableScopes: List<ExportScope> = drawingSessionExportScopes(),
    hasSelectedDrawing: Boolean = false,
    hasActiveStroke: Boolean = false,
    initialScope: ExportScope = if (hasSelectedDrawing) {
        ExportScope.SelectedDrawing
    } else {
        ExportScope.EntireCanvas
    },
) {
    if (!canExportCommittedDrawings(drawings.isNotEmpty(), hasActiveStroke)) return
    if (availableScopes.isEmpty()) return

    val resolvedInitialScope = resolveInitialExportScope(
        availableScopes = availableScopes,
        preferredScope = initialScope,
        hasSelectedDrawing = hasSelectedDrawing,
    )
    setExportDialogContext(
        ExportDialogContext(
            drawings = drawings,
            metadata = metadata,
            selectedDrawingId = selectedDrawingId,
            availableScopes = availableScopes,
            hasSelectedDrawing = hasSelectedDrawing,
            selectedDrawingSupportsGpx = DrawingGpxExporter.canExportSelectedDrawingAsGpx(
                drawings = drawings,
                scope = ExportScope.SelectedDrawing,
                selectedDrawingId = selectedDrawingId,
            ),
            hasActiveStroke = hasActiveStroke,
        ),
    )
    val exportFormat = DrawingExportFormat.GeoJson
    setExportFormat(exportFormat)
    setExportScope(resolvedInitialScope)
    setExportFileName(
        stripDrawingExportFileExtension(
            buildDrawingExportFileName(
                regionId = metadata.regionId,
                canvasName = metadata.canvasName,
                selectedDrawingId = selectedDrawingId,
                scope = resolvedInitialScope,
                format = exportFormat,
            ),
        ),
    )
}

internal fun detachDeletedCanvasFromDrafts(
    drawingCanvasSession: DrawingCanvasSessionState,
    activeCanvasRegionId: String?,
    regionId: String,
    deletedCanvasId: String,
) {
    val existingDraft = drawingCanvasSession.wipCanvasesByRegion[regionId]
    if (existingDraft?.sourceCanvasId == deletedCanvasId) {
        drawingCanvasSession.wipCanvasesByRegion[regionId] =
            existingDraft.copy(
                sourceCanvasId = null,
                baseline = CanvasDraftBaseline.Empty,
            )
    }

    if (activeCanvasRegionId == regionId &&
        drawingCanvasSession.currentCanvasSourceId == deletedCanvasId
    ) {
        drawingCanvasSession.currentCanvasSourceId = null
        drawingCanvasSession.currentCanvasBaseline = CanvasDraftBaseline.Empty
        val activeDraft = drawingCanvasSession.wipCanvasesByRegion[regionId]
        drawingCanvasSession.currentCanvasInfo =
            activeDraft?.info?.takeUnless(CanvasInfo::isEmpty)
                ?: drawingCanvasSession.currentCanvasInfo
    }
}

internal fun syncSavedCanvasToDrafts(
    drawingCanvasSession: DrawingCanvasSessionState,
    activeCanvasRegionId: String?,
    regionId: String,
    savedCanvas: SavedCanvas,
) {
    val existingDraft = drawingCanvasSession.wipCanvasesByRegion[regionId]
    if (existingDraft?.sourceCanvasId == savedCanvas.id) {
        val updatedBaseline = when (val baseline = existingDraft.baseline) {
            is CanvasDraftBaseline.Saved -> {
                if (baseline.canvasId == savedCanvas.id) {
                    baseline.copy(
                        info = savedCanvas.info,
                        drawings = savedCanvas.drawings,
                    )
                } else {
                    baseline
                }
            }

            else -> baseline
        }
        drawingCanvasSession.wipCanvasesByRegion[regionId] =
            existingDraft.copy(
                info = savedCanvas.info,
                baseline = updatedBaseline,
            )
    }

    if (activeCanvasRegionId == regionId &&
        drawingCanvasSession.currentCanvasSourceId == savedCanvas.id
    ) {
        drawingCanvasSession.currentCanvasInfo = savedCanvas.info
        drawingCanvasSession.currentCanvasBaseline =
            when (val baseline = drawingCanvasSession.currentCanvasBaseline) {
                is CanvasDraftBaseline.Saved -> {
                    if (baseline.canvasId == savedCanvas.id) {
                        baseline.copy(
                            info = savedCanvas.info,
                            drawings = savedCanvas.drawings,
                        )
                    } else {
                        baseline
                    }
                }

                else -> baseline
            }
    }
}

internal suspend fun refreshSavedCanvases(
    canvasRepository: CanvasRepository,
    currentUserId: String?,
    regionId: String?,
    setSavedCanvases: (List<SavedCanvas>) -> Unit,
) {
    if (regionId == null || currentUserId == null) {
        setSavedCanvases(emptyList())
        return
    }
    setSavedCanvases(canvasRepository.loadCanvases(currentUserId, regionId))
}
