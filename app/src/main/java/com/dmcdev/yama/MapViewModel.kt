package com.dmcdev.yama

import android.app.Activity
import android.app.Application
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.dmcdev.yama.auth.SupabaseClientProvider
import com.dmcdev.yama.auth.SupabaseRefreshAuthenticator
import com.dmcdev.yama.auth.SupabaseSessionInterceptor
import com.dmcdev.yama.draw.DrawingCanvasSessionState
import com.dmcdev.yama.draw.MapDrawing
import com.dmcdev.yama.map.featureTypel.LayerGroupOverride
import com.dmcdev.yama.map.featureTypel.MapActivityState
import com.dmcdev.yama.map.featureTypel.SavedMapCamera
import com.dmcdev.yama.offline.AvailableRegionsRepository
import com.dmcdev.yama.offline.MapRegionProvider
import com.dmcdev.yama.offline.NavRegion
import com.dmcdev.yama.offline.NavRegionBoundsCandidate
import com.dmcdev.yama.offline.OfflineRegionItem
import com.dmcdev.yama.offline.OfflineRegionsRepository
import com.dmcdev.yama.offline.PinnedOnlineRegion
import com.dmcdev.yama.offline.RegionSelection
import com.dmcdev.yama.offline.buildAvailableRegionsRoot
import com.dmcdev.yama.offline.flattenRegions
import com.dmcdev.yama.offline.moveVisibleOnlineRegionPin
import com.dmcdev.yama.offline.providerRegionId
import com.dmcdev.yama.offline.reconcileOnlineRegionPins
import com.dmcdev.yama.offline.resolveOnlineRegionPin
import com.dmcdev.yama.offline.sameOnlineRegionPin
import com.dmcdev.yama.offline.toggleOnlineRegionPin
import com.dmcdev.yama.record.RouteRecordingRuntime
import com.dmcdev.yama.record.RouteRecordingSessionState
import com.dmcdev.yama.subscriptions.DataStoreEntitlementsCacheStore
import com.dmcdev.yama.subscriptions.EncryptedGoogleSubscriptionQueueStore
import com.dmcdev.yama.subscriptions.EntitlementPolicy
import com.dmcdev.yama.subscriptions.EntitlementsRepository
import com.dmcdev.yama.subscriptions.EntitlementsStore
import com.dmcdev.yama.subscriptions.GoogleBillingClientAdapter
import com.dmcdev.yama.subscriptions.GoogleSubscriptionConfiguration
import com.dmcdev.yama.subscriptions.GoogleSubscriptionCoordinator
import com.dmcdev.yama.subscriptions.GoogleSubscriptionPurchaseState
import com.dmcdev.yama.subscriptions.GoogleSubscriptionSyncHandler
import com.dmcdev.yama.subscriptions.GoogleSubscriptionSyncRepository
import com.dmcdev.yama.subscriptions.UserEntitlements
import com.dmcdev.yama.utils.AvailableRegionsStore
import com.dmcdev.yama.utils.BaseMapStylesStore
import com.dmcdev.yama.utils.MapSessionStore
import com.dmcdev.yama.utils.ServerConnectionMonitor
import com.dmcdev.yama.utils.ServerConnectionTrackingInterceptor
import com.dmcdev.yama.utils.getAvailableRegionsURL
import com.dmcdev.yama.utils.getBaseStylesURL
import com.dmcdev.yama.utils.getCurrentServerBaseUrl
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.offline.OfflineRegion
import kotlin.time.Duration.Companion.milliseconds


data class SelectedOnlineRegionRef(val regionId: String)
data class SelectedOfflineRegionRef(val offlineRegionId: Long)

/**
 * A recreated ViewModel must not treat the same cached account as an account switch.
 * Without a saved owner we clear the old session instead of leaking its map to a new user.
 */
internal fun shouldPreserveRestoredMapSession(
    currentUserId: String?,
    savedUserId: String?,
    nextUserId: String?,
): Boolean = nextUserId != null && (currentUserId ?: savedUserId) == nextUserId

internal fun isProviderRegion(region: NavRegion): Boolean =
    region.id.startsWith(providerRegionId(""))

internal fun collapseProviderOnlyHistory(
    rootName: String,
    resolvedHistory: List<NavRegion>,
): List<String> = if (
    resolvedHistory.size == 2 && resolvedHistory.lastOrNull()?.let(::isProviderRegion) == true
) {
    listOf(rootName)
} else {
    resolvedHistory.map(NavRegion::name)
}

internal enum class OnlineRegionClickAction {
    Ignore,
    NavigateToSubRegion,
    OpenLeafRegion,
}

internal fun resolveOnlineRegionClickAction(region: NavRegion): OnlineRegionClickAction =
    when {
        !region.available -> OnlineRegionClickAction.Ignore
        region.subRegions.isNotEmpty() -> OnlineRegionClickAction.NavigateToSubRegion
        region.id.isBlank() -> OnlineRegionClickAction.Ignore
        else -> OnlineRegionClickAction.OpenLeafRegion
    }

internal sealed interface RegionOpenByIdResult {
    data class Online(
        val region: NavRegion,
        val changed: Boolean,
    ) : RegionOpenByIdResult

    data class Offline(
        val region: OfflineRegionItem,
        val changed: Boolean,
    ) : RegionOpenByIdResult

    data object Unresolved : RegionOpenByIdResult
}

private sealed interface ResolvedRegionOpenTarget {
    data class Online(
        val region: NavRegion,
        val targetHistoryNames: List<String>,
    ) : ResolvedRegionOpenTarget

    data class Offline(
        val region: OfflineRegionItem,
    ) : ResolvedRegionOpenTarget
}

data class MapSessionState(
    val cameraLat: Double? = null,
    val cameraLng: Double? = null,
    val cameraZoom: Double? = null,
    val cameraBearing: Double? = null,
    val cameraTilt: Double? = null,
    val onlineStyleIdsByRegion: Map<String, String> = emptyMap(),
    val activityState: MapActivityState = MapActivityState.DEFAULT,
    val isDrawingCanvasVisible: Boolean = true,
    val lastMapOpenKey: String? = null,
    val savedCamerasByMapKey: Map<String, SavedMapCamera> = emptyMap(),
    val savedLayerOverridesByKey: Map<String, Map<String, LayerGroupOverride>> = emptyMap(),
    val savedAllowLayeringByKey: Map<String, Boolean> = emptyMap(),
)

data class MapUiState(
    val baseMapStyles: List<MapStyle> = emptyList(),
    val regionProviders: List<MapRegionProvider> = emptyList(),
    val rootNavRegion: NavRegion? = null,
    val selectedMainMenuTab: String = MAIN_MENU_TAB_REGIONS,
    val mapReturnTab: String = MAIN_MENU_TAB_REGIONS,
    val regionHistoryNames: List<String> = emptyList(),
    val regionHistory: List<NavRegion> = emptyList(),
    val pinnedOnlineRegions: List<PinnedOnlineRegion> = emptyList(),
    val selectedOnlineRegionRef: SelectedOnlineRegionRef? = null,
    val selectedOfflineRegionRef: SelectedOfflineRegionRef? = null,
    val regionNavigationNonce: Int = 0,
    val offlineRegions: List<OfflineRegionItem> = emptyList(),
    val mapSessionState: MapSessionState = MapSessionState(),
    val entitlements: UserEntitlements = UserEntitlements.Free,
    val isEntitlementsLoading: Boolean = false,
    val hasServerConnectionIssue: Boolean = false,
    val isLoadingInitial: Boolean = false,
    val isRefreshingRegions: Boolean = false,
    val error: String? = null,
    val subscriptionPurchaseState: GoogleSubscriptionPurchaseState = GoogleSubscriptionPurchaseState.Idle,
)

class MapViewModel(
    application: Application,
    private val savedStateHandle: SavedStateHandle,
) : AndroidViewModel(application) {
    val drawingCanvasSession = DrawingCanvasSessionState()
    val routeRecordingSession: RouteRecordingSessionState = RouteRecordingRuntime.session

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

    private fun findRegionPathById(
        region: NavRegion,
        targetRegionId: String,
        path: List<NavRegion> = listOf(region),
    ): List<NavRegion>? {
        if (region.id == targetRegionId) return path
        for (child in region.subRegions) {
            val resolved = findRegionPathById(
                region = child,
                targetRegionId = targetRegionId,
                path = path + child,
            )
            if (resolved != null) {
                return resolved
            }
        }
        return null
    }

    private val serverConnectionMonitor = ServerConnectionMonitor(getCurrentServerBaseUrl())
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
    private var pinnedOnlineRegionsLoaded = false
    private var pinnedOnlineRegionsSaveJob: Job? = null
    private val entitlementsStore = EntitlementsStore(
        repository = EntitlementsRepository(httpClient),
        cacheStore = DataStoreEntitlementsCacheStore(application.applicationContext),
    )

    private val _uiState = MutableStateFlow(
        MapUiState(
            selectedMainMenuTab = savedStateHandle[KEY_SELECTED_MAIN_TAB] ?: MAIN_MENU_TAB_REGIONS,
            mapReturnTab = savedStateHandle[KEY_MAP_RETURN_TAB] ?: MAIN_MENU_TAB_REGIONS,
            regionHistoryNames = savedStateHandle[KEY_REGION_HISTORY_NAMES] ?: emptyList(),
            selectedOnlineRegionRef = (savedStateHandle[KEY_SELECTED_ONLINE_REGION_ID] as String?)
                ?.let { SelectedOnlineRegionRef(it) },
            selectedOfflineRegionRef = (savedStateHandle[KEY_SELECTED_OFFLINE_REGION_ID] as? Long)
                ?.let { SelectedOfflineRegionRef(it) },
            mapSessionState = MapSessionState(
                cameraLat = savedStateHandle[KEY_CAMERA_LAT],
                cameraLng = savedStateHandle[KEY_CAMERA_LNG],
                cameraZoom = savedStateHandle[KEY_CAMERA_ZOOM],
                cameraBearing = savedStateHandle[KEY_CAMERA_BEARING],
                cameraTilt = savedStateHandle[KEY_CAMERA_TILT],
                onlineStyleIdsByRegion = decodeSelectedOnlineStyleIdsByRegion(
                    savedStateHandle[KEY_ONLINE_STYLE_IDS_BY_REGION_JSON]
                ),
                activityState = savedStateHandle[KEY_ACTIVITY_STATE] ?: MapActivityState.DEFAULT,
                isDrawingCanvasVisible = savedStateHandle[KEY_IS_DRAWING_CANVAS_VISIBLE] ?: true,
                lastMapOpenKey = savedStateHandle[KEY_LAST_MAP_OPEN_KEY],
                savedCamerasByMapKey = decodeSavedCameras(
                    savedStateHandle[KEY_SAVED_CAMERAS_JSON]
                ),
                savedLayerOverridesByKey = decodeLayerOverridesByKey(
                    savedStateHandle[KEY_LAYER_OVERRIDES_JSON]
                ),
                savedAllowLayeringByKey = decodeAllowLayeringByKey(
                    savedStateHandle[KEY_ALLOW_LAYERING_JSON]
                ),
            ),
            hasServerConnectionIssue = serverConnectionMonitor.hasConnectionIssue.value,
        )
    )
    val uiState: StateFlow<MapUiState> = _uiState.asStateFlow()

    private var bootstrapFetchJob: Job? = null
    private var entitlementRefreshJob: Job? = null
    private var entitlementExpiryJob: Job? = null
    private var entitlementRefreshGeneration = 0L
    private var activeAuthenticatedUserId: String? = null
    private var googleSubscriptionCoordinator: GoogleSubscriptionCoordinator? = null
    private var subscriptionStateJob: Job? = null
    private var subscriptionPaywallJob: Job? = null

    val subscriptionsEnabled: Boolean
        get() = BuildConfig.SUBSCRIPTIONS_ENABLED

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
                reconcileEntitlementAccess()
            }
        }
    }

    fun onAuthenticatedUserChanged(userId: String?) {
        val restoredUserId: String? = savedStateHandle[KEY_MAP_SESSION_USER_ID]
        if (activeAuthenticatedUserId == userId &&
            (userId != null || restoredUserId == null)
        ) return
        val keepMapSession = shouldPreserveRestoredMapSession(
            currentUserId = activeAuthenticatedUserId,
            savedUserId = restoredUserId,
            nextUserId = userId,
        )
        entitlementRefreshJob?.cancel()
        entitlementExpiryJob?.cancel()
        entitlementExpiryJob = null
        googleSubscriptionCoordinator?.close()
        googleSubscriptionCoordinator = null
        subscriptionStateJob?.cancel()
        subscriptionStateJob = null
        subscriptionPaywallJob?.cancel()
        subscriptionPaywallJob = null
        entitlementRefreshGeneration += 1
        val refreshGeneration = entitlementRefreshGeneration
        activeAuthenticatedUserId = userId
        savedStateHandle[KEY_MAP_SESSION_USER_ID] = userId
        resetAuthenticatedUserState(clearMapSession = !keepMapSession)
        if (userId == null) return
        _uiState.update { it.copy(isEntitlementsLoading = true) }
        entitlementRefreshJob = viewModelScope.launch {
            try {
                entitlementsStore.restoreCachedEntitlements(userId)
                syncEntitlementsState()
                reconcileEntitlementAccess()
                refreshEntitlements(force = true)
            } finally {
                if (entitlementRefreshGeneration == refreshGeneration) {
                    _uiState.update { it.copy(isEntitlementsLoading = false) }
                    reconcileEntitlementAccess()
                }
            }
        }
    }

    fun onSessionRecovered() {
        refreshEntitlementsForActiveUser()
    }

    fun onAppForegrounded() {
        viewModelScope.launch {
            googleSubscriptionCoordinator?.start()
            googleSubscriptionCoordinator?.resumePaywall()
            googleSubscriptionCoordinator?.retryPendingSyncs()
            val state = _uiState.value
            if (state.rootNavRegion == null && state.baseMapStyles.isEmpty()) {
                return@launch
            }
            refreshEntitlements(force = false)
        }
    }

    fun prepareSubscriptionPaywall() {
        if (!subscriptionsEnabled) return
        if (entitlementsStore.current.hasActivePro) {
            _uiState.update {
                it.copy(subscriptionPurchaseState = GoogleSubscriptionPurchaseState.AlreadyPro)
            }
            return
        }
        subscriptionPaywallJob?.cancel()
        subscriptionPaywallJob = viewModelScope.launch {
            entitlementRefreshJob?.join()
            val userId = activeAuthenticatedUserId
            val coordinator = userId?.let(::getOrCreateGoogleSubscriptionCoordinator)
            if (coordinator == null) {
                _uiState.update {
                    it.copy(
                        subscriptionPurchaseState = GoogleSubscriptionPurchaseState.Unavailable(
                            "Subscriptions are not configured yet."
                        )
                    )
                }
                return@launch
            }
            coordinator.preparePaywall()
        }
    }

    fun purchaseSubscription(activity: Activity) {
        googleSubscriptionCoordinator?.purchase(activity)
    }

    fun restoreSubscriptions() {
        viewModelScope.launch {
            activeAuthenticatedUserId
                ?.let(::getOrCreateGoogleSubscriptionCoordinator)
                ?.restore()
        }
    }

    fun retrySubscription() {
        viewModelScope.launch {
            val coordinator = googleSubscriptionCoordinator
                ?: activeAuthenticatedUserId?.let(::getOrCreateGoogleSubscriptionCoordinator)
                ?: return@launch
            if (!coordinator.retryPendingSyncs()) {
                coordinator.preparePaywall()
            }
        }
    }

    fun onAppBackgrounded() {
        if (googleSubscriptionCoordinator?.isBillingOperationInProgress == true) return
        subscriptionPaywallJob?.cancel()
        subscriptionPaywallJob = null
        googleSubscriptionCoordinator?.pause()
    }

    fun onSubscriptionPaywallDismissed() {
        subscriptionPaywallJob?.cancel()
        subscriptionPaywallJob = null
        googleSubscriptionCoordinator?.dismissPaywall()
    }

    private fun getOrCreateGoogleSubscriptionCoordinator(userId: String): GoogleSubscriptionCoordinator? {
        googleSubscriptionCoordinator?.let { return it }
        val configuration = GoogleSubscriptionConfiguration.fromBuildConfig()
        if (!configuration.enabled || !configuration.isConfigured) return null
        val applicationContext = getApplication<Application>().applicationContext
        val handler = GoogleSubscriptionSyncHandler(
            userId = userId,
            repository = GoogleSubscriptionSyncRepository(httpClient),
            entitlementsStore = entitlementsStore,
            queueStore = EncryptedGoogleSubscriptionQueueStore(applicationContext),
            onEntitlementsChanged = {
                syncEntitlementsState()
                reconcileEntitlementAccess()
            },
        )
        val coordinator = GoogleSubscriptionCoordinator(
            configuration = configuration,
            userId = userId,
            billingClient = GoogleBillingClientAdapter(applicationContext),
            scope = viewModelScope,
            purchasedTokenHandler = handler,
        )
        googleSubscriptionCoordinator = coordinator
        subscriptionStateJob?.cancel()
        subscriptionStateJob = viewModelScope.launch {
            coordinator.state.collect { state ->
                _uiState.update { it.copy(subscriptionPurchaseState = state) }
            }
        }
        coordinator.start()
        return coordinator
    }

    override fun onCleared() {
        entitlementExpiryJob?.cancel()
        entitlementExpiryJob = null
        googleSubscriptionCoordinator?.close()
        googleSubscriptionCoordinator = null
        subscriptionStateJob?.cancel()
        subscriptionStateJob = null
        subscriptionPaywallJob?.cancel()
        subscriptionPaywallJob = null
        super.onCleared()
    }

    private fun refreshEntitlementsForActiveUser() {
        if (activeAuthenticatedUserId == null) return
        viewModelScope.launch {
            refreshEntitlements(force = true)
        }
    }

    private fun resetAuthenticatedUserState(clearMapSession: Boolean) {
        entitlementsStore.clear()
        if (clearMapSession) {
            savedStateHandle[KEY_SELECTED_MAIN_TAB] = MAIN_MENU_TAB_REGIONS
            savedStateHandle[KEY_MAP_RETURN_TAB] = MAIN_MENU_TAB_REGIONS
            savedStateHandle[KEY_REGION_HISTORY_NAMES] = emptyList<String>()
            savedStateHandle[KEY_SELECTED_ONLINE_REGION_ID] = null
            savedStateHandle[KEY_SELECTED_OFFLINE_REGION_ID] = null
        }
        _uiState.update {
            it.copy(
                selectedMainMenuTab = if (clearMapSession) MAIN_MENU_TAB_REGIONS else it.selectedMainMenuTab,
                mapReturnTab = if (clearMapSession) MAIN_MENU_TAB_REGIONS else it.mapReturnTab,
                regionHistoryNames = if (clearMapSession) emptyList() else it.regionHistoryNames,
                regionHistory = if (clearMapSession) emptyList() else it.regionHistory,
                selectedOnlineRegionRef = if (clearMapSession) null else it.selectedOnlineRegionRef,
                selectedOfflineRegionRef = if (clearMapSession) null else it.selectedOfflineRegionRef,
                entitlements = UserEntitlements.Free,
                subscriptionPurchaseState = GoogleSubscriptionPurchaseState.Idle,
                isEntitlementsLoading = false,
                error = null,
            )
        }
    }

    private fun syncEntitlementsState() {
        val entitlements = entitlementsStore.current
        _uiState.update { it.copy(entitlements = entitlements) }
        scheduleEntitlementExpiryReconciliation(entitlements)
    }

    private fun scheduleEntitlementExpiryReconciliation(entitlements: UserEntitlements) {
        entitlementExpiryJob?.cancel()
        val expiresAt = entitlements.expiresAt ?: return
        val delayMs = expiresAt.toEpochMilli() - System.currentTimeMillis()
        if (delayMs <= 0L || !entitlements.hasActivePro) return
        entitlementExpiryJob = viewModelScope.launch {
            delay(delayMs.milliseconds)
            syncEntitlementsState()
            reconcileEntitlementAccess()
        }
    }

    private suspend fun refreshEntitlements(force: Boolean) {
        val didChange = if (force) {
            entitlementsStore.refresh()
        } else {
            entitlementsStore.refreshIfNeeded()
        }
        syncEntitlementsState()
        if (didChange) {
            reconcileEntitlementAccess()
        }
    }

    private fun resolveProviderNode(root: NavRegion, providerId: String): NavRegion? =
        root.subRegions.firstOrNull { it.id == providerRegionId(providerId) }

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
            refreshEntitlements(force = true)
            fetchServerData(force = true)
        }
    }

    private suspend fun fetchServerData(force: Boolean) {
        if (!pinnedOnlineRegionsLoaded) {
            val restored = withContext(Dispatchers.IO) {
                mapSessionStore.loadPinnedOnlineRegions()
            }
            pinnedOnlineRegionsLoaded = true
            _uiState.update { it.copy(pinnedOnlineRegions = restored) }
        }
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
            if (current.mapSessionState.onlineStyleIdsByRegion.isEmpty()) {
                val cachedOnlineStyleIdsByRegion = withContext(Dispatchers.IO) {
                    mapSessionStore.loadSelectedOnlineStyleIdsByRegion()
                }
                if (cachedOnlineStyleIdsByRegion.isNotEmpty()) {
                    applyOnlineStyleIdsByRegion(cachedOnlineStyleIdsByRegion)
                }
            }
            if (current.rootNavRegion == null) {
                val cachedProviders = withContext(Dispatchers.IO) {
                    availableRegionsRepository.loadCachedRegions()
                }
                if (cachedProviders != null) {
                    applyAvailableRegionProviders(cachedProviders, pruneMissingPins = false)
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
        val refreshedRegionsResult = try {
            withContext(Dispatchers.IO) {
                availableRegionsRepository.refreshRegions()
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to load available regions", e)
            null
        }
        val nextOnlineStyleIdsByRegion = resolveOnlineStyleIdsByRegionAfterRegionsRefresh(
            currentStyleIdsByRegion = _uiState.value.mapSessionState.onlineStyleIdsByRegion,
            regionsChanged = refreshedRegionsResult?.changed == true,
        )
        if (nextOnlineStyleIdsByRegion != _uiState.value.mapSessionState.onlineStyleIdsByRegion) {
            persistOnlineStyleIdsByRegion(nextOnlineStyleIdsByRegion)
        }
        refreshedRegionsResult?.providers?.let {
            applyAvailableRegionProviders(
                it,
                pruneMissingPins = true
            )
        }
        val hasRegions =
            refreshedRegionsResult?.providers != null || _uiState.value.rootNavRegion != null
        _uiState.update {
            it.copy(
                baseMapStyles = styles,
                isLoadingInitial = false,
                isRefreshingRegions = false,
                error = when {
                    !hasRegions -> "Failed to load available regions"
                    styles.isEmpty() && stylesError != null -> stylesError.message
                    else -> null
                },
            )
        }
        reconcileEntitlementAccess()
    }

    private fun applyAvailableRegionProviders(
        providers: List<MapRegionProvider>,
        pruneMissingPins: Boolean,
    ) {
        val root = buildAvailableRegionsRoot(providers)
        val savedHistoryNames = savedStateHandle[KEY_REGION_HISTORY_NAMES] ?: emptyList<String>()
        val restoredHistoryNames = collapseProviderOnlyHistory(
            root.name,
            resolveRegionHistory(root, resolveRegionPathNames(root, savedHistoryNames))
        )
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
        val previousPins = _uiState.value.pinnedOnlineRegions
        // Cached region data can be old. Only permanently prune pins after a successful refresh.
        val validPins = if (pruneMissingPins) reconcileOnlineRegionPins(
            previousPins,
            providers
        ) else previousPins

        _uiState.update {
            it.copy(
                regionProviders = providers,
                rootNavRegion = root,
                regionHistoryNames = restoredHistoryNames,
                regionHistory = restoredHistory,
                pinnedOnlineRegions = validPins,
                selectedOnlineRegionRef = selectedOnlineRegionRef,
                error = null,
            )
        }
        if (previousPins != validPins) persistPinnedOnlineRegions(validPins)
        reconcileEntitlementAccess()
    }

    private fun persistPinnedOnlineRegions(pins: List<PinnedOnlineRegion>) {
        pinnedOnlineRegionsSaveJob?.cancel()
        pinnedOnlineRegionsSaveJob = viewModelScope.launch(Dispatchers.IO) {
            mapSessionStore.savePinnedOnlineRegions(pins)
        }
    }

    private fun updatePinnedOnlineRegions(pins: List<PinnedOnlineRegion>) {
        if (pins == _uiState.value.pinnedOnlineRegions) return
        _uiState.update { it.copy(pinnedOnlineRegions = pins) }
        persistPinnedOnlineRegions(pins)
    }

    fun togglePinnedOnlineRegion(pin: PinnedOnlineRegion) {
        val state = _uiState.value
        val resolved = resolveOnlineRegionPin(pin, state.regionProviders) ?: return
        if (!resolved.region.available) return
        updatePinnedOnlineRegions(toggleOnlineRegionPin(state.pinnedOnlineRegions, resolved.pin))
    }

    fun reorderPinnedOnlineRegions(fromIndex: Int, toIndex: Int) {
        val state = _uiState.value
        updatePinnedOnlineRegions(
            moveVisibleOnlineRegionPin(
                state.pinnedOnlineRegions, state.regionProviders, fromIndex, toIndex
            )
        )
    }

    fun unpinOnlineRegion(pin: PinnedOnlineRegion) {
        updatePinnedOnlineRegions(_uiState.value.pinnedOnlineRegions.filterNot {
            sameOnlineRegionPin(it, pin)
        })
    }

    /** Returns true only when a pinned leaf opens the map. Parents navigate the region browser. */
    fun onPinnedOnlineRegionClicked(pin: PinnedOnlineRegion): Boolean {
        val state = _uiState.value
        val resolved = resolveOnlineRegionPin(pin, state.regionProviders) ?: return false
        if (!canAccessRegion(resolved.region)) return false
        if (resolved.region.subRegions.isEmpty()) return onOnlineRegionClicked(resolved.region)
        val root = state.rootNavRegion ?: return false
        val provider = state.regionProviders.firstOrNull { it.id == pin.providerId } ?: return false
        val history = listOf(root.name, provider.name) + resolved.path.map { it.name }
        savedStateHandle[KEY_REGION_HISTORY_NAMES] = history
        _uiState.update {
            it.copy(
                regionHistoryNames = history,
                regionHistory = resolveRegionHistory(root, history)
            )
        }
        return false
    }

    fun onSelectedMainTabChange(tab: String) {
        val currentState = _uiState.value
        val nextMapReturnTab = resolveMapReturnTabForTopLevelSelection(
            currentTab = currentState.selectedMainMenuTab,
            selectedTab = tab,
            currentMapReturnTab = currentState.mapReturnTab,
        )
        savedStateHandle[KEY_SELECTED_MAIN_TAB] =
            if (tab == MAIN_MENU_TAB_MAP) nextMapReturnTab else tab
        savedStateHandle[KEY_MAP_RETURN_TAB] = nextMapReturnTab
        _uiState.update {
            it.copy(
                selectedMainMenuTab = tab,
                mapReturnTab = nextMapReturnTab,
            )
        }
    }

    fun onMapReturnTabChange(tab: String) {
        val currentState = _uiState.value
        val nextMapReturnTab = resolveRequestedMapReturnTab(
            requestedTab = tab,
            currentMapReturnTab = currentState.mapReturnTab,
        )
        savedStateHandle[KEY_MAP_RETURN_TAB] = nextMapReturnTab
        _uiState.update { it.copy(mapReturnTab = nextMapReturnTab) }
    }

    fun canAccessRegion(region: NavRegion): Boolean =
        EntitlementPolicy.canOpenRegion(region, _uiState.value.entitlements)

    fun isRegionLocked(region: NavRegion): Boolean =
        EntitlementPolicy.isRegionLocked(region, _uiState.value.entitlements)

    fun canAccessOfflineRegion(region: OfflineRegionItem): Boolean {
        val sourceRegionId = region.sourceRegionId ?: return true
        val sourceRegion = _uiState.value.rootNavRegion
            ?.let(::flattenRegions)
            ?.firstOrNull { it.id == sourceRegionId }
            ?: return true
        return canAccessRegion(sourceRegion)
    }

    fun canAccessLayerGroup(group: LayerGroup): Boolean =
        EntitlementPolicy.canAccess(group, _uiState.value.entitlements)

    fun onRootProviderRegionClicked(
        providerId: String,
        region: NavRegion,
    ): Boolean {
        if (!canAccessRegion(region)) {
            return false
        }
        val root = _uiState.value.rootNavRegion ?: return false
        val providerRegion = resolveProviderNode(root, providerId) ?: return false
        return when (resolveOnlineRegionClickAction(region)) {
            OnlineRegionClickAction.Ignore -> {
                if (!region.available) {
                    Log.d(
                        TAG,
                        "Ignoring unavailable region click: id=${region.id}, name=${region.name}",
                    )
                } else if (region.id.isBlank()) {
                    Log.w(TAG, "Ignoring leaf region without tile_id: name=${region.name}")
                }
                false
            }

            OnlineRegionClickAction.NavigateToSubRegion -> {
                val updated = listOf(root.name, providerRegion.name, region.name)
                savedStateHandle[KEY_REGION_HISTORY_NAMES] = updated
                _uiState.update {
                    it.copy(
                        regionHistoryNames = updated,
                        regionHistory = resolveRegionHistory(root, updated),
                    )
                }
                false
            }

            OnlineRegionClickAction.OpenLeafRegion -> {
                savedStateHandle[KEY_SELECTED_ONLINE_REGION_ID] = region.id
                savedStateHandle[KEY_SELECTED_OFFLINE_REGION_ID] = null
                _uiState.update {
                    it.copy(
                        selectedOnlineRegionRef = SelectedOnlineRegionRef(region.id),
                        selectedOfflineRegionRef = null,
                        regionNavigationNonce = it.regionNavigationNonce + 1,
                    )
                }
                true
            }
        }
    }

    fun onOnlineRegionClicked(region: NavRegion): Boolean {
        if (!canAccessRegion(region)) {
            return false
        }
        return when (resolveOnlineRegionClickAction(region)) {
            OnlineRegionClickAction.Ignore -> {
                if (!region.available) {
                    Log.d(
                        TAG,
                        "Ignoring unavailable region click: id=${region.id}, name=${region.name}",
                    )
                } else if (region.id.isBlank()) {
                    // Leaf regions without tile_id are browseable but not mappable.
                    Log.w(TAG, "Ignoring leaf region without tile_id: name=${region.name}")
                }
                false
            }

            OnlineRegionClickAction.NavigateToSubRegion -> {
                onNavigateToSubRegion(region)
                false
            }

            OnlineRegionClickAction.OpenLeafRegion -> {
                savedStateHandle[KEY_SELECTED_ONLINE_REGION_ID] = region.id
                savedStateHandle[KEY_SELECTED_OFFLINE_REGION_ID] = null
                _uiState.update {
                    it.copy(
                        selectedOnlineRegionRef = SelectedOnlineRegionRef(region.id),
                        selectedOfflineRegionRef = null,
                        regionNavigationNonce = it.regionNavigationNonce + 1,
                    )
                }
                true
            }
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
        if (!canAccessOfflineRegion(region)) {
            return
        }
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
        val root = _uiState.value.rootNavRegion
        val updated = root?.let {
            collapseProviderOnlyHistory(it.name, resolveRegionHistory(it, current.dropLast(1)))
        } ?: current.dropLast(1)
        val resolvedHistory = root?.let { resolveRegionHistory(it, updated) }.orEmpty()
        savedStateHandle[KEY_REGION_HISTORY_NAMES] = updated
        _uiState.update { it.copy(regionHistoryNames = updated, regionHistory = resolvedHistory) }
    }

    fun resolveCurrentRegion(): NavRegion? {
        val root = _uiState.value.rootNavRegion ?: return null
        val historyNames = _uiState.value.regionHistoryNames
        if (historyNames.size <= 1) return null
        val resolvedRegion = resolveRegionPath(root, historyNames)
        return resolvedRegion.takeUnless(::isProviderRegion)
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

    internal fun makePlanRegionResolver(): PlanRegionResolver {
        val state = _uiState.value
        val onlineRegions = state.rootNavRegion?.let(::flattenRegions).orEmpty()
        val exactRegionIds = linkedMapOf<String, String>()
        onlineRegions.forEach { region ->
            if (region.id.isNotBlank() && canAccessRegion(region)) {
                exactRegionIds[region.id] = region.id
            }
        }
        state.offlineRegions.forEach { region ->
            val sourceRegionId = region.sourceRegionId
            if (
                !sourceRegionId.isNullOrBlank() &&
                sourceRegionId !in exactRegionIds &&
                canAccessOfflineRegion(region)
            ) {
                exactRegionIds[sourceRegionId] = sourceRegionId
            }
        }
        val candidates = onlineRegions
            .filter { region ->
                region.subRegions.isEmpty() &&
                        region.id.isNotBlank() &&
                        region.available &&
                        canAccessRegion(region)
            }
            .mapNotNull { region ->
                region.bounds?.let { bounds ->
                    NavRegionBoundsCandidate(region.id, region.name, bounds)
                }
            }
        return PlanRegionResolver(
            exactRegionIds = exactRegionIds,
            candidates = candidates,
        )
    }

    internal fun resolvePlanOpenRegionId(
        storedRegionId: String,
        drawings: List<MapDrawing>,
    ): String? = makePlanRegionResolver().resolve(storedRegionId, drawings)

    internal fun canOpenRegionById(regionId: String): Boolean {
        return when (val target = resolveRegionOpenTarget(regionId, _uiState.value)) {
            null -> false
            is ResolvedRegionOpenTarget.Online -> canAccessRegion(target.region)
            is ResolvedRegionOpenTarget.Offline -> canAccessOfflineRegion(target.region)
        }
    }

    internal fun openRegionById(regionId: String): RegionOpenByIdResult {
        val currentState = _uiState.value
        return when (val target = resolveRegionOpenTarget(regionId, currentState)) {
            null -> RegionOpenByIdResult.Unresolved
            is ResolvedRegionOpenTarget.Online -> {
                if (!canAccessRegion(target.region)) {
                    return RegionOpenByIdResult.Unresolved
                }
                val changed =
                    currentState.selectedOnlineRegionRef?.regionId != target.region.id ||
                            currentState.regionHistoryNames != target.targetHistoryNames ||
                            currentState.selectedOfflineRegionRef != null
                val root = currentState.rootNavRegion
                    ?: return RegionOpenByIdResult.Unresolved
                val targetHistoryNames = collapseProviderOnlyHistory(
                    root.name,
                    resolveRegionHistory(root, target.targetHistoryNames)
                )
                savedStateHandle[KEY_REGION_HISTORY_NAMES] = targetHistoryNames
                savedStateHandle[KEY_SELECTED_ONLINE_REGION_ID] = target.region.id
                savedStateHandle[KEY_SELECTED_OFFLINE_REGION_ID] = null
                _uiState.update {
                    it.copy(
                        regionHistoryNames = targetHistoryNames,
                        regionHistory = resolveRegionHistory(root, targetHistoryNames),
                        selectedOnlineRegionRef = SelectedOnlineRegionRef(target.region.id),
                        selectedOfflineRegionRef = null,
                        regionNavigationNonce = if (changed) {
                            it.regionNavigationNonce + 1
                        } else {
                            it.regionNavigationNonce
                        },
                    )
                }
                RegionOpenByIdResult.Online(
                    region = target.region,
                    changed = changed,
                )
            }

            is ResolvedRegionOpenTarget.Offline -> {
                if (!canAccessOfflineRegion(target.region)) {
                    return RegionOpenByIdResult.Unresolved
                }
                val changed =
                    currentState.selectedOfflineRegionRef?.offlineRegionId !=
                            target.region.offlineRegion.id ||
                            currentState.selectedOnlineRegionRef != null
                savedStateHandle[KEY_SELECTED_OFFLINE_REGION_ID] =
                    target.region.offlineRegion.id
                savedStateHandle[KEY_SELECTED_ONLINE_REGION_ID] = null
                _uiState.update {
                    it.copy(
                        selectedOnlineRegionRef = null,
                        selectedOfflineRegionRef = SelectedOfflineRegionRef(
                            target.region.offlineRegion.id
                        ),
                        regionNavigationNonce = if (changed) {
                            it.regionNavigationNonce + 1
                        } else {
                            it.regionNavigationNonce
                        },
                    )
                }
                RegionOpenByIdResult.Offline(
                    region = target.region,
                    changed = changed,
                )
            }
        }
    }

    private fun resolveRegionOpenTarget(
        regionId: String,
        state: MapUiState,
    ): ResolvedRegionOpenTarget? {
        val root = state.rootNavRegion
        if (root != null) {
            val onlinePath = findRegionPathById(root, regionId)
            if (onlinePath != null) {
                val targetHistoryNames = if (onlinePath.size == 1) {
                    listOf(root.name)
                } else {
                    onlinePath.dropLast(1).map(NavRegion::name)
                }
                return ResolvedRegionOpenTarget.Online(
                    region = onlinePath.last(),
                    targetHistoryNames = targetHistoryNames,
                )
            }
        }

        return state.offlineRegions
            .firstOrNull { it.sourceRegionId == regionId }
            ?.let(ResolvedRegionOpenTarget::Offline)
    }

    private fun reconcileEntitlementAccess() {
        val state = _uiState.value
        // Never discard a restored map while cached entitlements are still loading.
        if (activeAuthenticatedUserId == null || state.isEntitlementsLoading) return
        val shouldClearOnline = resolveSelectedOnlineRegion()?.let(::canAccessRegion) == false
        val selectedOfflineRegion =
            state.selectedOfflineRegionRef?.offlineRegionId?.let { offlineRegionId ->
                state.offlineRegions.firstOrNull { it.offlineRegion.id == offlineRegionId }
            }
        val shouldClearOffline = selectedOfflineRegion?.let(::canAccessOfflineRegion) == false

        if (!shouldClearOnline && !shouldClearOffline) {
            return
        }

        savedStateHandle[KEY_SELECTED_ONLINE_REGION_ID] = null
        savedStateHandle[KEY_SELECTED_OFFLINE_REGION_ID] = null
        _uiState.update {
            it.copy(
                selectedOnlineRegionRef = null,
                selectedOfflineRegionRef = null,
                regionNavigationNonce = it.regionNavigationNonce + 1,
            )
        }
    }

    fun createOfflineRegion(
        region: RegionSelection,
        regionId: String,
        sourceRegionName: String,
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
            sourceRegionName = sourceRegionName,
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

    suspend fun renameOfflineRegion(region: OfflineRegionItem, requestedName: String) {
        offlineRepository.renameRegion(region, requestedName)
    }

    fun updateMapSession(transform: (MapSessionState) -> MapSessionState) {
        _uiState.update { state ->
            val updatedSession = transform(state.mapSessionState)
            persistMapSession(updatedSession)
            state.copy(mapSessionState = updatedSession)
        }
    }

    fun setLastMapOpenKey(mapOpenKey: String?) {
        updateMapSession { session ->
            session.copy(lastMapOpenKey = mapOpenKey)
        }
    }

    fun getSavedCameraForMap(mapOpenKey: String?): SavedMapCamera? =
        mapOpenKey?.let { _uiState.value.mapSessionState.savedCamerasByMapKey[it] }

    fun updateCameraForMap(
        mapOpenKey: String,
        camera: SavedMapCamera,
    ) {
        updateMapSession { session ->
            session.copy(
                cameraLat = camera.latitude,
                cameraLng = camera.longitude,
                cameraZoom = camera.zoom,
                cameraBearing = camera.bearing,
                cameraTilt = camera.tilt,
                lastMapOpenKey = mapOpenKey,
                savedCamerasByMapKey = session.savedCamerasByMapKey + (mapOpenKey to camera),
            )
        }
    }

    fun getLayerOverridesForKey(layerOverrideKey: String?): Map<String, LayerGroupOverride> =
        layerOverrideKey?.let { _uiState.value.mapSessionState.savedLayerOverridesByKey[it] }
            .orEmpty()

    fun getAllowLayeringForKey(layerOverrideKey: String?): Boolean =
        layerOverrideKey?.let { _uiState.value.mapSessionState.savedAllowLayeringByKey[it] }
            ?: false

    fun updateLayerGroupOverride(
        layerOverrideKey: String,
        groupId: String,
        visible: Boolean? = null,
        opacity: Float? = null,
    ) {
        updateMapSession { session ->
            val existingOverrides = session.savedLayerOverridesByKey[layerOverrideKey].orEmpty()
            val currentOverride = existingOverrides[groupId] ?: LayerGroupOverride()
            val updatedOverride = currentOverride.copy(
                visible = visible ?: currentOverride.visible,
                opacity = opacity ?: currentOverride.opacity,
            )
            session.copy(
                savedLayerOverridesByKey = session.savedLayerOverridesByKey + (
                        layerOverrideKey to (existingOverrides + (groupId to updatedOverride))
                        )
            )
        }
    }

    fun updateAllowLayering(
        layerOverrideKey: String,
        allowLayering: Boolean,
    ) {
        updateMapSession { session ->
            session.copy(
                savedAllowLayeringByKey = session.savedAllowLayeringByKey + (
                        layerOverrideKey to allowLayering
                        )
            )
        }
    }

    fun getOnlineStyleIdForRegion(regionId: String?): String? =
        regionId?.let { _uiState.value.mapSessionState.onlineStyleIdsByRegion[it] }

    fun setOnlineStyleId(regionId: String?, styleId: String?) {
        if (regionId.isNullOrBlank()) return
        applyOnlineStyleId(regionId, styleId)
        persistOnlineStyleIdsByRegion(_uiState.value.mapSessionState.onlineStyleIdsByRegion)
    }

    private fun persistOnlineStyleIdsByRegion(styleIdsByRegion: Map<String, String>) {
        applyOnlineStyleIdsByRegion(styleIdsByRegion)
        viewModelScope.launch(Dispatchers.IO) {
            mapSessionStore.saveSelectedOnlineStyleIdsByRegion(styleIdsByRegion)
        }
    }

    private fun applyOnlineStyleId(regionId: String, styleId: String?) {
        val currentStyleIdsByRegion = _uiState.value.mapSessionState.onlineStyleIdsByRegion
        val nextStyleIdsByRegion = if (styleId.isNullOrBlank()) {
            currentStyleIdsByRegion - regionId
        } else {
            currentStyleIdsByRegion + (regionId to styleId)
        }
        applyOnlineStyleIdsByRegion(nextStyleIdsByRegion)
    }

    private fun applyOnlineStyleIdsByRegion(styleIdsByRegion: Map<String, String>) {
        savedStateHandle[KEY_ONLINE_STYLE_IDS_BY_REGION_JSON] =
            encodeSelectedOnlineStyleIdsByRegion(styleIdsByRegion)
        _uiState.update {
            it.copy(
                mapSessionState = it.mapSessionState.copy(
                    onlineStyleIdsByRegion = styleIdsByRegion
                )
            )
        }
    }

    private fun persistMapSession(session: MapSessionState) {
        savedStateHandle[KEY_CAMERA_LAT] = session.cameraLat
        savedStateHandle[KEY_CAMERA_LNG] = session.cameraLng
        savedStateHandle[KEY_CAMERA_ZOOM] = session.cameraZoom
        savedStateHandle[KEY_CAMERA_BEARING] = session.cameraBearing
        savedStateHandle[KEY_CAMERA_TILT] = session.cameraTilt
        savedStateHandle[KEY_ACTIVITY_STATE] = session.activityState
        savedStateHandle[KEY_IS_DRAWING_CANVAS_VISIBLE] = session.isDrawingCanvasVisible
        savedStateHandle[KEY_LAST_MAP_OPEN_KEY] = session.lastMapOpenKey
        savedStateHandle[KEY_SAVED_CAMERAS_JSON] =
            encodeSavedCameras(session.savedCamerasByMapKey)
        savedStateHandle[KEY_LAYER_OVERRIDES_JSON] =
            encodeLayerOverridesByKey(session.savedLayerOverridesByKey)
        savedStateHandle[KEY_ALLOW_LAYERING_JSON] =
            encodeAllowLayeringByKey(session.savedAllowLayeringByKey)
    }

    fun getHttpClient(): OkHttpClient = httpClient

    fun onServerBaseUrlChanged() {
        serverConnectionMonitor.updateTrackedServerBaseUrl(getCurrentServerBaseUrl())
        SupabaseClientProvider.reset()
    }

    private fun buildHttpClient(): OkHttpClient {
        return OkHttpClient.Builder()
            .addInterceptor(SupabaseSessionInterceptor())
            .addInterceptor(ServerConnectionTrackingInterceptor(serverConnectionMonitor))
            .authenticator(SupabaseRefreshAuthenticator())
            .build()
    }

    companion object {
        private const val TAG = "MapViewModel"
        private const val KEY_MAP_SESSION_USER_ID = "map_session_user_id"
        private const val KEY_SELECTED_MAIN_TAB = "selected_main_tab"
        private const val KEY_MAP_RETURN_TAB = "map_return_tab"
        private const val KEY_REGION_HISTORY_NAMES = "region_history_names"
        private const val KEY_SELECTED_ONLINE_REGION_ID = "selected_online_region_id"
        private const val KEY_SELECTED_OFFLINE_REGION_ID = "selected_offline_region_id"
        private const val KEY_ONLINE_STYLE_IDS_BY_REGION_JSON = "online_style_ids_by_region_json"
        private const val KEY_CAMERA_LAT = "camera_lat"
        private const val KEY_CAMERA_LNG = "camera_lng"
        private const val KEY_CAMERA_ZOOM = "camera_zoom"
        private const val KEY_CAMERA_BEARING = "camera_bearing"
        private const val KEY_CAMERA_TILT = "camera_tilt"
        private const val KEY_ACTIVITY_STATE = "activity_state"
        private const val KEY_IS_DRAWING_CANVAS_VISIBLE = "is_drawing_canvas_visible"
        private const val KEY_LAST_MAP_OPEN_KEY = "last_map_open_key"
        private const val KEY_SAVED_CAMERAS_JSON = "saved_cameras_json"
        private const val KEY_LAYER_OVERRIDES_JSON = "layer_overrides_json"
        private const val KEY_ALLOW_LAYERING_JSON = "allow_layering_json"
        internal fun encodeSavedCameras(savedCamerasByMapKey: Map<String, SavedMapCamera>): String {
            val jsonObject = JSONObject()
            savedCamerasByMapKey.forEach { (mapKey, camera) ->
                jsonObject.put(
                    mapKey,
                    JSONObject().apply {
                        put("latitude", camera.latitude)
                        put("longitude", camera.longitude)
                        put("zoom", camera.zoom)
                        put("bearing", camera.bearing)
                        put("tilt", camera.tilt)
                    }
                )
            }
            return jsonObject.toString()
        }

        internal fun decodeSavedCameras(savedCamerasJson: String?): Map<String, SavedMapCamera> {
            if (savedCamerasJson.isNullOrBlank()) return emptyMap()

            val decoded = mutableMapOf<String, SavedMapCamera>()
            val jsonObject =
                runCatching { JSONObject(savedCamerasJson) }.getOrNull() ?: return emptyMap()
            jsonObject.keys().forEach { mapKey ->
                val cameraJson = jsonObject.optJSONObject(mapKey) ?: return@forEach
                decoded[mapKey] = SavedMapCamera(
                    latitude = cameraJson.optDouble("latitude"),
                    longitude = cameraJson.optDouble("longitude"),
                    zoom = cameraJson.optDouble("zoom"),
                    bearing = cameraJson.optDouble("bearing"),
                    tilt = cameraJson.optDouble("tilt"),
                )
            }
            return decoded
        }

        internal fun encodeSelectedOnlineStyleIdsByRegion(styleIdsByRegion: Map<String, String>): String =
            MapSessionStore.encodeSelectedOnlineStyleIdsByRegion(styleIdsByRegion)

        internal fun decodeSelectedOnlineStyleIdsByRegion(rawJson: String?): Map<String, String> =
            MapSessionStore.decodeSelectedOnlineStyleIdsByRegion(rawJson)

        internal fun resolveOnlineStyleIdsByRegionAfterRegionsRefresh(
            currentStyleIdsByRegion: Map<String, String>,
            regionsChanged: Boolean,
        ): Map<String, String> = if (regionsChanged) {
            emptyMap()
        } else {
            currentStyleIdsByRegion
        }

        internal fun encodeLayerOverridesByKey(
            layerOverridesByKey: Map<String, Map<String, LayerGroupOverride>>,
        ): String {
            val rootJson = JSONObject()
            layerOverridesByKey.forEach { (overrideKey, overrides) ->
                val overridesJson = JSONObject()
                overrides.forEach { (groupId, override) ->
                    overridesJson.put(
                        groupId,
                        JSONObject().apply {
                            if (override.visible != null) put("visible", override.visible)
                            if (override.opacity != null) put(
                                "opacity",
                                override.opacity.toDouble()
                            )
                        }
                    )
                }
                rootJson.put(overrideKey, overridesJson)
            }
            return rootJson.toString()
        }

        internal fun decodeLayerOverridesByKey(
            layerOverridesJson: String?,
        ): Map<String, Map<String, LayerGroupOverride>> {
            if (layerOverridesJson.isNullOrBlank()) return emptyMap()

            val decoded = mutableMapOf<String, Map<String, LayerGroupOverride>>()
            val rootJson =
                runCatching { JSONObject(layerOverridesJson) }.getOrNull() ?: return emptyMap()
            rootJson.keys().forEach { overrideKey ->
                val overridesJson = rootJson.optJSONObject(overrideKey) ?: return@forEach
                val groupOverrides = mutableMapOf<String, LayerGroupOverride>()
                overridesJson.keys().forEach { groupId ->
                    val overrideJson = overridesJson.optJSONObject(groupId) ?: return@forEach
                    groupOverrides[groupId] = LayerGroupOverride(
                        visible = if (overrideJson.has("visible")) overrideJson.optBoolean("visible") else null,
                        opacity = if (overrideJson.has("opacity")) overrideJson.optDouble("opacity")
                            .toFloat() else null,
                    )
                }
                decoded[overrideKey] = groupOverrides
            }
            return decoded
        }

        internal fun encodeAllowLayeringByKey(
            allowLayeringByKey: Map<String, Boolean>,
        ): String {
            val rootJson = JSONObject()
            allowLayeringByKey.forEach { (overrideKey, allowLayering) ->
                rootJson.put(overrideKey, allowLayering)
            }
            return rootJson.toString()
        }

        internal fun decodeAllowLayeringByKey(
            allowLayeringJson: String?,
        ): Map<String, Boolean> {
            if (allowLayeringJson.isNullOrBlank()) return emptyMap()

            val decoded = mutableMapOf<String, Boolean>()
            val rootJson =
                runCatching { JSONObject(allowLayeringJson) }.getOrNull() ?: return emptyMap()
            rootJson.keys().forEach { overrideKey ->
                decoded[overrideKey] = rootJson.optBoolean(overrideKey)
            }
            return decoded
        }

        private fun fetchBaseMapStylesJson(httpClient: OkHttpClient): String {
            val stylesRequest = Request.Builder().url(getBaseStylesURL()).build()
            return httpClient.newCall(stylesRequest).execute().use { response ->
                if (!response.isSuccessful) {
                    throw Exception("Failed to fetch base map styles: ${response.code}")
                }
                response.body.string()
            }
        }

        private fun fetchAvailableRegionsJson(httpClient: OkHttpClient): String {
            val regionsRequest = Request.Builder().url(getAvailableRegionsURL()).build()
            return httpClient.newCall(regionsRequest).execute().use { response ->
                if (!response.isSuccessful) {
                    throw Exception("Failed to fetch available_regions: ${response.code}")
                }
                response.body.string()
            }
        }
    }
}
