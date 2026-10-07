package com.dmcdev.yama.library

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.dmcdev.yama.MAP_SCREEN_TAG
import com.dmcdev.yama.cloud.PendingTransientMapOpenRequest
import com.dmcdev.yama.cloud.TransientMapOpenTarget
import com.dmcdev.yama.draw.CanvasRepository
import com.dmcdev.yama.draw.SavedCanvas
import com.dmcdev.yama.draw.SavedCanvasCloudSyncStatus
import com.dmcdev.yama.draw.buildSavedCanvasConflictResolutionSuccessMessage
import com.dmcdev.yama.draw.buildSavedCanvasDeleteSuccessMessage
import com.dmcdev.yama.draw.buildSavedCanvasDisableSyncSuccessMessage
import com.dmcdev.yama.draw.buildSavedCanvasEnableSyncSuccessMessage
import com.dmcdev.yama.draw.buildSavedCanvasRetrySyncSuccessMessage
import com.dmcdev.yama.draw.cloud.GeoJsonPrivateDocumentListItem
import com.dmcdev.yama.draw.cloud.GeoJsonSyncConflictAction
import com.dmcdev.yama.draw.cloud.GeoJsonSyncCoordinator
import com.dmcdev.yama.draw.cloud.GeoJsonSyncReconcileResult
import com.dmcdev.yama.draw.requireManagedSavedCanvas
import com.dmcdev.yama.offline.NavRegion
import com.dmcdev.yama.offline.OfflineRegionItem
import com.dmcdev.yama.record.RouteGpxRepository
import com.dmcdev.yama.record.SavedRouteRecording
import com.dmcdev.yama.record.buildActivityCloudSyncUiState
import com.dmcdev.yama.record.cloud.ActivityCloudState
import com.dmcdev.yama.record.cloud.ActivityCloudSummary
import com.dmcdev.yama.record.cloud.ActivityCloudSyncCoordinator
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal data class LibraryContent(
    val canvasGroups: List<LibraryRegionGroup<LibraryCanvasRow>> = emptyList(),
    val recordingGroups: List<LibraryRegionGroup<LibraryRecordingRow>> = emptyList(),
    val cloudOnlyActivities: List<ActivityCloudSummary> = emptyList(),
    val cloudOnlyPlans: List<GeoJsonPrivateDocumentListItem> = emptyList(),
)

internal data class LibraryUiState(
    val content: LibraryContent = LibraryContent(),
    val hasLoadedContent: Boolean = false,
    val isInitialLoadRunning: Boolean = false,
    val isRemoteRefreshRunning: Boolean = false,
    val restoringPlanIds: Set<String> = emptySet(),
    val openingPlanIds: Set<String> = emptySet(),
    val restoringActivityIds: Set<String> = emptySet(),
    val openingActivityIds: Set<String> = emptySet(),
    val syncingRecordingIds: Set<String> = emptySet(),
    val syncingCanvasIds: Set<String> = emptySet(),
    val localLoadErrorMessage: String? = null,
)

internal enum class LibraryToastFeedback {
    SyncSuccess,
    SyncError,
}

internal sealed interface LibraryUiEvent {
    data class ShowToast(
        val message: String,
        val feedback: LibraryToastFeedback? = null,
    ) : LibraryUiEvent

    data class CanvasManaged(
        val previousCanvas: SavedCanvas,
        val updatedCanvas: SavedCanvas,
    ) : LibraryUiEvent

    data object DismissCanvasInfoEditor : LibraryUiEvent
    data object DismissRecordingInfoEditor : LibraryUiEvent

    data class OpenTransientMapContent(
        val request: PendingTransientMapOpenRequest,
    ) : LibraryUiEvent
}

private data class LibraryLoadArgs(
    val userId: String?,
    val availableRegionsRoot: NavRegion?,
    val offlineRegions: List<OfflineRegionItem>,
)

private data class LibraryLocalLoadResult(
    val content: LibraryContent,
    val regionLabelsById: Map<String, String>,
    val canonicalRegionIds: Map<String, String>,
)

private data class LibraryReconcileUpdate(
    val canvasGroups: List<LibraryRegionGroup<LibraryCanvasRow>>,
    val cloudOnlyPlans: List<GeoJsonPrivateDocumentListItem>,
    val reconcileResult: GeoJsonSyncReconcileResult,
)

internal fun shouldBootstrapLibraryFromRemote(
    userId: String?,
    attemptedUserIds: Set<String>,
): Boolean = !userId.isNullOrBlank() && userId !in attemptedUserIds

internal fun didLibraryContentChangeDuringLoad(
    canvasTokenBeforeLoad: Long,
    canvasTokenAfterLoad: Long,
    routeTokenBeforeLoad: Long,
    routeTokenAfterLoad: Long,
): Boolean =
    canvasTokenBeforeLoad != canvasTokenAfterLoad || routeTokenBeforeLoad != routeTokenAfterLoad

internal class LibraryViewModel(
    private val canvasRepository: CanvasRepository,
    private val routeGpxRepository: RouteGpxRepository,
    private val geoJsonSyncCoordinator: GeoJsonSyncCoordinator,
    private val activityCloudSyncCoordinator: ActivityCloudSyncCoordinator,
) : ViewModel() {
    private val _uiState = MutableStateFlow(LibraryUiState())
    val uiState: StateFlow<LibraryUiState> = _uiState.asStateFlow()

    private val _events = MutableSharedFlow<LibraryUiEvent>()
    val events: SharedFlow<LibraryUiEvent> = _events.asSharedFlow()

    private var latestArgs: LibraryLoadArgs? = null
    private var nextTransientOpenRequestToken = 1
    private var loadJob: Job? = null
    private var localChangeRefreshJob: Job? = null
    private var isLocalContentStale = false
    private val remoteBootstrapAttemptedUserIds = mutableSetOf<String>()

    init {
        viewModelScope.launch {
            canvasRepository.changeToken.drop(1).collect {
                onLocalContentChanged()
            }
        }
        viewModelScope.launch {
            routeGpxRepository.changeToken.drop(1).collect {
                onLocalContentChanged()
            }
        }
    }

    private fun onLocalContentChanged() {
        isLocalContentStale = true
        if (!_uiState.value.hasLoadedContent || latestArgs?.userId.isNullOrBlank()) return
        if (localChangeRefreshJob?.isActive == true) return

        localChangeRefreshJob = viewModelScope.launch {
            while (isLocalContentStale) {
                loadJob?.takeIf(Job::isActive)?.join()

                val args = latestArgs ?: return@launch
                if (args.userId.isNullOrBlank() || !_uiState.value.hasLoadedContent) {
                    return@launch
                }
                if (!isLocalContentStale) {
                    return@launch
                }

                startLoad(args, reconcileRemote = false).join()
            }
        }
    }

    fun loadLibrary(
        userId: String?,
        availableRegionsRoot: NavRegion?,
        offlineRegions: List<OfflineRegionItem>,
    ) {
        val args = LibraryLoadArgs(
            userId = userId,
            availableRegionsRoot = availableRegionsRoot,
            offlineRegions = offlineRegions,
        )
        val reconcileRemote = shouldBootstrapLibraryFromRemote(
            userId = args.userId,
            attemptedUserIds = remoteBootstrapAttemptedUserIds,
        )
        if (args == latestArgs && !isLocalContentStale && !reconcileRemote) return
        latestArgs = args
        startLoad(args, reconcileRemote = reconcileRemote)
    }

    fun refreshLibrary() {
        latestArgs?.let { args -> startLoad(args, reconcileRemote = false) }
    }

    private suspend fun refreshLibraryAndAwait() {
        latestArgs?.let { args -> startLoad(args, reconcileRemote = false).join() }
    }

    fun refreshLibraryFromRemote() {
        latestArgs?.let { args -> startLoad(args, reconcileRemote = true) }
    }

    fun createCanvasCopy(
        savedCanvas: SavedCanvas,
        name: String,
        enableSync: Boolean,
    ) {
        val resolvedUserId = latestArgs?.userId
        if (resolvedUserId.isNullOrBlank()) {
            viewModelScope.launch {
                _events.emit(LibraryUiEvent.ShowToast("Sign in to create a plan copy."))
            }
            return
        }
        viewModelScope.launch {
            runCatching {
                geoJsonSyncCoordinator.createCanvasCopyAndScheduleSync(
                    userId = resolvedUserId,
                    source = savedCanvas,
                    name = name,
                    enableSync = enableSync,
                )
            }.onSuccess {
                refreshLibraryAndAwait()
                _events.emit(LibraryUiEvent.ShowToast("Plan copy created."))
            }.onFailure { error ->
                Log.e(MAP_SCREEN_TAG, "Failed to create library canvas copy.", error)
                _events.emit(
                    LibraryUiEvent.ShowToast(
                        error.message ?: "Couldn't create a copy.",
                    ),
                )
            }
        }
    }

    fun saveCanvasInfo(
        savedCanvas: SavedCanvas,
        requestedTitle: String,
        requestedNotes: String,
    ) {
        val resolvedUserId = latestArgs?.userId ?: return
        viewModelScope.launch {
            runCatching {
                geoJsonSyncCoordinator.saveCanvasAndScheduleSync(
                    userId = resolvedUserId,
                    regionId = savedCanvas.regionId,
                    canvasId = savedCanvas.id,
                    name = requestedTitle,
                    notes = requestedNotes,
                    drawings = savedCanvas.drawings,
                )
            }.onSuccess { updatedCanvas ->
                _events.emit(
                    LibraryUiEvent.CanvasManaged(
                        previousCanvas = savedCanvas,
                        updatedCanvas = updatedCanvas,
                    ),
                )
                refreshLibrary()
            }.onFailure { error ->
                Log.e(MAP_SCREEN_TAG, "Failed to update library canvas info.", error)
                _events.emit(
                    LibraryUiEvent.ShowToast(
                        error.message ?: "Couldn't update this plan right now.",
                    ),
                )
            }
        }
    }

    fun onRecordingImported(recording: SavedRouteRecording) {
        val userId = latestArgs?.userId ?: return
        viewModelScope.launch {
            activityCloudSyncCoordinator.onLocalRecordingSaved(userId, recording)
            refreshLibrary()
        }
    }

    fun restoreCloudPlan(summary: GeoJsonPrivateDocumentListItem) {
        val userId = latestArgs?.userId ?: return
        if (summary.documentId in _uiState.value.restoringPlanIds) return
        _uiState.value = _uiState.value.copy(
            restoringPlanIds = _uiState.value.restoringPlanIds + summary.documentId,
        )
        viewModelScope.launch {
            try {
                runCatching { geoJsonSyncCoordinator.restoreCloudOnlyPlan(userId, summary) }
                    .onSuccess {
                        refreshLibraryAndAwait()
                        _events.emit(LibraryUiEvent.ShowToast("Plan restored."))
                    }
                    .onFailure { error ->
                        _events.emit(
                            LibraryUiEvent.ShowToast(
                                error.message ?: "Couldn't restore this plan."
                            )
                        )
                    }
            } finally {
                _uiState.value = _uiState.value.copy(
                    restoringPlanIds = _uiState.value.restoringPlanIds - summary.documentId,
                )
            }
        }
    }

    fun openCloudPlan(summary: GeoJsonPrivateDocumentListItem) {
        if (summary.documentId in _uiState.value.openingPlanIds) return
        _uiState.value = _uiState.value.copy(
            openingPlanIds = _uiState.value.openingPlanIds + summary.documentId,
        )
        viewModelScope.launch {
            try {
                runCatching { geoJsonSyncCoordinator.loadCloudOnlyPlan(summary) }
                    .onSuccess { plan ->
                        _events.emit(
                            LibraryUiEvent.OpenTransientMapContent(
                                PendingTransientMapOpenRequest(
                                    requestToken = nextTransientOpenRequestToken++,
                                    target = TransientMapOpenTarget.Plan(plan),
                                ),
                            ),
                        )
                    }
                    .onFailure { error ->
                        _events.emit(
                            LibraryUiEvent.ShowToast(error.message ?: "Couldn't open this plan."),
                        )
                    }
            } finally {
                _uiState.value = _uiState.value.copy(
                    openingPlanIds = _uiState.value.openingPlanIds - summary.documentId,
                )
            }
        }
    }

    fun restoreCloudActivity(summary: ActivityCloudSummary) {
        val args = latestArgs ?: return
        val userId = args.userId ?: return
        if (summary.activityId in _uiState.value.restoringActivityIds) return
        _uiState.value = _uiState.value.copy(
            restoringActivityIds = _uiState.value.restoringActivityIds + summary.activityId,
        )
        viewModelScope.launch {
            try {
                runCatching {
                    activityCloudSyncCoordinator.restoreCloudActivity(
                        userId = userId,
                        summary = summary,
                        availableRegionsRoot = args.availableRegionsRoot,
                    )
                }.onSuccess {
                    refreshLibraryAndAwait()
                    _events.emit(LibraryUiEvent.ShowToast("Activity restored."))
                }.onFailure { error ->
                    _events.emit(
                        LibraryUiEvent.ShowToast(
                            error.message ?: "Couldn't restore this activity."
                        ),
                    )
                }
            } finally {
                _uiState.value = _uiState.value.copy(
                    restoringActivityIds = _uiState.value.restoringActivityIds - summary.activityId,
                )
            }
        }
    }

    fun openCloudActivity(summary: ActivityCloudSummary) {
        val args = latestArgs ?: return
        if (summary.activityId in _uiState.value.openingActivityIds) return
        _uiState.value = _uiState.value.copy(
            openingActivityIds = _uiState.value.openingActivityIds + summary.activityId,
        )
        viewModelScope.launch {
            try {
                runCatching {
                    activityCloudSyncCoordinator.loadCloudOnlyActivity(
                        summary = summary,
                        availableRegionsRoot = args.availableRegionsRoot,
                    )
                }.onSuccess { activity ->
                    if (activity.route.regionMetadata?.regionId.isNullOrBlank()) {
                        _events.emit(LibraryUiEvent.ShowToast("Region for library item not available in app."))
                    } else {
                        _events.emit(
                            LibraryUiEvent.OpenTransientMapContent(
                                PendingTransientMapOpenRequest(
                                    requestToken = nextTransientOpenRequestToken++,
                                    target = TransientMapOpenTarget.Activity(activity),
                                ),
                            ),
                        )
                    }
                }.onFailure { error ->
                    _events.emit(
                        LibraryUiEvent.ShowToast(error.message ?: "Couldn't open this activity."),
                    )
                }
            } finally {
                _uiState.value = _uiState.value.copy(
                    openingActivityIds = _uiState.value.openingActivityIds - summary.activityId,
                )
            }
        }
    }

    fun disableRecordingSync(recording: SavedRouteRecording) {
        val userId = latestArgs?.userId ?: return
        if (!startRecordingSyncOperation(recording.id)) return
        viewModelScope.launch {
            try {
                runCatching {
                    activityCloudSyncCoordinator.disableSync(userId, recording)
                }.onSuccess {
                    refreshLibraryAndAwait()
                    _events.emit(
                        LibraryUiEvent.ShowToast(
                            "Sync disabled. Cloud copy deleted.",
                            LibraryToastFeedback.SyncSuccess,
                        ),
                    )
                }.onFailure { error ->
                    Log.e(MAP_SCREEN_TAG, "Failed to disable activity sync.", error)
                    _events.emit(
                        LibraryUiEvent.ShowToast(
                            error.message ?: "Couldn't disable sync right now.",
                            LibraryToastFeedback.SyncError,
                        ),
                    )
                }
            } finally {
                finishRecordingSyncOperation(recording.id)
            }
        }
    }

    fun enableRecordingSync(recording: SavedRouteRecording) =
        performRecordingSync(recording) { userId ->
            activityCloudSyncCoordinator.enableSync(userId, recording)
        }

    fun retryRecordingSync(recording: SavedRouteRecording) =
        performRecordingSync(recording) { userId ->
            activityCloudSyncCoordinator.retrySync(userId, recording)
        }

    private fun performRecordingSync(
        recording: SavedRouteRecording,
        request: suspend (String) -> ActivityCloudState,
    ) {
        val userId = latestArgs?.userId ?: return
        if (!startRecordingSyncOperation(recording.id)) return
        viewModelScope.launch {
            try {
                val state = request(userId)
                refreshLibraryAndAwait()
                finishRecordingSyncOperation(recording.id)
                _events.emit(
                    LibraryUiEvent.ShowToast(
                        state.lastError ?: "Activity sync ${
                            state.status.name.lowercase().replace('_', ' ')
                        }.",
                        if (state.status.name == "SYNCED") {
                            LibraryToastFeedback.SyncSuccess
                        } else {
                            LibraryToastFeedback.SyncError
                        },
                    ),
                )
            } finally {
                finishRecordingSyncOperation(recording.id)
            }
        }
    }

    private fun startRecordingSyncOperation(recordingId: String): Boolean {
        if (recordingId in _uiState.value.syncingRecordingIds) return false
        _uiState.value = _uiState.value.copy(
            syncingRecordingIds = _uiState.value.syncingRecordingIds + recordingId,
        )
        return true
    }

    private fun finishRecordingSyncOperation(recordingId: String) {
        _uiState.value = _uiState.value.copy(
            syncingRecordingIds = _uiState.value.syncingRecordingIds - recordingId,
        )
    }

    private fun startCanvasSyncOperation(canvasId: String): Boolean {
        if (canvasId in _uiState.value.syncingCanvasIds) return false
        _uiState.value = _uiState.value.copy(
            syncingCanvasIds = _uiState.value.syncingCanvasIds + canvasId,
        )
        return true
    }

    private fun finishCanvasSyncOperation(canvasId: String) {
        _uiState.value = _uiState.value.copy(
            syncingCanvasIds = _uiState.value.syncingCanvasIds - canvasId,
        )
    }

    fun updateRecordingInfo(
        recording: SavedRouteRecording,
        requestedTitle: String,
        requestedNotes: String,
    ) {
        val resolvedUserId = latestArgs?.userId ?: return
        viewModelScope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    val updatedRecording = routeGpxRepository.updateSavedRecordingInfo(
                        userId = resolvedUserId,
                        recording = recording,
                        requestedName = requestedTitle,
                        requestedNotes = requestedNotes,
                    )
                    activityCloudSyncCoordinator.updateAfterLocalEdit(
                        userId = resolvedUserId,
                        previousRecording = recording,
                        updatedRecording = updatedRecording,
                    )
                    updatedRecording
                }
            }.onSuccess {
                _events.emit(LibraryUiEvent.DismissRecordingInfoEditor)
                refreshLibrary()
            }.onFailure { error ->
                Log.e(MAP_SCREEN_TAG, "Failed to update library recording info.", error)
                _events.emit(
                    LibraryUiEvent.ShowToast(
                        error.message ?: "Couldn't update this activity right now.",
                    ),
                )
            }
        }
    }

    fun enableCanvasSync(savedCanvas: SavedCanvas) = performCanvasSync(
        savedCanvas = savedCanvas,
        successMessage = buildSavedCanvasEnableSyncSuccessMessage(),
        failureMessage = "Couldn't enable sync right now.",
    ) { userId ->
        geoJsonSyncCoordinator.enableSync(userId, savedCanvas.regionId, savedCanvas.id)
    }

    fun disableCanvasSync(savedCanvas: SavedCanvas) = performCanvasSync(
        savedCanvas = savedCanvas,
        successMessage = buildSavedCanvasDisableSyncSuccessMessage(savedCanvas),
        failureMessage = "Couldn't disable sync right now.",
    ) { userId ->
        geoJsonSyncCoordinator.disableSync(userId, savedCanvas.regionId, savedCanvas.id)
    }

    fun retryCanvasSync(savedCanvas: SavedCanvas) = performCanvasSync(
        savedCanvas = savedCanvas,
        successMessage = buildSavedCanvasRetrySyncSuccessMessage(),
        failureMessage = "Couldn't sync this plan right now.",
    ) { userId ->
        geoJsonSyncCoordinator.retrySync(userId, savedCanvas.regionId, savedCanvas.id)
    }

    private fun performCanvasSync(
        savedCanvas: SavedCanvas,
        successMessage: String,
        failureMessage: String,
        request: suspend (String) -> SavedCanvas?,
    ) {
        val userId = latestArgs?.userId ?: return
        if (!startCanvasSyncOperation(savedCanvas.id)) return
        viewModelScope.launch {
            try {
                runCatching { requireManagedSavedCanvas(request(userId)) }
                    .onSuccess { updatedCanvas ->
                        _events.emit(
                            LibraryUiEvent.CanvasManaged(
                                previousCanvas = savedCanvas,
                                updatedCanvas = updatedCanvas,
                            ),
                        )
                        refreshLibraryAndAwait()
                        finishCanvasSyncOperation(savedCanvas.id)
                        _events.emit(
                            LibraryUiEvent.ShowToast(
                                successMessage,
                                LibraryToastFeedback.SyncSuccess
                            ),
                        )
                    }
                    .onFailure { error ->
                        Log.e(MAP_SCREEN_TAG, "Failed to sync library canvas.", error)
                        _events.emit(
                            LibraryUiEvent.ShowToast(
                                failureMessage,
                                LibraryToastFeedback.SyncError
                            ),
                        )
                    }
            } finally {
                finishCanvasSyncOperation(savedCanvas.id)
            }
        }
    }

    fun resolveCanvasConflict(
        savedCanvas: SavedCanvas,
        action: GeoJsonSyncConflictAction,
    ) {
        val resolvedUserId = latestArgs?.userId ?: return
        if (!startCanvasSyncOperation(savedCanvas.id)) return
        viewModelScope.launch {
            try {
                runCatching {
                    requireManagedSavedCanvas(
                        geoJsonSyncCoordinator.resolveConflict(
                            userId = resolvedUserId,
                            regionId = savedCanvas.regionId,
                            canvasId = savedCanvas.id,
                            action = action,
                        ),
                    )
                }.onSuccess { updatedCanvas ->
                    _events.emit(
                        LibraryUiEvent.CanvasManaged(
                            previousCanvas = savedCanvas,
                            updatedCanvas = updatedCanvas,
                        ),
                    )
                    refreshLibrary()
                    val updateBecameConflict =
                        action == GeoJsonSyncConflictAction.SYNC_LOCAL &&
                                updatedCanvas.cloud.syncStatus == SavedCanvasCloudSyncStatus.CONFLICT
                    _events.emit(
                        LibraryUiEvent.ShowToast(
                            message = if (updateBecameConflict) {
                                "This plan changed locally and in the cloud. Review the conflict before syncing."
                            } else {
                                buildSavedCanvasConflictResolutionSuccessMessage(action)
                            },
                            feedback = if (updateBecameConflict) {
                                LibraryToastFeedback.SyncError
                            } else {
                                LibraryToastFeedback.SyncSuccess
                            },
                        ),
                    )
                }.onFailure { error ->
                    Log.e(MAP_SCREEN_TAG, "Failed to resolve library canvas sync conflict.", error)
                    _events.emit(
                        LibraryUiEvent.ShowToast(
                            message = error.message ?: "Couldn't resolve sync right now.",
                            feedback = LibraryToastFeedback.SyncError,
                        ),
                    )
                }
            } finally {
                finishCanvasSyncOperation(savedCanvas.id)
            }
        }
    }

    fun deleteCanvas(
        savedCanvas: SavedCanvas,
        deleteCloudCopy: Boolean,
    ) {
        val resolvedUserId = latestArgs?.userId ?: return
        viewModelScope.launch {
            runCatching {
                if (deleteCloudCopy && savedCanvas.syncEnabled) {
                    geoJsonSyncCoordinator.disableSync(
                        userId = resolvedUserId,
                        regionId = savedCanvas.regionId,
                        canvasId = savedCanvas.id,
                    )
                }
                canvasRepository.deleteCanvas(
                    userId = resolvedUserId,
                    regionId = savedCanvas.regionId,
                    canvasId = savedCanvas.id,
                )
            }.onSuccess {
                _events.emit(LibraryUiEvent.DismissCanvasInfoEditor)
                refreshLibrary()
                _events.emit(
                    LibraryUiEvent.ShowToast(
                        buildSavedCanvasDeleteSuccessMessage(savedCanvas, deleteCloudCopy),
                    ),
                )
            }.onFailure { error ->
                Log.e(MAP_SCREEN_TAG, "Failed to delete library canvas.", error)
                _events.emit(
                    LibraryUiEvent.ShowToast(
                        error.message ?: "Couldn't delete this plan right now.",
                    ),
                )
            }
        }
    }

    fun deleteRecording(
        recording: SavedRouteRecording,
        deleteCloudCopy: Boolean,
    ) {
        val resolvedUserId = latestArgs?.userId ?: return
        viewModelScope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    activityCloudSyncCoordinator.deleteActivity(
                        userId = resolvedUserId,
                        recording = recording,
                        deleteCloudCopy = deleteCloudCopy,
                    )
                }
            }.onSuccess {
                _events.emit(LibraryUiEvent.DismissRecordingInfoEditor)
                refreshLibrary()
            }.onFailure { error ->
                Log.e(MAP_SCREEN_TAG, "Failed to delete library recording.", error)
                _events.emit(
                    LibraryUiEvent.ShowToast(
                        error.message ?: "Couldn't delete this activity right now.",
                    ),
                )
            }
        }
    }

    private fun startLoad(
        args: LibraryLoadArgs,
        reconcileRemote: Boolean,
    ): Job {
        if (loadJob?.isActive == true) {
            Log.d(MAP_SCREEN_TAG, "Library load superseded; remote=$reconcileRemote")
        }
        loadJob?.cancel()
        return viewModelScope.launch {
            if (args.userId.isNullOrBlank()) {
                isLocalContentStale = false
                _uiState.value = LibraryUiState()
                return@launch
            }

            val isInitialLoad = !_uiState.value.hasLoadedContent
            _uiState.value = _uiState.value.copy(
                isInitialLoadRunning = isInitialLoad,
                isRemoteRefreshRunning = reconcileRemote,
                localLoadErrorMessage = null,
            )

            val canvasTokenBeforeLoad = canvasRepository.changeToken.value
            val routeTokenBeforeLoad = routeGpxRepository.changeToken.value
            val localLoad = runCatching {
                withContext(Dispatchers.IO) {
                    loadLocalLibraryContent(
                        userId = args.userId,
                        availableRegionsRoot = args.availableRegionsRoot,
                        offlineRegions = args.offlineRegions,
                        canvasRepository = canvasRepository,
                        routeGpxRepository = routeGpxRepository,
                        activityCloudSyncCoordinator = activityCloudSyncCoordinator,
                        geoJsonSyncCoordinator = geoJsonSyncCoordinator,
                    )
                }
            }.onFailure { error ->
                if (error is CancellationException) throw error
            }.getOrElse { error ->
                Log.e(MAP_SCREEN_TAG, "Failed to load local library content.", error)
                _uiState.value = _uiState.value.copy(
                    isInitialLoadRunning = false,
                    isRemoteRefreshRunning = false,
                    localLoadErrorMessage = "Couldn't load library right now.",
                )
                return@launch
            }

            _uiState.value = LibraryUiState(
                content = localLoad.content,
                hasLoadedContent = true,
                isInitialLoadRunning = false,
                isRemoteRefreshRunning = reconcileRemote,
                localLoadErrorMessage = null,
            )
            isLocalContentStale = didLibraryContentChangeDuringLoad(
                canvasTokenBeforeLoad = canvasTokenBeforeLoad,
                canvasTokenAfterLoad = canvasRepository.changeToken.value,
                routeTokenBeforeLoad = routeTokenBeforeLoad,
                routeTokenAfterLoad = routeGpxRepository.changeToken.value,
            )
            if (!reconcileRemote) return@launch
            remoteBootstrapAttemptedUserIds += args.userId
            Log.d(MAP_SCREEN_TAG, "Library remote refresh started.")

            runCatching {
                withContext(Dispatchers.IO) {
                    activityCloudSyncCoordinator.reconcileRemoteSummaries(
                        userId = args.userId,
                        regionRoot = args.availableRegionsRoot,
                    )
                    reconcileLibraryContent(
                        userId = args.userId,
                        regionLabelsById = localLoad.regionLabelsById,
                        canonicalRegionIds = localLoad.canonicalRegionIds,
                        geoJsonSyncCoordinator = geoJsonSyncCoordinator,
                        availableRegionsRoot = args.availableRegionsRoot,
                    )
                }
            }.onFailure { error ->
                if (error is CancellationException) throw error
            }.onSuccess { reconcileUpdate ->
                Log.d(
                    MAP_SCREEN_TAG,
                    "Library remote refresh applied cloudOnlyPlans=${
                        reconcileUpdate.cloudOnlyPlans.map(GeoJsonPrivateDocumentListItem::documentId)
                    }",
                )
                val cloudOnlyActivities =
                    activityCloudSyncCoordinator.cloudOnlySummaries(args.userId)
                _uiState.value = _uiState.value.copy(
                    content = _uiState.value.content.copy(
                        canvasGroups = reconcileUpdate.canvasGroups,
                        cloudOnlyPlans = reconcileUpdate.cloudOnlyPlans,
                        recordingGroups = _uiState.value.content.recordingGroups.withActivitySyncStates(
                            userId = args.userId,
                            activityCloudSyncCoordinator = activityCloudSyncCoordinator,
                        ),
                        cloudOnlyActivities = cloudOnlyActivities,
                    ),
                    isRemoteRefreshRunning = false,
                )
                reconcileUpdate.reconcileResult.userMessage?.let { message ->
                    _events.emit(LibraryUiEvent.ShowToast(message))
                }
            }.onFailure { error ->
                Log.e(MAP_SCREEN_TAG, "Failed to reconcile library canvases.", error)
                _uiState.value = _uiState.value.copy(isRemoteRefreshRunning = false)
            }
        }.also { loadJob = it }
    }

    companion object {
        fun factory(
            canvasRepository: CanvasRepository,
            routeGpxRepository: RouteGpxRepository,
            geoJsonSyncCoordinator: GeoJsonSyncCoordinator,
            activityCloudSyncCoordinator: ActivityCloudSyncCoordinator,
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                LibraryViewModel(
                    canvasRepository = canvasRepository,
                    routeGpxRepository = routeGpxRepository,
                    geoJsonSyncCoordinator = geoJsonSyncCoordinator,
                    activityCloudSyncCoordinator = activityCloudSyncCoordinator,
                )
            }
        }
    }
}

private suspend fun loadLocalLibraryContent(
    userId: String,
    availableRegionsRoot: NavRegion?,
    offlineRegions: List<OfflineRegionItem>,
    canvasRepository: CanvasRepository,
    routeGpxRepository: RouteGpxRepository,
    activityCloudSyncCoordinator: ActivityCloudSyncCoordinator,
    geoJsonSyncCoordinator: GeoJsonSyncCoordinator,
): LibraryLocalLoadResult {
    val offlineSources = buildLibraryOfflineRegionSources(offlineRegions)
    val regionLabelsById = buildLibraryRegionLabels(
        availableRegionsRoot = availableRegionsRoot,
        offlineSources = offlineSources,
    )
    val canonicalRegionIds = buildLibraryCanonicalRegionIds(offlineSources)
    val canvases = canvasRepository.loadAllCanvases(userId)
    val recordings = routeGpxRepository.listAllSavedRecordingsForUser(userId)
    val cloudOnlyActivities = activityCloudSyncCoordinator.cloudOnlySummaries(userId)
    val cloudOnlyPlans = geoJsonSyncCoordinator.cloudOnlySummaries(userId, availableRegionsRoot)
    return LibraryLocalLoadResult(
        content = LibraryContent(
            canvasGroups = buildCanvasLibraryGroups(canvases, regionLabelsById, canonicalRegionIds),
            cloudOnlyPlans = cloudOnlyPlans,
            cloudOnlyActivities = cloudOnlyActivities,
            recordingGroups = buildRecordingLibraryGroups(
                recordings = recordings,
                regionLabelsById = regionLabelsById,
                syncByRecordingId = recordings.associate { recording ->
                    recording.id to buildActivityCloudSyncUiState(
                        activityCloudSyncCoordinator.stateFor(userId, recording),
                    )
                },
            ),
        ),
        regionLabelsById = regionLabelsById,
        canonicalRegionIds = canonicalRegionIds,
    )
}

private fun List<LibraryRegionGroup<LibraryRecordingRow>>.withActivitySyncStates(
    userId: String,
    activityCloudSyncCoordinator: ActivityCloudSyncCoordinator,
): List<LibraryRegionGroup<LibraryRecordingRow>> = map { group ->
    group.copy(
        items = group.items.map { row ->
            row.copy(
                sync = buildActivityCloudSyncUiState(
                    activityCloudSyncCoordinator.stateFor(userId, row.recording),
                ),
            )
        },
    )
}

private suspend fun reconcileLibraryContent(
    userId: String,
    regionLabelsById: Map<String, String>,
    canonicalRegionIds: Map<String, String>,
    geoJsonSyncCoordinator: GeoJsonSyncCoordinator,
    availableRegionsRoot: NavRegion?,
): LibraryReconcileUpdate {
    val reconcileResult =
        geoJsonSyncCoordinator.reconcileLibraryCanvases(userId, availableRegionsRoot)
    val cloudOnlyPlans = geoJsonSyncCoordinator.cloudOnlySummaries(userId)
    return LibraryReconcileUpdate(
        canvasGroups = buildCanvasLibraryGroups(
            canvases = reconcileResult.canvases,
            regionLabelsById = regionLabelsById,
            canonicalRegionIds = canonicalRegionIds,
        ),
        cloudOnlyPlans = cloudOnlyPlans,
        reconcileResult = reconcileResult,
    )
}
