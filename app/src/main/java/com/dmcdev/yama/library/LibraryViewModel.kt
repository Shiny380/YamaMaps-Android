package com.dmcdev.yama.library

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.dmcdev.yama.MAP_SCREEN_TAG
import com.dmcdev.yama.draw.CanvasRepository
import com.dmcdev.yama.draw.SavedCanvas
import com.dmcdev.yama.draw.buildSavedCanvasConflictResolutionSuccessMessage
import com.dmcdev.yama.draw.buildSavedCanvasDeleteSuccessMessage
import com.dmcdev.yama.draw.buildSavedCanvasDisableSyncSuccessMessage
import com.dmcdev.yama.draw.buildSavedCanvasEnableSyncSuccessMessage
import com.dmcdev.yama.draw.buildSavedCanvasRetrySyncSuccessMessage
import com.dmcdev.yama.draw.cloud.GeoJsonSyncConflictAction
import com.dmcdev.yama.draw.cloud.GeoJsonSyncCoordinator
import com.dmcdev.yama.draw.cloud.GeoJsonSyncReconcileResult
import com.dmcdev.yama.draw.requireManagedSavedCanvas
import com.dmcdev.yama.offline.NavRegion
import com.dmcdev.yama.offline.OfflineRegionItem
import com.dmcdev.yama.record.RouteGpxRepository
import com.dmcdev.yama.record.SavedRouteRecording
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
)

internal data class LibraryUiState(
    val content: LibraryContent = LibraryContent(),
    val hasLoadedContent: Boolean = false,
    val isInitialLoadRunning: Boolean = false,
    val isRemoteRefreshRunning: Boolean = false,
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
}

private data class LibraryLoadArgs(
    val userId: String?,
    val availableRegionsRoot: NavRegion?,
    val offlineRegions: List<OfflineRegionItem>,
)

private data class LibraryLocalLoadResult(
    val content: LibraryContent,
    val regionLabelsById: Map<String, String>,
)

private data class LibraryReconcileUpdate(
    val canvasGroups: List<LibraryRegionGroup<LibraryCanvasRow>>,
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
) : ViewModel() {
    private val _uiState = MutableStateFlow(LibraryUiState())
    val uiState: StateFlow<LibraryUiState> = _uiState.asStateFlow()

    private val _events = MutableSharedFlow<LibraryUiEvent>()
    val events: SharedFlow<LibraryUiEvent> = _events.asSharedFlow()

    private var latestArgs: LibraryLoadArgs? = null
    private var loadJob: Job? = null
    private var isLocalContentStale = false
    private val remoteBootstrapAttemptedUserIds = mutableSetOf<String>()

    init {
        viewModelScope.launch {
            canvasRepository.changeToken.drop(1).collect {
                isLocalContentStale = true
            }
        }
        viewModelScope.launch {
            routeGpxRepository.changeToken.drop(1).collect {
                isLocalContentStale = true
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

    fun refreshLibraryFromRemote() {
        latestArgs?.let { args -> startLoad(args, reconcileRemote = true) }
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

    fun updateRecordingInfo(
        recording: SavedRouteRecording,
        requestedTitle: String,
        requestedNotes: String,
    ) {
        val resolvedUserId = latestArgs?.userId ?: return
        viewModelScope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    routeGpxRepository.updateSavedRecordingInfo(
                        userId = resolvedUserId,
                        recording = recording,
                        requestedName = requestedTitle,
                        requestedNotes = requestedNotes,
                    )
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

    fun enableCanvasSync(savedCanvas: SavedCanvas) {
        val resolvedUserId = latestArgs?.userId ?: return
        viewModelScope.launch {
            runCatching {
                requireManagedSavedCanvas(
                    geoJsonSyncCoordinator.enableSync(
                        userId = resolvedUserId,
                        regionId = savedCanvas.regionId,
                        canvasId = savedCanvas.id,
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
                _events.emit(
                    LibraryUiEvent.ShowToast(
                        message = buildSavedCanvasEnableSyncSuccessMessage(),
                        feedback = LibraryToastFeedback.SyncSuccess,
                    ),
                )
            }.onFailure { error ->
                Log.e(MAP_SCREEN_TAG, "Failed to enable library canvas sync.", error)
                _events.emit(
                    LibraryUiEvent.ShowToast(
                        message = error.message ?: "Couldn't enable sync right now.",
                        feedback = LibraryToastFeedback.SyncError,
                    ),
                )
            }
        }
    }

    fun disableCanvasSync(savedCanvas: SavedCanvas) {
        val resolvedUserId = latestArgs?.userId ?: return
        viewModelScope.launch {
            runCatching {
                requireManagedSavedCanvas(
                    geoJsonSyncCoordinator.disableSync(
                        userId = resolvedUserId,
                        regionId = savedCanvas.regionId,
                        canvasId = savedCanvas.id,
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
                _events.emit(
                    LibraryUiEvent.ShowToast(
                        message = buildSavedCanvasDisableSyncSuccessMessage(savedCanvas),
                        feedback = LibraryToastFeedback.SyncSuccess,
                    ),
                )
            }.onFailure { error ->
                Log.e(MAP_SCREEN_TAG, "Failed to disable library canvas sync.", error)
                _events.emit(
                    LibraryUiEvent.ShowToast(
                        message = error.message ?: "Couldn't disable sync right now.",
                        feedback = LibraryToastFeedback.SyncError,
                    ),
                )
            }
        }
    }

    fun retryCanvasSync(savedCanvas: SavedCanvas) {
        val resolvedUserId = latestArgs?.userId ?: return
        viewModelScope.launch {
            runCatching {
                requireManagedSavedCanvas(
                    geoJsonSyncCoordinator.retrySync(
                        userId = resolvedUserId,
                        regionId = savedCanvas.regionId,
                        canvasId = savedCanvas.id,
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
                _events.emit(
                    LibraryUiEvent.ShowToast(
                        message = buildSavedCanvasRetrySyncSuccessMessage(),
                        feedback = LibraryToastFeedback.SyncSuccess,
                    ),
                )
            }.onFailure { error ->
                Log.e(MAP_SCREEN_TAG, "Failed to retry library canvas sync.", error)
                _events.emit(
                    LibraryUiEvent.ShowToast(
                        message = error.message ?: "Couldn't sync this plan right now.",
                        feedback = LibraryToastFeedback.SyncError,
                    ),
                )
            }
        }
    }

    fun resolveCanvasConflict(
        savedCanvas: SavedCanvas,
        action: GeoJsonSyncConflictAction,
    ) {
        val resolvedUserId = latestArgs?.userId ?: return
        viewModelScope.launch {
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
                _events.emit(
                    LibraryUiEvent.ShowToast(
                        message = buildSavedCanvasConflictResolutionSuccessMessage(action),
                        feedback = LibraryToastFeedback.SyncSuccess,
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
        }
    }

    fun deleteCanvas(savedCanvas: SavedCanvas) {
        val resolvedUserId = latestArgs?.userId ?: return
        viewModelScope.launch {
            runCatching {
                if (savedCanvas.syncEnabled) {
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
                    LibraryUiEvent.ShowToast(buildSavedCanvasDeleteSuccessMessage(savedCanvas)),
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

    fun deleteRecording(recording: SavedRouteRecording) {
        val resolvedUserId = latestArgs?.userId ?: return
        viewModelScope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    routeGpxRepository.deleteSavedRecording(resolvedUserId, recording)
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
    ) {
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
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

            runCatching {
                withContext(Dispatchers.IO) {
                    reconcileLibraryContent(
                        userId = args.userId,
                        regionLabelsById = localLoad.regionLabelsById,
                        geoJsonSyncCoordinator = geoJsonSyncCoordinator,
                    )
                }
            }.onFailure { error ->
                if (error is CancellationException) throw error
            }.onSuccess { reconcileUpdate ->
                _uiState.value = _uiState.value.copy(
                    content = _uiState.value.content.copy(
                        canvasGroups = reconcileUpdate.canvasGroups,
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
        }
    }

    companion object {
        fun factory(
            canvasRepository: CanvasRepository,
            routeGpxRepository: RouteGpxRepository,
            geoJsonSyncCoordinator: GeoJsonSyncCoordinator,
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                LibraryViewModel(
                    canvasRepository = canvasRepository,
                    routeGpxRepository = routeGpxRepository,
                    geoJsonSyncCoordinator = geoJsonSyncCoordinator,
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
): LibraryLocalLoadResult {
    val regionLabelsById = buildLibraryRegionLabels(
        availableRegionsRoot = availableRegionsRoot,
        offlineSources = buildLibraryOfflineRegionSources(offlineRegions),
    )
    val canvases = canvasRepository.loadAllCanvases(userId)
    val recordings = routeGpxRepository.listAllSavedRecordingsForUser(userId)
    return LibraryLocalLoadResult(
        content = LibraryContent(
            canvasGroups = buildCanvasLibraryGroups(canvases, regionLabelsById),
            recordingGroups = buildRecordingLibraryGroups(recordings, regionLabelsById),
        ),
        regionLabelsById = regionLabelsById,
    )
}

private suspend fun reconcileLibraryContent(
    userId: String,
    regionLabelsById: Map<String, String>,
    geoJsonSyncCoordinator: GeoJsonSyncCoordinator,
): LibraryReconcileUpdate {
    val reconcileResult = geoJsonSyncCoordinator.reconcileLibraryCanvases(userId)
    return LibraryReconcileUpdate(
        canvasGroups = buildCanvasLibraryGroups(reconcileResult.canvases, regionLabelsById),
        reconcileResult = reconcileResult,
    )
}
