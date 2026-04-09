package com.example.mapapp

import android.app.Application
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.example.mapapp.auth.SuperTokensAuthInterceptor
import com.example.mapapp.auth.SuperTokensRefreshAuthenticator
import com.example.mapapp.draw.DrawingCanvasSessionState
import com.example.mapapp.utils.AvailableRegionsStore
import com.example.mapapp.utils.BaseMapStylesStore
import com.example.mapapp.utils.MapSessionStore
import com.example.mapapp.utils.ServerConnectionMonitor
import com.example.mapapp.utils.ServerConnectionTrackingInterceptor
import com.example.mapapp.utils.getAvailableRegionsURL
import com.example.mapapp.utils.getBaseStylesURL
import com.example.mapapp.utils.getOnlineURL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.offline.OfflineRegion


data class SelectedOnlineRegionRef(val regionId: String)
data class SelectedOfflineRegionRef(val offlineRegionId: Long)

data class MapSessionState(
    val cameraLat: Double? = null,
    val cameraLng: Double? = null,
    val cameraZoom: Double? = null,
    val cameraBearing: Double? = null,
    val cameraTilt: Double? = null,
    val onlineStyleId: String? = null,
    val activityState: MapActivityState = MapActivityState.DEFAULT,
    val isDrawingCanvasVisible: Boolean = true,
)

data class MapUiState(
    val baseMapStyles: List<MapStyle> = emptyList(),
    val rootNavRegion: NavRegion? = null,
    val selectedMainMenuTab: String = "REGIONS",
    val mapReturnTab: String = "REGIONS",
    val regionHistoryNames: List<String> = emptyList(),
    val regionHistory: List<NavRegion> = emptyList(),
    val selectedOnlineRegionRef: SelectedOnlineRegionRef? = null,
    val selectedOfflineRegionRef: SelectedOfflineRegionRef? = null,
    val regionNavigationNonce: Int = 0,
    val offlineRegions: List<OfflineRegionItem> = emptyList(),
    val mapSessionState: MapSessionState = MapSessionState(),
    val hasServerConnectionIssue: Boolean = false,
    val isLoadingInitial: Boolean = false,
    val isRefreshingRegions: Boolean = false,
    val error: String? = null,
)

class MapViewModel(
    application: Application,
    private val savedStateHandle: SavedStateHandle,
) : AndroidViewModel(application) {
    val drawingCanvasSession = DrawingCanvasSessionState()

    private fun formatRegionPath(pathNames: List<String>): String =
        pathNames.joinToString(prefix = "[", postfix = "]") { "\"$it\"" }

    private fun resolveRegionPathNames(root: NavRegion, historyNames: List<String>): List<String> {
        val resolved = mutableListOf(root.name)
        var current = root
        val segments =
            if (historyNames.firstOrNull() == root.name) historyNames.drop(1) else historyNames

        for (segment in segments) {
            val next = current.subRegions.firstOrNull { it.name == segment }
            if (next == null) {
                Log.w(
                    TAG,
                    "Could not resolve region path segment=\"$segment\" from current=${current.name}; history=${
                        formatRegionPath(
                            historyNames
                        )
                    }"
                )
                break
            }
            resolved += next.name
            current = next
        }

        return resolved
    }

    private fun resolveRegionPath(root: NavRegion, historyNames: List<String>): NavRegion {
        var current = root
        val segments =
            if (historyNames.firstOrNull() == root.name) historyNames.drop(1) else historyNames

        for (segment in segments) {
            val next = current.subRegions.firstOrNull { it.name == segment }
            if (next == null) {
                Log.w(
                    TAG,
                    "Could not resolve current region segment=\"$segment\" from current=${current.name}; history=${
                        formatRegionPath(
                            historyNames
                        )
                    }"
                )
                return current
            }
            current = next
        }
        return current
    }

    private fun resolveRegionHistory(root: NavRegion, historyNames: List<String>): List<NavRegion> {
        val resolved = mutableListOf(root)
        var current = root
        val segments =
            if (historyNames.firstOrNull() == root.name) historyNames.drop(1) else historyNames

        for (segment in segments) {
            val next = current.subRegions.firstOrNull { it.name == segment }
            if (next == null) {
                Log.w(
                    TAG,
                    "Could not resolve region history segment=\"$segment\" from current=${current.name}; history=${
                        formatRegionPath(
                            historyNames
                        )
                    }"
                )
                break
            }
            resolved += next
            current = next
        }

        return resolved
    }

    private val httpClient = buildHttpClient()
    private val offlineRepository = OfflineRegionsRepository(application.applicationContext)
    private val baseMapStylesRepository = BaseMapStylesRepository(
        store = BaseMapStylesStore(application.applicationContext),
        fetchBaseMapStylesJson = {
            fetchBaseMapStylesJson(httpClient)
        },
    )
    private val availableRegionsRepository = AvailableRegionsRepository(
        store = AvailableRegionsStore(application.applicationContext),
        fetchAvailableRegionsJson = {
            fetchAvailableRegionsJson(httpClient)
        },
    )
    private val mapSessionStore = MapSessionStore(application.applicationContext)

    private val _uiState = MutableStateFlow(
        MapUiState(
            selectedMainMenuTab = savedStateHandle[KEY_SELECTED_MAIN_TAB] ?: "REGIONS",
            mapReturnTab = savedStateHandle[KEY_MAP_RETURN_TAB] ?: "REGIONS",
            regionHistoryNames = savedStateHandle[KEY_REGION_HISTORY_NAMES] ?: emptyList(),
            selectedOnlineRegionRef = (savedStateHandle[KEY_SELECTED_ONLINE_REGION_ID] as String?)
                ?.let { SelectedOnlineRegionRef(it) },
            selectedOfflineRegionRef = (savedStateHandle[KEY_SELECTED_OFFLINE_REGION_ID] as? Long)
                ?.let { SelectedOfflineRegionRef(it) },
            mapSessionState = MapSessionState(
                onlineStyleId = savedStateHandle[KEY_ONLINE_STYLE_ID],
            ),
            hasServerConnectionIssue = serverConnectionMonitor.hasConnectionIssue.value,
        )
    )
    val uiState: StateFlow<MapUiState> = _uiState.asStateFlow()

    private var bootstrapFetchJob: Job? = null

    init {
        observeServerConnection()
        observeOfflineRegions()
        offlineRepository.initializeIfNeeded()
    }

    private fun observeServerConnection() {
        viewModelScope.launch {
            serverConnectionMonitor.hasConnectionIssue.collect { hasConnectionIssue ->
                _uiState.update { it.copy(hasServerConnectionIssue = hasConnectionIssue) }
            }
        }
    }

    private fun observeOfflineRegions() {
        viewModelScope.launch {
            offlineRepository.offlineRegions.collect { regions ->
                _uiState.update { it.copy(offlineRegions = regions) }
            }
        }
    }


    fun loadServerDataIfNeeded() {
        val current = _uiState.value
        if (current.baseMapStyles.isNotEmpty() && current.rootNavRegion != null) return
        if (bootstrapFetchJob?.isActive == true) return
        bootstrapFetchJob = viewModelScope.launch {
            fetchServerData(force = false)
        }
    }

    fun refreshServerData() {
        if (bootstrapFetchJob?.isActive == true) {
            bootstrapFetchJob?.cancel()
        }
        bootstrapFetchJob = viewModelScope.launch {
            fetchServerData(force = true)
        }
    }

    private suspend fun fetchServerData(force: Boolean) {
        val current = _uiState.value
        if (!force && current.baseMapStyles.isNotEmpty() && current.rootNavRegion != null) {
            return
        }
        if (!force) {
            if (current.baseMapStyles.isEmpty()) {
                val cachedStyles = withContext(Dispatchers.IO) {
                    baseMapStylesRepository.loadCachedStyles()
                }
                if (cachedStyles.isNotEmpty()) {
                    _uiState.update { it.copy(baseMapStyles = cachedStyles) }
                }
            }
            if (current.mapSessionState.onlineStyleId == null) {
                val cachedOnlineStyleId = withContext(Dispatchers.IO) {
                    mapSessionStore.loadSelectedOnlineStyleId()
                }
                if (cachedOnlineStyleId != null) {
                    applyOnlineStyleId(cachedOnlineStyleId)
                }
            }
            if (current.rootNavRegion == null) {
                val cachedRegion = withContext(Dispatchers.IO) {
                    availableRegionsRepository.loadCachedRegions()
                }
                if (cachedRegion != null) {
                    applyRootNavRegion(cachedRegion)
                }
            }
        }
        _uiState.update {
            it.copy(
                isLoadingInitial = it.rootNavRegion == null,
                isRefreshingRegions = true,
                error = null,
            )
        }
        var stylesError: Exception? = null
        val styles = try {
            withContext(Dispatchers.IO) {
                baseMapStylesRepository.refreshStyles()
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to load base map styles", e)
            stylesError = e
            _uiState.value.baseMapStyles
        }
        val refreshedRegion = try {
            withContext(Dispatchers.IO) {
                availableRegionsRepository.refreshRegions()
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to load available regions", e)
            null
        }
        refreshedRegion?.let(::applyRootNavRegion)
        val hasRegions = refreshedRegion != null || _uiState.value.rootNavRegion != null
        _uiState.update {
            it.copy(
                baseMapStyles = styles,
                isLoadingInitial = false,
                isRefreshingRegions = false,
                error = when {
                    !hasRegions -> "Failed to load available regions"
                    styles.isEmpty() && stylesError != null -> stylesError?.message
                    else -> null
                },
            )
        }
    }

    private fun applyRootNavRegion(root: NavRegion) {
        val savedHistoryNames = savedStateHandle[KEY_REGION_HISTORY_NAMES] ?: emptyList<String>()
        val restoredHistoryNames = resolveRegionPathNames(root, savedHistoryNames)
        val restoredHistory = resolveRegionHistory(root, restoredHistoryNames)
        val flattened = flattenRegions(root)
        val selectedOnlineRegionId = savedStateHandle[KEY_SELECTED_ONLINE_REGION_ID] as String?
        val selectedOnlineRegionRef = selectedOnlineRegionId
            ?.takeIf { targetId -> flattened.any { region -> region.id == targetId } }
            ?.let(::SelectedOnlineRegionRef)

        if (selectedOnlineRegionId != null && selectedOnlineRegionRef == null) {
            savedStateHandle[KEY_SELECTED_ONLINE_REGION_ID] = null
        }
        savedStateHandle[KEY_REGION_HISTORY_NAMES] = restoredHistoryNames

        _uiState.update {
            it.copy(
                rootNavRegion = root,
                regionHistoryNames = restoredHistoryNames,
                regionHistory = restoredHistory,
                selectedOnlineRegionRef = selectedOnlineRegionRef,
                error = null,
            )
        }
    }

    fun onSelectedMainTabChange(tab: String) {
        savedStateHandle[KEY_SELECTED_MAIN_TAB] = tab
        _uiState.update { it.copy(selectedMainMenuTab = tab) }
    }

    fun onMapReturnTabChange(tab: String) {
        savedStateHandle[KEY_MAP_RETURN_TAB] = tab
        _uiState.update { it.copy(mapReturnTab = tab) }
    }

    fun onOnlineRegionClicked(region: NavRegion) {
        if (region.subRegions.isNotEmpty()) {
            onNavigateToSubRegion(region)
            return
        }
        // Leaf regions without tile_id are browseable but not mappable.
        if (region.id.isBlank()) {
            Log.w(TAG, "Ignoring leaf region without tile_id: name=${region.name}")
            return
        }
        savedStateHandle[KEY_SELECTED_ONLINE_REGION_ID] = region.id
        savedStateHandle[KEY_SELECTED_OFFLINE_REGION_ID] = null
        _uiState.update {
            it.copy(
                selectedOnlineRegionRef = SelectedOnlineRegionRef(region.id),
                selectedOfflineRegionRef = null,
                regionNavigationNonce = it.regionNavigationNonce + 1,
            )
        }
    }

    private fun onNavigateToSubRegion(region: NavRegion) {
        val updated = _uiState.value.regionHistoryNames + region.name
        val root = _uiState.value.rootNavRegion
        val resolvedHistory = root?.let { resolveRegionHistory(it, updated) }.orEmpty()
        savedStateHandle[KEY_REGION_HISTORY_NAMES] = updated
        _uiState.update { it.copy(regionHistoryNames = updated, regionHistory = resolvedHistory) }
    }

    fun onOfflineRegionClicked(region: OfflineRegionItem) {
        val offlineRegionId = region.offlineRegion.id
        savedStateHandle[KEY_SELECTED_OFFLINE_REGION_ID] = offlineRegionId
        savedStateHandle[KEY_SELECTED_ONLINE_REGION_ID] = null
        _uiState.update {
            it.copy(
                selectedOnlineRegionRef = null,
                selectedOfflineRegionRef = SelectedOfflineRegionRef(offlineRegionId),
                regionNavigationNonce = it.regionNavigationNonce + 1,
            )
        }
    }

    fun onRegionBackClick() {
        val current = _uiState.value.regionHistoryNames
        if (current.size <= 1) return
        val updated = current.dropLast(1)
        val root = _uiState.value.rootNavRegion
        val resolvedHistory = root?.let { resolveRegionHistory(it, updated) }.orEmpty()
        savedStateHandle[KEY_REGION_HISTORY_NAMES] = updated
        _uiState.update { it.copy(regionHistoryNames = updated, regionHistory = resolvedHistory) }
    }

    fun resolveCurrentRegion(): NavRegion? {
        val root = _uiState.value.rootNavRegion ?: return null
        val historyNames = _uiState.value.regionHistoryNames
        return resolveRegionPath(root, historyNames)
    }

    fun resolveSelectedOnlineRegion(): NavRegion? {
        val root = _uiState.value.rootNavRegion ?: return null
        val refId = _uiState.value.selectedOnlineRegionRef?.regionId ?: return null
        return flattenRegions(root).find { it.id == refId }
    }

    fun resolveSelectedOfflineRegion(): OfflineRegion? {
        val ref = _uiState.value.selectedOfflineRegionRef ?: return null
        return _uiState.value.offlineRegions
            .firstOrNull { region -> region.offlineRegion.id == ref.offlineRegionId }
            ?.offlineRegion
    }

    fun createOfflineRegion(
        region: RegionSelection,
        regionId: String,
        styleUri: String,
        onlineStyleUri: String,
        sourceRegionBounds: LatLngBounds,
        defaultRegionMinZoom: Double,
        styleId: String?,
        selectedSourceIds: List<String>,
        onError: (String) -> Unit = {},
    ) {
        offlineRepository.createRegion(
            region = region,
            regionId = regionId,
            styleUri = styleUri,
            onlineStyleUri = onlineStyleUri,
            sourceRegionBounds = sourceRegionBounds,
            defaultRegionMinZoom = defaultRegionMinZoom,
            styleId = styleId,
            selectedSourceIds = selectedSourceIds,
            onError = onError,
        )
    }

    fun deleteOfflineRegion(region: OfflineRegionItem) {
        offlineRepository.deleteRegion(region)
    }

    fun updateMapSession(transform: (MapSessionState) -> MapSessionState) {
        _uiState.update { it.copy(mapSessionState = transform(it.mapSessionState)) }
    }

    fun setOnlineStyleId(styleId: String?) {
        applyOnlineStyleId(styleId)
        viewModelScope.launch(Dispatchers.IO) {
            mapSessionStore.saveSelectedOnlineStyleId(styleId)
        }
    }

    private fun applyOnlineStyleId(styleId: String?) {
        savedStateHandle[KEY_ONLINE_STYLE_ID] = styleId
        _uiState.update {
            it.copy(
                mapSessionState = it.mapSessionState.copy(onlineStyleId = styleId)
            )
        }
    }

    fun getHttpClient(): OkHttpClient = httpClient

    companion object {
        private const val TAG = "MapViewModel"
        private const val KEY_SELECTED_MAIN_TAB = "selected_main_tab"
        private const val KEY_MAP_RETURN_TAB = "map_return_tab"
        private const val KEY_REGION_HISTORY_NAMES = "region_history_names"
        private const val KEY_SELECTED_ONLINE_REGION_ID = "selected_online_region_id"
        private const val KEY_SELECTED_OFFLINE_REGION_ID = "selected_offline_region_id"
        private const val KEY_ONLINE_STYLE_ID = "online_style_id"
        private val serverConnectionMonitor = ServerConnectionMonitor(getOnlineURL())

        private fun buildHttpClient(): OkHttpClient {
            return OkHttpClient.Builder()
                .addInterceptor(SuperTokensAuthInterceptor())
                .addInterceptor(ServerConnectionTrackingInterceptor(serverConnectionMonitor))
                .authenticator(SuperTokensRefreshAuthenticator())
                .build()
        }

        private suspend fun fetchBaseMapStylesJson(httpClient: OkHttpClient): String {
            val stylesRequest = Request.Builder().url(getBaseStylesURL("")).build()
            return httpClient.newCall(stylesRequest).execute().use { response ->
                if (!response.isSuccessful) {
                    throw Exception("Failed to fetch base map styles: ${response.code}")
                }
                response.body?.string()
                    ?: throw Exception("Empty response body for base map styles")
            }
        }

        private suspend fun fetchAvailableRegionsJson(httpClient: OkHttpClient): String {
            val regionsRequest = Request.Builder().url(getAvailableRegionsURL()).build()
            return httpClient.newCall(regionsRequest).execute().use { response ->
                if (!response.isSuccessful) {
                    throw Exception("Failed to fetch available_regions: ${response.code}")
                }
                response.body?.string()
                    ?: throw Exception("Empty response body for available_regions")
            }
        }
    }
}
