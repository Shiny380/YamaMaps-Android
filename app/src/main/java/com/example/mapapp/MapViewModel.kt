package com.example.mapapp

import android.app.Application
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.example.mapapp.auth.SuperTokensAuthInterceptor
import com.example.mapapp.auth.SuperTokensRefreshAuthenticator
import com.example.mapapp.draw.DrawingCanvasSessionState
import com.example.mapapp.utils.getAvailableRegionsURL
import com.example.mapapp.utils.getBaseStylesURL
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
import org.json.JSONObject
import org.maplibre.android.offline.OfflineRegion


data class SelectedOnlineRegionRef(val regionId: String)
data class SelectedOfflineRegionRef(val regionId: String, val layerId: Long?)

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
    val offlineRegions: List<OfflineRegionLayerGroup> = emptyList(),
    val mapSessionState: MapSessionState = MapSessionState(),
    val isLoading: Boolean = false,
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

    private val httpClient = OkHttpClient.Builder()
        .addInterceptor(SuperTokensAuthInterceptor())
        .authenticator(SuperTokensRefreshAuthenticator())
        .build()

    private val offlineRepository = OfflineRegionsRepository(application.applicationContext)

    private val _uiState = MutableStateFlow(
        MapUiState(
            selectedMainMenuTab = savedStateHandle[KEY_SELECTED_MAIN_TAB] ?: "REGIONS",
            mapReturnTab = savedStateHandle[KEY_MAP_RETURN_TAB] ?: "REGIONS",
            regionHistoryNames = savedStateHandle[KEY_REGION_HISTORY_NAMES] ?: emptyList(),
            selectedOnlineRegionRef = (savedStateHandle[KEY_SELECTED_ONLINE_REGION_ID] as String?)
                ?.let { SelectedOnlineRegionRef(it) },
            selectedOfflineRegionRef = (savedStateHandle[KEY_SELECTED_OFFLINE_REGION_ID] as String?)
                ?.let { regionId ->
                    SelectedOfflineRegionRef(
                        regionId = regionId,
                        layerId = savedStateHandle[KEY_SELECTED_OFFLINE_LAYER_ID],
                    )
                },
            mapSessionState = MapSessionState(
                onlineStyleId = savedStateHandle[KEY_ONLINE_STYLE_ID],
            ),
        )
    )
    val uiState: StateFlow<MapUiState> = _uiState.asStateFlow()

    private var bootstrapFetchJob: Job? = null

    init {
        observeOfflineRegions()
        offlineRepository.initializeIfNeeded()
    }

    private fun observeOfflineRegions() {
        viewModelScope.launch {
            offlineRepository.groupedRegions.collect { groups ->
                _uiState.update { it.copy(offlineRegions = groups) }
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
        _uiState.update { it.copy(isLoading = true, error = null) }
        try {
            val (styles, parsedRegion) = withContext(Dispatchers.IO) {
                val stylesRequest = Request.Builder().url(getBaseStylesURL("")).build()
                val styles = httpClient.newCall(stylesRequest).execute().use { response ->
                    if (!response.isSuccessful) {
                        throw Exception("Failed to fetch base map styles: ${response.code}")
                    }
                    val body = response.body?.string()
                        ?: throw Exception("Empty response body for base map styles")
                    val jsonArray = org.json.JSONArray(body)
                    List(jsonArray.length()) { i ->
                        val jsonObject = jsonArray.getJSONObject(i)
                        MapStyle(jsonObject.getString("id"), jsonObject.getString("name"))
                    }
                }

                val parsedRegion = try {
                    val regionsRequest = Request.Builder().url(getAvailableRegionsURL()).build()
                    httpClient.newCall(regionsRequest).execute().use { response ->
                        if (!response.isSuccessful) {
                            throw Exception("Failed to fetch available_regions: ${response.code}")
                        }
                        val body = response.body?.string()
                            ?: throw Exception("Empty response body for available_regions")
                        parseNavRegion(JSONObject(body))
                    }
                } catch (e: Exception) {
                    Log.e(TAG, "Failed to load available regions", e)
                    null
                }
                styles to parsedRegion
            }
            _uiState.update {
                val restoredHistoryNames = parsedRegion?.let { root ->
                    val savedHistoryNames =
                        savedStateHandle[KEY_REGION_HISTORY_NAMES] ?: emptyList<String>()
                    resolveRegionPathNames(root, savedHistoryNames)
                }.orEmpty()
                val restoredHistory = parsedRegion?.let { root ->
                    resolveRegionHistory(root, restoredHistoryNames)
                }.orEmpty()
                if (parsedRegion != null) {
                    savedStateHandle[KEY_REGION_HISTORY_NAMES] = restoredHistoryNames
                }
                it.copy(
                    baseMapStyles = styles,
                    rootNavRegion = parsedRegion,
                    regionHistoryNames = restoredHistoryNames,
                    regionHistory = restoredHistory,
                    isLoading = false,
                    error = null,
                )
            }
        } catch (e: Exception) {
            _uiState.update { it.copy(isLoading = false, error = e.message ?: "Failed to load") }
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
        savedStateHandle[KEY_SELECTED_OFFLINE_LAYER_ID] = null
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

    fun onOfflineRegionClicked(region: OfflineRegionLayerGroup) {
        val layerId = region.layers.firstOrNull()?.id
        savedStateHandle[KEY_SELECTED_OFFLINE_REGION_ID] = region.regionId
        savedStateHandle[KEY_SELECTED_OFFLINE_LAYER_ID] = layerId
        savedStateHandle[KEY_SELECTED_ONLINE_REGION_ID] = null
        _uiState.update {
            it.copy(
                selectedOnlineRegionRef = null,
                selectedOfflineRegionRef = SelectedOfflineRegionRef(region.regionId, layerId),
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
            .firstOrNull { it.regionId == ref.regionId }
            ?.layers
            ?.firstOrNull { layer -> ref.layerId == null || layer.id == ref.layerId }
    }

    fun createOfflineRegion(
        region: RegionSelection,
        regionId: String,
        styleUri: String,
        styleId: String?,
        selectedSourceIds: List<String>,
        onError: (String) -> Unit = {},
    ) {
        offlineRepository.createRegion(
            region = region,
            regionId = regionId,
            styleUri = styleUri,
            styleId = styleId,
            selectedSourceIds = selectedSourceIds,
            onError = onError,
        )
    }

    fun deleteOfflineRegionGroup(region: OfflineRegionLayerGroup) {
        offlineRepository.deleteRegionGroup(region)
    }

    fun deleteOfflineRegionLayer(layer: OfflineRegion, region: OfflineRegionLayerGroup) {
        offlineRepository.deleteRegionLayer(layer, region)
    }

    fun updateMapSession(transform: (MapSessionState) -> MapSessionState) {
        _uiState.update { it.copy(mapSessionState = transform(it.mapSessionState)) }
    }

    fun setOnlineStyleId(styleId: String?) {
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
        private const val KEY_SELECTED_OFFLINE_LAYER_ID = "selected_offline_layer_id"
        private const val KEY_ONLINE_STYLE_ID = "online_style_id"
    }
}
