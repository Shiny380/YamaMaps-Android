package com.dmcdev.yama.community

import android.util.Log
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import androidx.paging.cachedIn
import com.dmcdev.yama.MAP_SCREEN_TAG
import com.dmcdev.yama.cloud.PendingTransientMapOpenRequest
import com.dmcdev.yama.cloud.TransientMapOpenTarget
import com.dmcdev.yama.cloud.TransientPlan
import com.dmcdev.yama.draw.CanvasRepository
import com.dmcdev.yama.draw.cloud.GeoJsonPublishedDocumentDetail
import com.dmcdev.yama.draw.cloud.GeoJsonPublishedReportReason
import com.dmcdev.yama.draw.cloud.GeoJsonPublishedReportRequest
import com.dmcdev.yama.draw.cloud.PublishedGeoJsonApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal const val COMMUNITY_PAGE_SIZE = 15
internal const val COMMUNITY_DEFAULT_USE_REGION_FILTER = false
private const val COMMUNITY_PREFETCH_DISTANCE = 2
private const val COMMUNITY_TITLE_QUERY_KEY = "community_title_query"
private const val COMMUNITY_USE_REGION_FILTER_KEY = "community_use_region_filter"
private const val COMMUNITY_SEARCH_FILTERS_EXPANDED_KEY = "community_search_filters_expanded"

private data class CommunityPagingInputs(
    val userId: String?,
    val titleQuery: String,
    val useRegionFilter: Boolean,
    val currentRegionFilter: CommunityRegionFilter?,
)

internal data class CommunityInfoSheetState(
    val slug: String,
    val isLoading: Boolean = true,
    val detail: GeoJsonPublishedDocumentDetail? = null,
    val errorMessage: String? = null,
)

internal data class CommunityReportDialogState(
    val slug: String,
    val title: String,
    val selectedReason: GeoJsonPublishedReportReason = GeoJsonPublishedReportReason.SPAM,
    val details: String = "",
    val isSubmitting: Boolean = false,
)

internal sealed interface CommunityUiEvent {
    data class ShowToast(
        val message: String,
    ) : CommunityUiEvent

    data class OpenPublishedDocument(
        val request: PendingTransientMapOpenRequest,
    ) : CommunityUiEvent
}

@OptIn(ExperimentalCoroutinesApi::class)
internal class CommunityViewModel(
    private val savedStateHandle: SavedStateHandle,
    private val publishedGeoJsonApi: PublishedGeoJsonApi,
    private val canvasRepository: CanvasRepository,
) : ViewModel() {
    private val currentUserId = MutableStateFlow<String?>(null)
    private val currentRegionFilter = MutableStateFlow<CommunityRegionFilter?>(null)
    private val nextOpenRequestToken = MutableStateFlow(1)
    private val _infoSheetState = MutableStateFlow<CommunityInfoSheetState?>(null)
    private val _reportDialogState = MutableStateFlow<CommunityReportDialogState?>(null)
    private val _activeActionSlug = MutableStateFlow<String?>(null)
    private val _ownedPublishedSlugs = MutableStateFlow<Set<String>>(emptySet())
    private val _events = MutableSharedFlow<CommunityUiEvent>()

    val titleQuery: StateFlow<String> = savedStateHandle.getStateFlow(COMMUNITY_TITLE_QUERY_KEY, "")
    val useRegionFilter: StateFlow<Boolean> =
        savedStateHandle.getStateFlow(
            COMMUNITY_USE_REGION_FILTER_KEY,
            COMMUNITY_DEFAULT_USE_REGION_FILTER,
        )
    val isSearchFiltersExpanded: StateFlow<Boolean> =
        savedStateHandle.getStateFlow(COMMUNITY_SEARCH_FILTERS_EXPANDED_KEY, false)
    val infoSheetState: StateFlow<CommunityInfoSheetState?> = _infoSheetState.asStateFlow()
    val reportDialogState: StateFlow<CommunityReportDialogState?> = _reportDialogState.asStateFlow()
    val activeActionSlug: StateFlow<String?> = _activeActionSlug.asStateFlow()
    val ownedPublishedSlugs: StateFlow<Set<String>> = _ownedPublishedSlugs.asStateFlow()
    val events: SharedFlow<CommunityUiEvent> = _events.asSharedFlow()

    val communityPlans: Flow<PagingData<CommunityListItem>> = combine(
        currentUserId,
        titleQuery,
        useRegionFilter,
        currentRegionFilter,
    ) { userId, query, useRegionFilter, regionFilter ->
        CommunityPagingInputs(
            userId = userId?.takeIf(String::isNotBlank),
            titleQuery = query,
            useRegionFilter = useRegionFilter,
            currentRegionFilter = if (useRegionFilter) regionFilter else null,
        )
    }
        .distinctUntilChanged()
        .flatMapLatest { inputs ->
            if (inputs.userId.isNullOrBlank()) {
                flowOf(PagingData.empty())
            } else {
                val query = CommunityPublishedQuery(
                    title = inputs.titleQuery.trim().ifBlank { null },
                    bbox = inputs.currentRegionFilter?.bbox,
                )
                Pager(
                    config = PagingConfig(
                        pageSize = COMMUNITY_PAGE_SIZE,
                        initialLoadSize = COMMUNITY_PAGE_SIZE,
                        prefetchDistance = COMMUNITY_PREFETCH_DISTANCE,
                        enablePlaceholders = false,
                    ),
                    pagingSourceFactory = {
                        CommunityPagingSource(
                            query = query,
                            loadPage = publishedGeoJsonApi::listPublishedDocuments,
                        )
                    },
                ).flow
            }
        }
        .cachedIn(viewModelScope)

    init {
        viewModelScope.launch {
            combine(currentUserId, canvasRepository.changeToken) { userId, _ ->
                userId?.takeIf(String::isNotBlank)
            }.collect { userId ->
                _ownedPublishedSlugs.value = if (userId == null) {
                    emptySet()
                } else {
                    withContext(Dispatchers.IO) {
                        findOwnedPublishedSlugs(
                            canvases = canvasRepository.loadAllCanvases(userId),
                            currentUserId = userId,
                        )
                    }
                }
            }
        }
    }

    fun updateUserId(userId: String?) {
        currentUserId.value = userId
    }

    fun updateCurrentRegionFilter(regionFilter: CommunityRegionFilter?) {
        currentRegionFilter.value = regionFilter
    }

    fun onTitleQueryChange(value: String) {
        savedStateHandle[COMMUNITY_TITLE_QUERY_KEY] = value
    }

    fun onUseRegionFilterChange(enabled: Boolean) {
        savedStateHandle[COMMUNITY_USE_REGION_FILTER_KEY] = enabled
    }

    fun expandSearchFilters() {
        savedStateHandle[COMMUNITY_SEARCH_FILTERS_EXPANDED_KEY] = true
    }

    fun collapseSearchFilters() {
        savedStateHandle[COMMUNITY_SEARCH_FILTERS_EXPANDED_KEY] = false
    }

    fun openInfoSheet(slug: String) {
        _infoSheetState.value = CommunityInfoSheetState(slug = slug)
        viewModelScope.launch {
            val result = runCatching { loadDetail(slug) }
            _infoSheetState.value = result.fold(
                onSuccess = { detail ->
                    CommunityInfoSheetState(
                        slug = slug,
                        isLoading = false,
                        detail = detail,
                    )
                },
                onFailure = { error ->
                    Log.e(MAP_SCREEN_TAG, "Failed to load community detail.", error)
                    CommunityInfoSheetState(
                        slug = slug,
                        isLoading = false,
                        errorMessage = error.message ?: "Couldn't load this plan right now.",
                    )
                },
            )
        }
    }

    fun dismissInfoSheet() {
        _infoSheetState.value = null
    }

    fun showReportDialog(
        slug: String,
        title: String,
    ) {
        _reportDialogState.value = CommunityReportDialogState(
            slug = slug,
            title = title,
        )
    }

    fun dismissReportDialog() {
        _reportDialogState.value = null
    }

    fun onReportReasonSelected(reason: GeoJsonPublishedReportReason) {
        _reportDialogState.value = _reportDialogState.value?.copy(selectedReason = reason)
    }

    fun onReportDetailsChange(details: String) {
        _reportDialogState.value = _reportDialogState.value?.copy(details = details.ifBlank { "" })
    }

    fun submitReport() {
        val state = _reportDialogState.value ?: return
        if (state.isSubmitting) return
        val normalizedDetails = state.details.trim().ifBlank { "" }
        val normalizedState = state.copy(details = normalizedDetails)
        _reportDialogState.value = normalizedState.copy(isSubmitting = true)
        viewModelScope.launch {
            val result = runCatching {
                withContext(Dispatchers.IO) {
                    publishedGeoJsonApi.reportPublishedDocument(
                        slug = normalizedState.slug,
                        requestBody = GeoJsonPublishedReportRequest(
                            reason = normalizedState.selectedReason,
                            details = normalizedState.details,
                        ),
                    )
                }
            }
            result.onSuccess {
                _reportDialogState.value = null
                _events.emit(CommunityUiEvent.ShowToast("Report submitted."))
            }.onFailure { error ->
                Log.e(MAP_SCREEN_TAG, "Failed to submit published plan report.", error)
                _reportDialogState.value = normalizedState.copy(isSubmitting = false)
                _events.emit(
                    CommunityUiEvent.ShowToast(
                        error.message ?: "Couldn't submit this report right now.",
                    ),
                )
            }
        }
    }

    fun savePublishedDocumentToLocal() {
        val slug = _activeActionSlug.value ?: return
        val resolvedUserId = currentUserId.value ?: return
        viewModelScope.launch {
            if (!canSavePublishedDocumentToLocal(slug, ownedPublishedSlugs.value)) {
                _activeActionSlug.value = null
                _events.emit(
                    CommunityUiEvent.ShowToast(
                        "Can't save your own published plan to local.",
                    ),
                )
                return@launch
            }
            val result = runCatching {
                val detail = loadDetail(slug)
                val payload = parsePublishedCanvasPayload(detail)
                withContext(Dispatchers.IO) {
                    canvasRepository.saveCanvas(
                        userId = resolvedUserId,
                        regionId = payload.regionId,
                        canvasId = null,
                        name = payload.canvasName,
                        notes = payload.canvasNotes,
                        drawings = payload.drawings,
                    )
                }
            }
            _activeActionSlug.value = null
            result.onSuccess {
                _events.emit(CommunityUiEvent.ShowToast("Saved local copy."))
            }.onFailure { error ->
                Log.e(MAP_SCREEN_TAG, "Failed to save published plan locally.", error)
                _events.emit(
                    CommunityUiEvent.ShowToast(
                        error.message ?: "Couldn't save this plan right now.",
                    ),
                )
            }
        }
    }

    fun onSavePublishedDocumentToLocal(slug: String) {
        if (_activeActionSlug.value != null) return
        if (!canSavePublishedDocumentToLocal(slug, ownedPublishedSlugs.value)) {
            viewModelScope.launch {
                _events.emit(
                    CommunityUiEvent.ShowToast(
                        "Can't save your own published plan to local.",
                    ),
                )
            }
            return
        }
        _activeActionSlug.value = slug
        savePublishedDocumentToLocal()
    }

    fun onOpenPublishedDocumentOnMap(slug: String) {
        if (_activeActionSlug.value != null) return
        _activeActionSlug.value = slug
        viewModelScope.launch {
            val result = runCatching {
                val detail = loadDetail(slug)
                val payload = parsePublishedCanvasPayload(detail)
                PendingTransientMapOpenRequest(
                    requestToken = nextOpenRequestToken.value,
                    target = TransientMapOpenTarget.Plan(
                        TransientPlan(
                            cloudDocumentId = slug,
                            regionId = payload.regionId,
                            title = payload.canvasName,
                            notes = payload.canvasNotes,
                            drawings = payload.drawings,
                            publishedAuthor = detail.author,
                        ),
                    ),
                )
            }
            _activeActionSlug.value = null
            result.onSuccess { request ->
                nextOpenRequestToken.value += 1
                _events.emit(CommunityUiEvent.OpenPublishedDocument(request))
            }.onFailure { error ->
                Log.e(MAP_SCREEN_TAG, "Failed to open published plan on map.", error)
                _events.emit(
                    CommunityUiEvent.ShowToast(
                        error.message ?: "Couldn't open this plan right now.",
                    ),
                )
            }
        }
    }

    private suspend fun loadDetail(slug: String): GeoJsonPublishedDocumentDetail =
        withContext(Dispatchers.IO) {
            publishedGeoJsonApi.getPublishedDocument(slug)
        }

    companion object {
        fun factory(
            publishedGeoJsonApi: PublishedGeoJsonApi,
            canvasRepository: CanvasRepository,
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                CommunityViewModel(
                    savedStateHandle = createSavedStateHandle(),
                    publishedGeoJsonApi = publishedGeoJsonApi,
                    canvasRepository = canvasRepository,
                )
            }
        }
    }
}
