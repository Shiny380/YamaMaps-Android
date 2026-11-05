package com.dmcdev.yama

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.util.Log
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.zIndex
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.dmcdev.yama.announcements.AnnouncementCoordinator
import com.dmcdev.yama.announcements.AnnouncementHistoryScreen
import com.dmcdev.yama.announcements.AnnouncementSheet
import com.dmcdev.yama.auth.AuthSessionHealth
import com.dmcdev.yama.auth.SupabaseClientProvider
import com.dmcdev.yama.auth.User
import com.dmcdev.yama.auth.didRecoverSession
import com.dmcdev.yama.cloud.PendingTransientMapOpenRequest
import com.dmcdev.yama.cloud.TransientMapOpenTarget
import com.dmcdev.yama.community.CommunityRoute
import com.dmcdev.yama.community.CommunityViewModel
import com.dmcdev.yama.draw.CanvasRepository
import com.dmcdev.yama.draw.CanvasSaveDialog
import com.dmcdev.yama.draw.SavedCanvas
import com.dmcdev.yama.draw.SavedCanvasCloudSyncStatus
import com.dmcdev.yama.draw.cloud.CanvasPublishController
import com.dmcdev.yama.draw.cloud.GeoJsonCloudApi
import com.dmcdev.yama.draw.cloud.GeoJsonCloudException
import com.dmcdev.yama.draw.cloud.GeoJsonCloudSummaryStore
import com.dmcdev.yama.draw.cloud.GeoJsonSharingCloudDataSource
import com.dmcdev.yama.draw.cloud.GeoJsonSharingProFeature
import com.dmcdev.yama.draw.cloud.GeoJsonSyncCoordinator
import com.dmcdev.yama.draw.cloud.PendingGeoJsonShareLink
import com.dmcdev.yama.draw.cloud.PublishedGeoJsonApi
import com.dmcdev.yama.draw.resolveCanvasIdForSave
import com.dmcdev.yama.draw.resolveCanvasSaveMode
import com.dmcdev.yama.feedback.submitFeedback
import com.dmcdev.yama.files.ExternalFileOpenKind
import com.dmcdev.yama.files.ExternalFileOpenRequest
import com.dmcdev.yama.files.PendingExternalFileOpenGateAction
import com.dmcdev.yama.files.PendingExternalFileOpenState
import com.dmcdev.yama.files.advancePendingExternalFileOpenGate
import com.dmcdev.yama.files.clearPendingExternalFileOpenRequest
import com.dmcdev.yama.files.confirmPendingExternalFileOpenRequest
import com.dmcdev.yama.files.consumeConfirmedExternalFileOpenRequest
import com.dmcdev.yama.files.enqueuePendingExternalFileOpenRequest
import com.dmcdev.yama.library.LibraryCanvasRow
import com.dmcdev.yama.library.LibraryMapOpenTarget
import com.dmcdev.yama.library.LibraryRecordingRow
import com.dmcdev.yama.library.LibraryRoute
import com.dmcdev.yama.library.LibraryTab
import com.dmcdev.yama.library.LibraryViewModel
import com.dmcdev.yama.library.PendingLibraryMapOpenRequest
import com.dmcdev.yama.library.resolveLibraryTab
import com.dmcdev.yama.map.featureTypel.ActionDockPosition
import com.dmcdev.yama.map.featureTypel.Destination
import com.dmcdev.yama.map.featureTypel.MapUiPreferences
import com.dmcdev.yama.map.featureTypel.MapUiPreferencesSaver
import com.dmcdev.yama.map.screen.MapScreen
import com.dmcdev.yama.map.screen.hasUnsavedCanvasChanges
import com.dmcdev.yama.map.screen.resolveCanvasCloseDialogPrefillName
import com.dmcdev.yama.map.screen.resolveCanvasCloseSaveDecision
import com.dmcdev.yama.offline.NavRegion
import com.dmcdev.yama.offline.OfflineRegionItem
import com.dmcdev.yama.offline.PinnedOnlineRegion
import com.dmcdev.yama.offline.resolveOnlineRegionPin
import com.dmcdev.yama.profile.DataStoreProfileCacheStore
import com.dmcdev.yama.profile.LocalProfileDataRepository
import com.dmcdev.yama.profile.ProfileRepository
import com.dmcdev.yama.profile.ProfileRoute
import com.dmcdev.yama.profile.ProfileViewModel
import com.dmcdev.yama.profile.SupabaseProfileRemoteDataSource
import com.dmcdev.yama.record.RouteGpxRepository
import com.dmcdev.yama.record.cloud.ActivityCloudApi
import com.dmcdev.yama.record.cloud.ActivityCloudStateStore
import com.dmcdev.yama.record.cloud.ActivityCloudSummaryStore
import com.dmcdev.yama.record.cloud.ActivityCloudSyncCoordinator
import com.dmcdev.yama.record.cloud.ActivityEntitlementApi
import com.dmcdev.yama.record.cloud.ActivitySyncPreferencesStore
import com.dmcdev.yama.settings.SettingsScreen
import com.dmcdev.yama.subscriptions.AndroidGoogleSubscriptionManagementLauncher
import com.dmcdev.yama.subscriptions.GoogleSubscriptionManagementResult
import com.dmcdev.yama.subscriptions.ProFeaturePrompt
import com.dmcdev.yama.subscriptions.ProFeaturePromptSheet
import com.dmcdev.yama.subscriptions.UserEntitlements
import com.dmcdev.yama.subscriptions.subscriptionStatusLabel
import com.dmcdev.yama.tutorial.DataStoreTutorialProgressStore
import com.dmcdev.yama.tutorial.MapTutorials
import com.dmcdev.yama.tutorial.TutorialBlockingPresentations
import com.dmcdev.yama.tutorial.TutorialCoordinator
import com.dmcdev.yama.tutorial.TutorialOverlayHost
import com.dmcdev.yama.tutorial.TutorialPresentationDecision
import com.dmcdev.yama.tutorial.TutorialRoute
import com.dmcdev.yama.tutorial.TutorialTargetId
import com.dmcdev.yama.tutorial.tutorialTarget
import com.dmcdev.yama.ui.theme.ActiveColorPreset
import com.dmcdev.yama.ui.theme.AppDarkGray
import com.dmcdev.yama.ui.theme.MaplibreComposeTheme
import com.dmcdev.yama.utils.MapUiPreferencesStore
import com.dmcdev.yama.utils.getCurrentServerBaseUrl
import com.dmcdev.yama.utils.resetDebugServerBaseUrlOverride
import com.dmcdev.yama.utils.setDebugServerBaseUrlOverride
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

private data class PendingCanvasNavigation(
    val currentRegionId: String,
    val currentSavedCanvases: List<SavedCanvas>,
    val continueNavigation: () -> Unit,
)

internal fun shouldLeaveMapWithoutRegion(
    mapRouteActive: Boolean,
    onlineRegionSelected: Boolean,
    offlineRegionSelected: Boolean,
): Boolean = mapRouteActive && !onlineRegionSelected && !offlineRegionSelected

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MainScreen(
    user: User,
    mapViewModel: MapViewModel,
    sessionHealth: AuthSessionHealth,
    onSignOut: () -> Unit,
    pendingExternalFileOpenRequest: ExternalFileOpenRequest? = null,
    pendingGeoJsonShareLink: PendingGeoJsonShareLink? = null,
    onGeoJsonShareLinkConsumed: (PendingGeoJsonShareLink) -> Unit = {},
) {
    val context = LocalContext.current
    val hapticFeedback = LocalHapticFeedback.current
    val applicationContext = context.applicationContext
    val coroutineScope = rememberCoroutineScope()
    val lifecycleOwner = LocalLifecycleOwner.current
    val announcementCoordinator = remember(applicationContext, user.id) {
        AnnouncementCoordinator(applicationContext, user.id)
    }
    LaunchedEffect(user.id) {
        // Discover announcements once on app-shell launch/sign-in.
        // Subsequent auth-health transitions do not trigger another fetch.
        // Cached content is available even when the existing session is degraded.
        try {
            announcementCoordinator.loadCached()
            if (sessionHealth == AuthSessionHealth.Healthy) {
                announcementCoordinator.refresh()
            }
        } catch (error: Exception) {
            Log.w("Announcements", "Unable to load local announcement state", error)
        }
    }
    var mapUiPreferences by rememberSaveable(stateSaver = MapUiPreferencesSaver) {
        mutableStateOf(MapUiPreferences())
    }
    var currentServerBaseUrl by rememberSaveable {
        mutableStateOf(getCurrentServerBaseUrl())
    }
    val canvasRepository = remember(context.applicationContext) {
        CanvasRepository(context.applicationContext)
    }
    val routeGpxRepository = remember(context.applicationContext) {
        RouteGpxRepository(context.applicationContext)
    }
    val geoJsonCloudApi = remember(mapViewModel) {
        GeoJsonCloudApi(mapViewModel.getHttpClient())
    }
    val geoJsonSyncCoordinator = remember(applicationContext, mapViewModel) {
        GeoJsonSyncCoordinator(
            canvasRepository = canvasRepository,
            cloudApi = geoJsonCloudApi,
            drawingCanvasSession = mapViewModel.drawingCanvasSession,
            summaryStore = GeoJsonCloudSummaryStore(applicationContext),
        )
    }
    val activityCloudSyncCoordinator = remember(applicationContext, mapViewModel) {
        ActivityCloudSyncCoordinator(
            routeRepository = routeGpxRepository,
            stateStore = ActivityCloudStateStore(applicationContext),
            cloudApi = ActivityCloudApi(mapViewModel.getHttpClient()),
            entitlementApi = ActivityEntitlementApi(mapViewModel.getHttpClient()),
            summaryStore = ActivityCloudSummaryStore(applicationContext),
            automaticSyncEnabled = {
                ActivitySyncPreferencesStore.isAutomaticSyncEnabled(applicationContext)
            },
        )
    }
    val publishedGeoJsonApi = remember(mapViewModel) {
        PublishedGeoJsonApi(mapViewModel.getHttpClient())
    }
    val communityViewModel: CommunityViewModel = androidx.lifecycle.viewmodel.compose.viewModel(
        factory = CommunityViewModel.factory(
            publishedGeoJsonApi = publishedGeoJsonApi,
            canvasRepository = canvasRepository,
        ),
    )
    val canvasPublishController = remember(applicationContext, mapViewModel) {
        CanvasPublishController(
            canvasStore = canvasRepository,
            publishApi = geoJsonCloudApi,
        )
    }
    val libraryViewModel: LibraryViewModel = androidx.lifecycle.viewmodel.compose.viewModel(
        factory = LibraryViewModel.factory(
            canvasRepository = canvasRepository,
            routeGpxRepository = routeGpxRepository,
            geoJsonSyncCoordinator = geoJsonSyncCoordinator,
            activityCloudSyncCoordinator = activityCloudSyncCoordinator,
        ),
    )
    val profileRepository = remember(applicationContext) {
        ProfileRepository(
            remote = SupabaseProfileRemoteDataSource(
                SupabaseClientProvider.requireClient(),
            ),
            cache = DataStoreProfileCacheStore(applicationContext),
        )
    }
    val profileViewModel: ProfileViewModel = androidx.lifecycle.viewmodel.compose.viewModel(
        factory = ProfileViewModel.factory(profileRepository),
    )
    val uiState by mapViewModel.uiState.collectAsState()
    val navController = rememberNavController()
    val startDestination = Destination.MAIN_MENU

    LaunchedEffect(user.id) {
        mapViewModel.onAuthenticatedUserChanged(user.id)
        activityCloudSyncCoordinator.syncAutomaticPending(user.id)
    }
    var previousSessionHealth by remember(user.id) { mutableStateOf(sessionHealth) }
    LaunchedEffect(sessionHealth) {
        if (didRecoverSession(previousSessionHealth, sessionHealth)) {
            mapViewModel.onSessionRecovered()
        }
        previousSessionHealth = sessionHealth
    }

    LaunchedEffect(context) {
        MapUiPreferencesStore.preferencesFlow(context).collect { persistedPreferences ->
            mapUiPreferences = persistedPreferences
        }
    }

    LaunchedEffect(Unit) {
        mapViewModel.loadServerDataIfNeeded()
    }

    DisposableEffect(lifecycleOwner, mapViewModel) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> {
                    mapViewModel.onAppForegrounded()
                    coroutineScope.launch { activityCloudSyncCoordinator.refreshOnForeground(user.id) }
                }

                Lifecycle.Event.ON_STOP -> mapViewModel.onAppBackgrounded()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    val currentBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = currentBackStackEntry?.destination?.route
    val isMapRouteActive = currentRoute == Destination.MAP.route

    val currentRegion = mapViewModel.resolveCurrentRegion()
    val selectedOnlineRegion = mapViewModel.resolveSelectedOnlineRegion()
    val selectedOfflineRegion = mapViewModel.resolveSelectedOfflineRegion()

    var pendingExternalFileOpenState by remember { mutableStateOf(PendingExternalFileOpenState()) }
    var confirmedExternalFileOpenRequestState by remember {
        mutableStateOf<ExternalFileOpenRequest?>(null)
    }
    var nextLibraryRequestToken by remember { mutableIntStateOf(1) }
    var pendingLibraryMapOpenRequest by remember {
        mutableStateOf<PendingLibraryMapOpenRequest?>(null)
    }
    var pendingTransientMapOpenRequest by remember {
        mutableStateOf<PendingTransientMapOpenRequest?>(null)
    }

    var pendingCanvasNavigation by remember {
        mutableStateOf<PendingCanvasNavigation?>(null)
    }
    var selectedLibraryTabKey by rememberSaveable {
        mutableStateOf(LibraryTab.Canvases.name)
    }
    var selectedRegionsTabKey by rememberSaveable {
        mutableStateOf(RegionsTab.Online.name)
    }
    var showLibraryCanvasCloseDialog by remember { mutableStateOf(false) }
    var showLibraryCanvasSaveDialog by remember { mutableStateOf(false) }
    var mapTutorialAvailableTargetIds by remember {
        mutableStateOf<Set<TutorialTargetId>>(emptySet())
    }
    var mainMenuTutorialAvailableTargetIds by remember {
        mutableStateOf<Set<TutorialTargetId>>(emptySet())
    }
    val tutorialAvailableTargetIds =
        if (isMapRouteActive) mapTutorialAvailableTargetIds else mainMenuTutorialAvailableTargetIds
    val tutorialCoordinator = remember(user.id, applicationContext) {
        TutorialCoordinator(DataStoreTutorialProgressStore(applicationContext))
    }
    var proFeaturePrompt by remember { mutableStateOf<ProFeaturePrompt?>(null) }
    var libraryCanvasSaveName by rememberSaveable { mutableStateOf("") }
    val selectedLibraryTab = resolveLibraryTab(selectedLibraryTabKey)
    val selectedRegionsTab = resolveRegionsTab(selectedRegionsTabKey)

    LaunchedEffect(user.id) {
        mapTutorialAvailableTargetIds = emptySet()
        mainMenuTutorialAvailableTargetIds = emptySet()
        tutorialCoordinator.dismiss()
    }

    LaunchedEffect(pendingExternalFileOpenRequest?.requestToken) {
        pendingExternalFileOpenState = enqueuePendingExternalFileOpenRequest(
            state = pendingExternalFileOpenState,
            request = pendingExternalFileOpenRequest,
        )
    }

    LaunchedEffect(
        pendingExternalFileOpenState.pendingRequest?.requestToken,
        user.id,
        uiState.rootNavRegion?.id,
    ) {
        val gateResult = advancePendingExternalFileOpenGate(
            state = pendingExternalFileOpenState,
            userId = user.id,
            hasReadyRootRegion = uiState.rootNavRegion != null,
        )
        pendingExternalFileOpenState = gateResult.state
        if (gateResult.action == PendingExternalFileOpenGateAction.REJECT_SIGN_IN_REQUIRED) {
            val request = gateResult.state.pendingRequest ?: pendingExternalFileOpenRequest
            Toast.makeText(
                context,
                "Sign in required to open ${request?.displayName ?: request?.kind?.displayLabel() ?: "file"} file.",
                Toast.LENGTH_SHORT,
            ).show()
        }
    }

    fun navigateToMap(returnTab: String? = null) {
        if (returnTab != null) {
            mapViewModel.onMapReturnTabChange(returnTab)
        }
        mapViewModel.onSelectedMainTabChange(MAIN_MENU_TAB_MAP)
        if (currentRoute != Destination.MAP.route) {
            navController.navigate(Destination.MAP.route) {
                launchSingleTop = true
            }
        }
    }

    fun navigateBackFromMap() {
        mapViewModel.onSelectedMainTabChange(uiState.mapReturnTab)
        navController.navigate(Destination.MAIN_MENU.route) {
            popUpTo(Destination.MAP.route) { inclusive = true }
            launchSingleTop = true
        }
    }

    // NavController may restore the Map destination after Android kills the process.
    // A missing selection must never trap the user on an empty map.
    LaunchedEffect(
        isMapRouteActive,
        uiState.selectedOnlineRegionRef,
        uiState.selectedOfflineRegionRef,
    ) {
        if (shouldLeaveMapWithoutRegion(
                isMapRouteActive,
                uiState.selectedOnlineRegionRef != null,
                uiState.selectedOfflineRegionRef != null,
            )
        ) {
            navigateBackFromMap()
        }
    }

    fun dismissPendingExternalFileOpenRequest() {
        pendingExternalFileOpenState =
            clearPendingExternalFileOpenRequest(pendingExternalFileOpenState)
    }

    fun acceptPendingExternalFileOpenRequest() {
        val confirmResult = confirmPendingExternalFileOpenRequest(pendingExternalFileOpenState)
        pendingExternalFileOpenState = confirmResult.state
        confirmedExternalFileOpenRequestState = confirmResult.confirmedRequest
        if (confirmResult.confirmedRequest == null) return
        navigateToMap()
    }

    fun showLibraryRegionUnavailableToast() {
        Toast.makeText(
            context,
            "Region for library item not available in app.",
            Toast.LENGTH_SHORT,
        ).show()
    }

    fun consumePendingLibraryMapOpenRequest(requestToken: Int) {
        if (pendingLibraryMapOpenRequest?.requestToken == requestToken) {
            pendingLibraryMapOpenRequest = null
        }
    }

    fun consumePendingTransientMapOpenRequest(requestToken: Int) {
        if (pendingTransientMapOpenRequest?.requestToken == requestToken) {
            pendingTransientMapOpenRequest = null
        }
    }

    fun navigateToMapForLibraryRequest(
        request: PendingLibraryMapOpenRequest,
        openRegionImmediately: Boolean,
    ) {
        if (openRegionImmediately && !mapViewModel.canOpenRegionById(request.regionId)) {
            showLibraryRegionUnavailableToast()
            return
        }
        if (openRegionImmediately) {
            val openResult = mapViewModel.openRegionById(request.regionId)
            if (openResult == RegionOpenByIdResult.Unresolved) {
                showLibraryRegionUnavailableToast()
                return
            }
        }
        pendingLibraryMapOpenRequest = request
        navigateToMap(returnTab = MAIN_MENU_TAB_LIBRARY)
    }

    fun requestOpenSavedCanvas(canvas: SavedCanvas) {
        val requestToken = nextLibraryRequestToken
        nextLibraryRequestToken += 1
        coroutineScope.launch {
            val canvasToOpen =
                if (canvas.cloud.syncStatus == SavedCanvasCloudSyncStatus.OUT_OF_DATE) {
                    val updated = runCatching {
                        withContext(Dispatchers.IO) {
                            geoJsonSyncCoordinator.applyAvailableUpdate(
                                userId = user.id,
                                regionId = canvas.regionId,
                                canvasId = canvas.id,
                            )
                        }
                    }.getOrElse {
                        Toast.makeText(
                            context,
                            "Couldn't update this plan. Check your connection and try again.",
                            Toast.LENGTH_LONG,
                        ).show()
                        libraryViewModel.refreshLibrary()
                        return@launch
                    }

                    if (updated == null) {
                        Toast.makeText(
                            context,
                            "Couldn't update this plan.",
                            Toast.LENGTH_LONG,
                        ).show()
                        libraryViewModel.refreshLibrary()
                        return@launch
                    }

                    libraryViewModel.refreshLibrary()
                    if (updated.cloud.syncStatus != SavedCanvasCloudSyncStatus.CLEAN) {
                        val message =
                            if (updated.cloud.syncStatus == SavedCanvasCloudSyncStatus.CONFLICT) {
                                "This plan changed locally and in the cloud. Resolve the conflict before opening."
                            } else {
                                "Couldn't update this plan. Review its sync status and try again."
                            }
                        Toast.makeText(context, message, Toast.LENGTH_LONG).show()
                        return@launch
                    }
                    updated
                } else {
                    canvas
                }

            val targetRegionId = mapViewModel.resolvePlanOpenRegionId(
                storedRegionId = canvasToOpen.regionId,
                drawings = canvasToOpen.drawings,
            ) ?: run {
                showLibraryRegionUnavailableToast()
                return@launch
            }
            val request = PendingLibraryMapOpenRequest(
                requestToken = requestToken,
                regionId = targetRegionId,
                target = LibraryMapOpenTarget.Canvas(canvasToOpen),
            )
            val currentRegionId = mapViewModel.drawingCanvasSession.loadedCanvasRegionId
            val currentSavedCanvases = if (currentRegionId != null) {
                withContext(Dispatchers.IO) {
                    canvasRepository.loadCanvases(
                        userId = user.id,
                        regionId = currentRegionId,
                    )
                }
            } else {
                emptyList()
            }
            val shouldGateRegionChange =
                currentRegionId != null &&
                        currentRegionId != targetRegionId &&
                        hasUnsavedCanvasChanges(
                            drawingCanvasSession = mapViewModel.drawingCanvasSession,
                        )
            if (shouldGateRegionChange) {
                pendingCanvasNavigation = PendingCanvasNavigation(
                    currentRegionId = currentRegionId,
                    currentSavedCanvases = currentSavedCanvases,
                    continueNavigation = {
                        navigateToMapForLibraryRequest(
                            request = request,
                            openRegionImmediately = true,
                        )
                    },
                )
                libraryCanvasSaveName = resolveCanvasCloseDialogPrefillName(
                    currentCanvasId = mapViewModel.drawingCanvasSession.currentCanvasSourceId,
                    currentCanvasName = mapViewModel.drawingCanvasSession.currentCanvasName,
                    savedCanvases = currentSavedCanvases,
                )
                showLibraryCanvasCloseDialog = true
            } else {
                navigateToMapForLibraryRequest(
                    request = request,
                    openRegionImmediately = true,
                )
            }
        }
    }

    fun navigateToMapForTransientPlanRequest(
        request: PendingTransientMapOpenRequest,
        returnTab: String,
        openRegionImmediately: Boolean,
    ) {
        val plan = request.target as? TransientMapOpenTarget.Plan ?: return
        val targetRegionId = mapViewModel.resolvePlanOpenRegionId(
            storedRegionId = plan.plan.regionId,
            drawings = plan.plan.drawings,
        ) ?: run {
            showLibraryRegionUnavailableToast()
            return
        }
        val targetRequest = request.copy(
            target = TransientMapOpenTarget.Plan(plan.plan.copy(regionId = targetRegionId)),
        )
        if (openRegionImmediately) {
            val openResult = mapViewModel.openRegionById(targetRegionId)
            if (openResult == RegionOpenByIdResult.Unresolved) {
                showLibraryRegionUnavailableToast()
                return
            }
        }
        pendingTransientMapOpenRequest = targetRequest
        navigateToMap(returnTab = returnTab)
    }

    fun navigateToMapForTransientActivityRequest(request: PendingTransientMapOpenRequest) {
        val regionId = request.target.regionId
        if (!mapViewModel.canOpenRegionById(regionId) ||
            mapViewModel.openRegionById(regionId) == RegionOpenByIdResult.Unresolved
        ) {
            showLibraryRegionUnavailableToast()
            return
        }
        pendingTransientMapOpenRequest = request
        navigateToMap(returnTab = MAIN_MENU_TAB_LIBRARY)
    }

    LaunchedEffect(
        pendingGeoJsonShareLink?.documentId,
        pendingGeoJsonShareLink?.token,
        user.id,
        uiState.rootNavRegion?.id,
    ) {
        val link = pendingGeoJsonShareLink ?: return@LaunchedEffect
        if (uiState.rootNavRegion == null) return@LaunchedEffect
        try {
            val openedCanvas = withContext(Dispatchers.IO) {
                geoJsonSyncCoordinator.openShareLink(user.id, link)
            }
            libraryViewModel.refreshLibrary()
            requestOpenSavedCanvas(openedCanvas)
            onGeoJsonShareLinkConsumed(link)
        } catch (_: GeoJsonCloudException.NotFound) {
            libraryViewModel.refreshLibrary()
            Toast.makeText(
                context,
                "This share link has expired or been revoked.",
                Toast.LENGTH_LONG,
            ).show()
            onGeoJsonShareLinkConsumed(link)
        } catch (_: GeoJsonCloudException.InvalidRequest) {
            libraryViewModel.refreshLibrary()
            Toast.makeText(
                context,
                "This share link has expired or been revoked.",
                Toast.LENGTH_LONG,
            ).show()
            onGeoJsonShareLinkConsumed(link)
        } catch (_: GeoJsonCloudException.NetworkFailure) {
            Toast.makeText(
                context,
                "Unable to open the shared plan while offline.",
                Toast.LENGTH_SHORT,
            ).show()
        } catch (error: Exception) {
            Log.e(MAP_SCREEN_TAG, "Failed to open GeoJSON share link", error)
            Toast.makeText(
                context,
                error.message ?: "Couldn't open shared plan.",
                Toast.LENGTH_LONG,
            ).show()
        }
    }

    fun continuePendingCanvasNavigation(discardCurrentDraft: Boolean) {
        val pending = pendingCanvasNavigation ?: return
        pendingCanvasNavigation = null
        showLibraryCanvasCloseDialog = false
        if (!discardCurrentDraft) {
            val regionId = pending.currentRegionId
            mapViewModel.drawingCanvasSession.wipCanvasesByRegion[regionId] =
                mapViewModel.drawingCanvasSession.snapshotCurrentDraft()
        }
        pending.continueNavigation()
    }

    fun dismissPendingCanvasNavigation() {
        pendingCanvasNavigation = null
        showLibraryCanvasCloseDialog = false
        showLibraryCanvasSaveDialog = false
        libraryCanvasSaveName = ""
    }

    val tutorialBlockingPresentations = TutorialBlockingPresentations(
        hasExternalFileConfirmation = pendingExternalFileOpenState.showConfirmDialog,
        hasCanvasCloseDialog = showLibraryCanvasCloseDialog,
        hasCanvasSaveDialog = showLibraryCanvasSaveDialog,
        hasSheet = proFeaturePrompt != null || announcementCoordinator.current != null,
    )
    LaunchedEffect(
        currentRoute,
        uiState.selectedMainMenuTab,
        tutorialAvailableTargetIds,
        tutorialBlockingPresentations,
        tutorialCoordinator.activeDefinition,
    ) {
        val route = when (currentRoute) {
            Destination.MAP.route -> if (MapTutorials.planPaletteTarget in tutorialAvailableTargetIds) {
                TutorialRoute.PLAN
            } else {
                TutorialRoute.MAP
            }

            Destination.MAIN_MENU.route -> if (uiState.selectedMainMenuTab == MAIN_MENU_TAB_REGIONS) {
                TutorialRoute.MAIN_MENU
            } else {
                null
            }

            else -> null
        }
        tutorialCoordinator.updatePresentation(
            route = route,
            availableTargetIds = tutorialAvailableTargetIds,
            blockingPresentations = tutorialBlockingPresentations,
        )
        val definition = when (route) {
            TutorialRoute.MAP -> MapTutorials.mapBasics
            TutorialRoute.MAIN_MENU -> MapTutorials.mainMenu
            TutorialRoute.PLAN -> MapTutorials.plan
            null -> null
        }
        if (definition != null && tutorialCoordinator.activeDefinition == null) {
            tutorialCoordinator.startIfEligible(
                definition = definition,
                userId = user.id,
                route = requireNotNull(route),
                availableTargetIds = tutorialAvailableTargetIds,
                blockingPresentations = tutorialBlockingPresentations,
            )
        }
    }

    fun completeTutorial() {
        coroutineScope.launch {
            tutorialCoordinator.complete().onFailure { exception ->
                Log.e(MAP_SCREEN_TAG, "Failed to persist tutorial completion", exception)
                Toast.makeText(
                    context,
                    "Unable to finish tutorial right now.",
                    Toast.LENGTH_SHORT,
                ).show()
            }
        }
    }

    fun onTutorialTargetTap(targetId: TutorialTargetId) {
        when (tutorialCoordinator.onTargetTap(targetId)) {
            com.dmcdev.yama.tutorial.TutorialTargetTapResult.COMPLETE -> completeTutorial()
            com.dmcdev.yama.tutorial.TutorialTargetTapResult.ADVANCED -> {
                coroutineScope.launch { tutorialCoordinator.saveProgress() }
            }

            com.dmcdev.yama.tutorial.TutorialTargetTapResult.IGNORED -> Unit
        }
    }

    fun onTutorialNext() {
        if (tutorialCoordinator.next()) {
            coroutineScope.launch { tutorialCoordinator.saveProgress() }
        }
    }

    fun onTutorialBack() {
        if (tutorialCoordinator.back()) {
            coroutineScope.launch { tutorialCoordinator.saveProgress() }
        }
    }

    CompositionLocalProvider(LocalProfileDataRepository provides profileRepository) {
        MaplibreComposeTheme(activeColorPreset = mapUiPreferences.activeColorPreset) {
            Box(modifier = Modifier.fillMaxSize()) {
                if (!isMapRouteActive) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(AppDarkGray)
                            .zIndex(0.5f),
                    )
                }

                NavHost(
                    navController = navController,
                    startDestination = startDestination.route,
                    modifier = Modifier.zIndex(if (isMapRouteActive) 0f else 1f),
                ) {
                    composable(Destination.MAP.route) {}
                    composable(Destination.MAIN_MENU.route) {
                        TutorialOverlayHost(
                            definition = tutorialCoordinator.activeDefinition,
                            currentStepIndex = tutorialCoordinator.currentStepIndex,
                            decision = tutorialCoordinator.presentationDecision,
                            onAvailableTargetsChanged = { targetIds ->
                                mainMenuTutorialAvailableTargetIds = targetIds
                            },
                            onTargetTap = ::onTutorialTargetTap,
                            onBack = ::onTutorialBack,
                            onNext = ::onTutorialNext,
                            onDone = ::completeTutorial,
                        ) { contentModifier ->
                            MainMenuScreen(
                                modifier = Modifier.then(contentModifier),
                                mapViewModel = mapViewModel,
                                selectedTab = uiState.selectedMainMenuTab,
                                hasOpenRegion = uiState.selectedOnlineRegionRef != null || uiState.selectedOfflineRegionRef != null,
                                onSelectedTabChange = { tab ->
                                    if (tab == MAIN_MENU_TAB_MAP) {
                                        if (uiState.selectedOnlineRegionRef == null && uiState.selectedOfflineRegionRef == null) {
                                            hapticFeedback.performHapticFeedback(HapticFeedbackType.LongPress)
                                            Toast.makeText(
                                                context,
                                                "No region open",
                                                Toast.LENGTH_SHORT
                                            ).show()
                                            return@MainMenuScreen
                                        }
                                        navigateToMap()
                                    } else {
                                        mapViewModel.onSelectedMainTabChange(tab)
                                    }
                                },
                                currentRegion = currentRegion,
                                selectedOnlineRegion = selectedOnlineRegion,
                                selectedOfflineRegion = uiState.offlineRegions.firstOrNull {
                                    it.offlineRegion.id == selectedOfflineRegion?.id
                                },
                                regionHistoryCount = uiState.regionHistoryNames.size,
                                pinnedOnlineRegions = uiState.pinnedOnlineRegions,
                                onPinClick = mapViewModel::togglePinnedOnlineRegion,
                                onUnpinClick = mapViewModel::unpinOnlineRegion,
                                onReorderPins = mapViewModel::reorderPinnedOnlineRegions,
                                onPinnedRegionClick = { pin ->
                                    selectedRegionsTabKey = RegionsTab.Online.name
                                    if (uiState.isEntitlementsLoading) return@MainMenuScreen
                                    val region =
                                        resolveOnlineRegionPin(pin, uiState.regionProviders)?.region
                                            ?: return@MainMenuScreen
                                    if (mapViewModel.isRegionLocked(region)) {
                                        proFeaturePrompt = ProFeaturePrompt.Region(region.name)
                                        return@MainMenuScreen
                                    }
                                    if (mapViewModel.onPinnedOnlineRegionClicked(pin)) {
                                        navigateToMap(returnTab = MAIN_MENU_TAB_REGIONS)
                                    }
                                },
                                regionProviders = uiState.regionProviders,
                                rootNavRegion = uiState.rootNavRegion,
                                offlineRegions = uiState.offlineRegions,
                                hasServerConnectionIssue = uiState.hasServerConnectionIssue,
                                isLoadingInitial = uiState.isLoadingInitial,
                                isEntitlementsLoading = uiState.isEntitlementsLoading,
                                entitlements = uiState.entitlements,
                                canSyncActivities = uiState.entitlements.hasActivePro,
                                onActivitySyncLocked = {
                                    proFeaturePrompt = ProFeaturePrompt.ActivitySync
                                },
                                onSharingProFeatureRequired = { feature ->
                                    proFeaturePrompt = when (feature) {
                                        GeoJsonSharingProFeature.DIRECT_SHARING -> ProFeaturePrompt.DirectSharing
                                        GeoJsonSharingProFeature.SHARE_LINKS -> ProFeaturePrompt.ShareLinks
                                    }
                                },
                                isRefreshingRegions = uiState.isRefreshingRegions,
                                subscriptionStatus = if (mapViewModel.subscriptionsEnabled) {
                                    subscriptionStatusLabel(uiState.entitlements)
                                } else {
                                    null
                                },
                                onSubscriptionClick = {
                                    proFeaturePrompt = ProFeaturePrompt.Subscription
                                },
                                showManageSubscription = mapViewModel.subscriptionsEnabled &&
                                        uiState.entitlements.hasActivePro,
                                onManageSubscriptionClick = {
                                    val hostActivity = context.findActivity()
                                    if (hostActivity == null) {
                                        "Subscription management is unavailable right now."
                                    } else {
                                        when (
                                            val result =
                                                AndroidGoogleSubscriptionManagementLauncher.launch(
                                                    hostActivity,
                                                    BuildConfig.GOOGLE_PRO_PRODUCT_ID,
                                                )
                                        ) {
                                            GoogleSubscriptionManagementResult.Opened -> null
                                            is GoogleSubscriptionManagementResult.Failure -> result.message
                                        }
                                    }
                                },
                                onRefreshPulled = {
                                    // Only a user-initiated Regions refresh checks for new notices.
                                    // Keep the existing region fetch and announcement check independent.
                                    kotlinx.coroutines.coroutineScope {
                                        launch { mapViewModel.refreshServerData() }
                                        launch {
                                            if (sessionHealth == AuthSessionHealth.Healthy) {
                                                announcementCoordinator.refresh()
                                            }
                                        }
                                    }
                                },
                                onOnlineRegionClicked = { region ->
                                    selectedRegionsTabKey = RegionsTab.Online.name
                                    if (uiState.isEntitlementsLoading) return@MainMenuScreen
                                    if (mapViewModel.isRegionLocked(region)) {
                                        proFeaturePrompt = ProFeaturePrompt.Region(region.name)
                                        return@MainMenuScreen
                                    }
                                    val openMap = mapViewModel.onOnlineRegionClicked(region)
                                    if (openMap) {
                                        navigateToMap(returnTab = MAIN_MENU_TAB_REGIONS)
                                    }
                                },
                                onRootProviderRegionClicked = { providerId, region ->
                                    selectedRegionsTabKey = RegionsTab.Online.name
                                    if (uiState.isEntitlementsLoading) return@MainMenuScreen
                                    if (mapViewModel.isRegionLocked(region)) {
                                        proFeaturePrompt = ProFeaturePrompt.Region(region.name)
                                        return@MainMenuScreen
                                    }
                                    val openMap =
                                        mapViewModel.onRootProviderRegionClicked(providerId, region)
                                    if (openMap) {
                                        navigateToMap(returnTab = MAIN_MENU_TAB_REGIONS)
                                    }
                                },
                                onOfflineRegionClicked = { region ->
                                    selectedRegionsTabKey = RegionsTab.Offline.name
                                    if (mapViewModel.canAccessOfflineRegion(region)) {
                                        mapViewModel.onOfflineRegionClicked(region)
                                        navigateToMap(returnTab = MAIN_MENU_TAB_REGIONS)
                                    }
                                },
                                selectedRegionsTab = selectedRegionsTab,
                                onSelectedRegionsTabChange = {
                                    selectedRegionsTabKey = it.name
                                },
                                onRenameOfflineRegion = { region, requestedName ->
                                    mapViewModel.renameOfflineRegion(region, requestedName)
                                },
                                onDeleteOfflineRegion = mapViewModel::deleteOfflineRegion,
                                onBackClick = mapViewModel::onRegionBackClick,
                                actionDockPosition = mapUiPreferences.actionDockPosition,
                                onActionDockPositionChange = { newPosition ->
                                    val updatedPreferences =
                                        mapUiPreferences.copy(actionDockPosition = newPosition)
                                    mapUiPreferences = updatedPreferences
                                    coroutineScope.launch {
                                        try {
                                            MapUiPreferencesStore.persistPreferences(
                                                context,
                                                updatedPreferences,
                                            )
                                        } catch (exception: Exception) {
                                            Log.e(
                                                MAP_SCREEN_TAG,
                                                "Failed to persist action dock preference",
                                                exception,
                                            )
                                        }
                                    }
                                },
                                activeColorPreset = mapUiPreferences.activeColorPreset,
                                onActiveColorPresetChange = { newColorPreset ->
                                    val updatedPreferences =
                                        mapUiPreferences.copy(activeColorPreset = newColorPreset)
                                    mapUiPreferences = updatedPreferences
                                    coroutineScope.launch {
                                        try {
                                            MapUiPreferencesStore.persistPreferences(
                                                context,
                                                updatedPreferences,
                                            )
                                        } catch (exception: Exception) {
                                            Log.e(
                                                MAP_SCREEN_TAG,
                                                "Failed to persist active color preference",
                                                exception,
                                            )
                                        }
                                    }
                                },
                                userId = user.id,
                                userEmail = user.email,
                                userDisplayName = user.displayName,
                                profileViewModel = profileViewModel,
                                profileAvatarUrlForPath = profileRepository::avatarUrl,
                                onSubmitFeedback = { name, email, feedback ->
                                    submitFeedback(
                                        name = name,
                                        email = email,
                                        feedback = feedback,
                                    )
                                },
                                currentServerBaseUrl = currentServerBaseUrl,
                                onApplyServerBaseUrl = { newBaseUrl ->
                                    setDebugServerBaseUrlOverride(newBaseUrl)
                                    currentServerBaseUrl = getCurrentServerBaseUrl()
                                    mapViewModel.onServerBaseUrlChanged()
                                },
                                onResetServerBaseUrl = {
                                    resetDebugServerBaseUrlOverride()
                                    currentServerBaseUrl = getCurrentServerBaseUrl()
                                    mapViewModel.onServerBaseUrlChanged()
                                },
                                onResetTutorials = {
                                    MapTutorials.all.forEach { tutorial ->
                                        tutorialCoordinator.reset(user.id, tutorial.id)
                                    }
                                    tutorialCoordinator.dismiss()
                                    mapTutorialAvailableTargetIds = emptySet()
                                    mainMenuTutorialAvailableTargetIds = emptySet()
                                },
                                onSignOut = onSignOut,
                                selectedLibraryTab = selectedLibraryTab,
                                onSelectedLibraryTabChange = {
                                    selectedLibraryTabKey = it.name
                                },
                                onLibraryCanvasOpenRequested = { row ->
                                    requestOpenSavedCanvas(row.canvas)
                                },
                                onLibraryRecordingOpenRequested = { row ->
                                    val request = PendingLibraryMapOpenRequest(
                                        requestToken = nextLibraryRequestToken,
                                        regionId = row.regionId,
                                        target = LibraryMapOpenTarget.Recording(
                                            recording = row.recording,
                                            startTrackingOnDisplay = false,
                                        ),
                                    )
                                    nextLibraryRequestToken += 1
                                    navigateToMapForLibraryRequest(
                                        request = request,
                                        openRegionImmediately = true,
                                    )
                                },
                                onLibraryRecordingTrackRequested = { row ->
                                    val request = PendingLibraryMapOpenRequest(
                                        requestToken = nextLibraryRequestToken,
                                        regionId = row.regionId,
                                        target = LibraryMapOpenTarget.Recording(
                                            recording = row.recording,
                                            startTrackingOnDisplay = true,
                                        ),
                                    )
                                    nextLibraryRequestToken += 1
                                    navigateToMapForLibraryRequest(
                                        request = request,
                                        openRegionImmediately = true,
                                    )
                                },
                                onTransientMapOpenRequested = { request ->
                                    when (request.target) {
                                        is TransientMapOpenTarget.Plan ->
                                            navigateToMapForTransientPlanRequest(
                                                request = request,
                                                returnTab = MAIN_MENU_TAB_LIBRARY,
                                                openRegionImmediately = true,
                                            )

                                        is TransientMapOpenTarget.Activity ->
                                            navigateToMapForTransientActivityRequest(request)
                                    }
                                },
                                onCommunityCanvasOpenRequested = { request ->
                                    coroutineScope.launch {
                                        if (!mapViewModel.canOpenRegionById(request.target.regionId)) {
                                            showLibraryRegionUnavailableToast()
                                            return@launch
                                        }
                                        val currentRegionId =
                                            mapViewModel.drawingCanvasSession.loadedCanvasRegionId
                                        val currentSavedCanvases =
                                            if (currentRegionId != null) {
                                                withContext(Dispatchers.IO) {
                                                    canvasRepository.loadCanvases(
                                                        userId = user.id,
                                                        regionId = currentRegionId,
                                                    )
                                                }
                                            } else {
                                                emptyList()
                                            }
                                        val shouldGateRegionChange =
                                            currentRegionId != null &&
                                                    currentRegionId != request.target.regionId &&
                                                    hasUnsavedCanvasChanges(
                                                        drawingCanvasSession = mapViewModel.drawingCanvasSession,
                                                    )
                                        if (shouldGateRegionChange) {
                                            pendingCanvasNavigation = PendingCanvasNavigation(
                                                currentRegionId = currentRegionId,
                                                currentSavedCanvases = currentSavedCanvases,
                                                continueNavigation = {
                                                    navigateToMapForTransientPlanRequest(
                                                        request = request,
                                                        returnTab = MAIN_MENU_TAB_COMMUNITY,
                                                        openRegionImmediately = true,
                                                    )
                                                },
                                            )
                                            libraryCanvasSaveName =
                                                resolveCanvasCloseDialogPrefillName(
                                                    currentCanvasId = mapViewModel.drawingCanvasSession.currentCanvasSourceId,
                                                    currentCanvasName = mapViewModel.drawingCanvasSession.currentCanvasName,
                                                    savedCanvases = currentSavedCanvases,
                                                )
                                            showLibraryCanvasCloseDialog = true
                                        } else {
                                            navigateToMapForTransientPlanRequest(
                                                request = request,
                                                returnTab = MAIN_MENU_TAB_COMMUNITY,
                                                openRegionImmediately = true,
                                            )
                                        }
                                    }
                                },
                                canvasRepository = canvasRepository,
                                communityViewModel = communityViewModel,
                                libraryViewModel = libraryViewModel,
                                geoJsonSyncCoordinator = geoJsonSyncCoordinator,
                                geoJsonSharingDataSource = geoJsonCloudApi,
                                canvasPublishController = canvasPublishController,
                            )
                        }
                    }
                }

                TutorialOverlayHost(
                    definition = if (isMapRouteActive) {
                        tutorialCoordinator.activeDefinition
                    } else {
                        null
                    },
                    currentStepIndex = tutorialCoordinator.currentStepIndex,
                    decision = if (isMapRouteActive) {
                        tutorialCoordinator.presentationDecision
                    } else {
                        TutorialPresentationDecision.HIDE
                    },
                    onAvailableTargetsChanged = { targetIds ->
                        mapTutorialAvailableTargetIds = targetIds
                    },
                    onTargetTap = ::onTutorialTargetTap,
                    onBack = ::onTutorialBack,
                    onNext = ::onTutorialNext,
                    onDone = ::completeTutorial,
                    modifier = Modifier.zIndex(if (isMapRouteActive) 1f else 0f),
                ) { contentModifier ->
                    MapScreen(
                        mapViewModel = mapViewModel,
                        geoJsonSyncCoordinator = geoJsonSyncCoordinator,
                        sharingDataSource = geoJsonCloudApi,
                        canvasPublishController = canvasPublishController,
                        routeGpxRepository = routeGpxRepository,
                        activityCloudSyncCoordinator = activityCloudSyncCoordinator,
                        onlineRegion = selectedOnlineRegion,
                        offlineRegion = selectedOfflineRegion,
                        baseMapStyles = uiState.baseMapStyles,
                        hasServerConnectionIssue = uiState.hasServerConnectionIssue,
                        sessionHealth = sessionHealth,
                        regionNavigationNonce = uiState.regionNavigationNonce,
                        user = user,
                        onBackToMainMenu = ::navigateBackFromMap,
                        isActive = isMapRouteActive,
                        backNavigationEnabled = isMapRouteActive,
                        mapUiPreferences = mapUiPreferences,
                        pendingExternalFileOpenRequest = confirmedExternalFileOpenRequestState,
                        pendingLibraryMapOpenRequest = pendingLibraryMapOpenRequest,
                        pendingTransientMapOpenRequest = pendingTransientMapOpenRequest,
                        onPendingExternalFileOpenRequestSucceeded = {
                            navigateToMap()
                        },
                        onPendingExternalFileOpenRequestConsumed = { requestToken ->
                            confirmedExternalFileOpenRequestState =
                                consumeConfirmedExternalFileOpenRequest(
                                    confirmedRequest = confirmedExternalFileOpenRequestState,
                                    requestToken = requestToken,
                                )
                        },
                        onPendingLibraryMapOpenRequestConsumed = ::consumePendingLibraryMapOpenRequest,
                        onPendingTransientMapOpenRequestConsumed = ::consumePendingTransientMapOpenRequest,
                        modifier = Modifier
                            .statusBarsPadding()
                            .then(contentModifier),
                        onLockedLayerClick = { group ->
                            proFeaturePrompt = ProFeaturePrompt.Layer(group.label)
                        },
                        canSyncActivities = uiState.entitlements.hasActivePro,
                        onActivitySyncLocked = {
                            proFeaturePrompt = ProFeaturePrompt.ActivitySync
                        },
                        onSharingProFeatureRequired = { feature ->
                            proFeaturePrompt = when (feature) {
                                GeoJsonSharingProFeature.DIRECT_SHARING -> ProFeaturePrompt.DirectSharing
                                GeoJsonSharingProFeature.SHARE_LINKS -> ProFeaturePrompt.ShareLinks
                            }
                        },
                        profileAvatarUrlForPath = profileRepository::avatarUrl,
                    )
                }
            }
            if (proFeaturePrompt == null &&
                !pendingExternalFileOpenState.showConfirmDialog &&
                !showLibraryCanvasCloseDialog && !showLibraryCanvasSaveDialog &&
                !isMapRouteActive && announcementCoordinator.current != null
            ) {
                AnnouncementSheet(
                    coordinator = announcementCoordinator,
                    onAcknowledge = {
                        coroutineScope.launch { announcementCoordinator.acknowledgeCurrent() }
                    },
                )
            }
            proFeaturePrompt?.let { prompt ->
                ProFeaturePromptSheet(
                    prompt = prompt,
                    subscriptionsEnabled = mapViewModel.subscriptionsEnabled,
                    purchaseState = uiState.subscriptionPurchaseState,
                    activity = context.findActivity(),
                    productId = BuildConfig.GOOGLE_PRO_PRODUCT_ID,
                    onPrepare = mapViewModel::prepareSubscriptionPaywall,
                    onPurchase = {
                        context.findActivity()?.let(mapViewModel::purchaseSubscription)
                    },
                    onRestore = mapViewModel::restoreSubscriptions,
                    onRetry = mapViewModel::retrySubscription,
                    onDismiss = {
                        mapViewModel.onSubscriptionPaywallDismissed()
                        proFeaturePrompt = null
                    },
                )
            }
            val activeExternalFileOpenRequest = pendingExternalFileOpenState.pendingRequest
            if (pendingExternalFileOpenState.showConfirmDialog && activeExternalFileOpenRequest != null) {
                ExternalFileOpenConfirmDialog(
                    request = activeExternalFileOpenRequest,
                    onConfirm = ::acceptPendingExternalFileOpenRequest,
                    onDismiss = ::dismissPendingExternalFileOpenRequest,
                )
            }
            if (showLibraryCanvasCloseDialog && pendingCanvasNavigation != null) {
                AlertDialog(
                    onDismissRequest = ::dismissPendingCanvasNavigation,
                    title = { Text("Save canvas changes?") },
                    text = { Text("Current draft has unsaved changes. Save before closing it?") },
                    confirmButton = {
                        TextButton(
                            onClick = {
                                val pending = pendingCanvasNavigation ?: return@TextButton
                                val saveDecision = resolveCanvasCloseSaveDecision(
                                    currentCanvasId = mapViewModel.drawingCanvasSession.currentCanvasSourceId,
                                    currentCanvasName = mapViewModel.drawingCanvasSession.currentCanvasName,
                                    savedCanvases = pending.currentSavedCanvases,
                                )
                                if (
                                    saveDecision.shouldOverwriteCurrent
                                ) {
                                    showLibraryCanvasCloseDialog = false
                                    coroutineScope.launch {
                                        val savedCanvas =
                                            geoJsonSyncCoordinator.saveCanvasAndScheduleSync(
                                                userId = user.id,
                                                regionId = pending.currentRegionId,
                                                canvasId = mapViewModel.drawingCanvasSession.currentCanvasSourceId,
                                                name = saveDecision.requestedName,
                                                notes = mapViewModel.drawingCanvasSession.currentCanvasNotes,
                                                drawings = mapViewModel.drawingCanvasSession.canvasState.snapshotDrawings(),
                                                cloudOnlyOrigin = mapViewModel.drawingCanvasSession.currentCloudOnlyOrigin,
                                            )
                                        mapViewModel.drawingCanvasSession.currentCanvasSourceId =
                                            savedCanvas.id
                                        mapViewModel.drawingCanvasSession.currentCanvasInfo =
                                            savedCanvas.info
                                        mapViewModel.drawingCanvasSession.currentCanvasBaseline =
                                            com.dmcdev.yama.draw.baselineFromSavedCanvas(savedCanvas)
                                        mapViewModel.drawingCanvasSession.markCurrentCanvasPersistent()
                                        mapViewModel.drawingCanvasSession.wipCanvasesByRegion[pending.currentRegionId] =
                                            mapViewModel.drawingCanvasSession.snapshotCurrentDraft(
                                                sourceCanvasId = savedCanvas.id,
                                                name = savedCanvas.name,
                                            )
                                        continuePendingCanvasNavigation(
                                            discardCurrentDraft = true,
                                        )
                                    }
                                } else {
                                    showLibraryCanvasCloseDialog = false
                                    showLibraryCanvasSaveDialog = true
                                }
                            },
                        ) {
                            Text("Save")
                        }
                    },
                    dismissButton = {
                        Row {
                            TextButton(onClick = ::dismissPendingCanvasNavigation) {
                                Text("Cancel")
                            }
                            TextButton(
                                onClick = {
                                    continuePendingCanvasNavigation(
                                        discardCurrentDraft = true,
                                    )
                                },
                            ) {
                                Text("Discard")
                            }
                        }
                    },
                )
            }
            if (showLibraryCanvasSaveDialog && pendingCanvasNavigation != null) {
                CanvasSaveDialog(
                    canvasName = libraryCanvasSaveName,
                    onCanvasNameChange = { libraryCanvasSaveName = it },
                    onDismiss = ::dismissPendingCanvasNavigation,
                    onConfirm = { cloudOnlySaveDestination, syncLocalCopy ->
                        val pending = pendingCanvasNavigation ?: return@CanvasSaveDialog
                        val resolvedUserId = user.id
                        val requestedName = libraryCanvasSaveName.trim()
                        if (requestedName.isEmpty()) return@CanvasSaveDialog
                        coroutineScope.launch {
                            val savedCanvas = geoJsonSyncCoordinator.saveCanvasAndScheduleSync(
                                userId = resolvedUserId,
                                regionId = pending.currentRegionId,
                                canvasId = resolveCanvasIdForSave(
                                    currentCanvasId = mapViewModel.drawingCanvasSession.currentCanvasSourceId,
                                    currentCanvasName = mapViewModel.drawingCanvasSession.currentCanvasName,
                                    requestedName = requestedName,
                                ),
                                name = requestedName,
                                notes = mapViewModel.drawingCanvasSession.currentCanvasNotes,
                                drawings = mapViewModel.drawingCanvasSession.canvasState.snapshotDrawings(),
                                cloudOnlyOrigin = mapViewModel.drawingCanvasSession.currentCloudOnlyOrigin,
                                cloudOnlySaveDestination = cloudOnlySaveDestination,
                                syncLocalCopy = syncLocalCopy,
                            )
                            mapViewModel.drawingCanvasSession.currentCanvasSourceId = savedCanvas.id
                            mapViewModel.drawingCanvasSession.currentCanvasInfo = savedCanvas.info
                            mapViewModel.drawingCanvasSession.currentCanvasBaseline =
                                com.dmcdev.yama.draw.baselineFromSavedCanvas(savedCanvas)
                            mapViewModel.drawingCanvasSession.markCurrentCanvasPersistent()
                            mapViewModel.drawingCanvasSession.wipCanvasesByRegion[pending.currentRegionId] =
                                mapViewModel.drawingCanvasSession.snapshotCurrentDraft(
                                    sourceCanvasId = savedCanvas.id,
                                    name = savedCanvas.name,
                                )
                            showLibraryCanvasSaveDialog = false
                            continuePendingCanvasNavigation(discardCurrentDraft = true)
                        }
                    },
                    saveMode = resolveCanvasSaveMode(
                        savedCanvas = pendingCanvasNavigation
                            ?.currentSavedCanvases
                            ?.firstOrNull {
                                it.id == mapViewModel.drawingCanvasSession.currentCanvasSourceId
                            },
                        cloudOnlyOrigin = mapViewModel.drawingCanvasSession.currentCloudOnlyOrigin,
                    ),
                )
            }
        }
    }
}

private fun ExternalFileOpenKind.displayLabel(): String = when (this) {
    ExternalFileOpenKind.GPX -> "GPX"
    ExternalFileOpenKind.GEOJSON -> "GeoJSON"
}

@Composable
private fun ExternalFileOpenConfirmDialog(
    request: ExternalFileOpenRequest,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val fileName = request.displayName ?: request.kind.displayLabel()
    val typeLabel = request.kind.displayLabel()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text("Open $fileName?")
        },
        text = {
            Text("File type: $typeLabel")
        },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text("Open")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        },
    )
}

@Composable
private fun MainMenuScreen(
    modifier: Modifier = Modifier,
    mapViewModel: MapViewModel,
    selectedTab: String,
    hasOpenRegion: Boolean,
    onSelectedTabChange: (String) -> Unit,
    currentRegion: NavRegion?,
    selectedOnlineRegion: NavRegion?,
    selectedOfflineRegion: OfflineRegionItem?,
    regionHistoryCount: Int,
    pinnedOnlineRegions: List<PinnedOnlineRegion>,
    onPinClick: (PinnedOnlineRegion) -> Unit,
    onPinnedRegionClick: (PinnedOnlineRegion) -> Unit,
    onUnpinClick: (PinnedOnlineRegion) -> Unit,
    onReorderPins: (Int, Int) -> Unit,
    regionProviders: List<com.dmcdev.yama.offline.MapRegionProvider>,
    rootNavRegion: NavRegion?,
    offlineRegions: List<OfflineRegionItem>,
    hasServerConnectionIssue: Boolean,
    isLoadingInitial: Boolean,
    isEntitlementsLoading: Boolean,
    entitlements: UserEntitlements,
    canSyncActivities: Boolean,
    onActivitySyncLocked: () -> Unit,
    onSharingProFeatureRequired: (GeoJsonSharingProFeature) -> Unit,
    isRefreshingRegions: Boolean,
    subscriptionStatus: String?,
    onSubscriptionClick: () -> Unit,
    showManageSubscription: Boolean,
    onManageSubscriptionClick: () -> String?,
    onRefreshPulled: suspend () -> Unit,
    onOnlineRegionClicked: (NavRegion) -> Unit,
    onRootProviderRegionClicked: (String, NavRegion) -> Unit,
    onOfflineRegionClicked: (OfflineRegionItem) -> Unit,
    selectedRegionsTab: RegionsTab,
    onSelectedRegionsTabChange: (RegionsTab) -> Unit,
    onRenameOfflineRegion: suspend (OfflineRegionItem, String) -> Unit,
    onDeleteOfflineRegion: (OfflineRegionItem) -> Unit,
    onBackClick: () -> Unit,
    actionDockPosition: ActionDockPosition,
    onActionDockPositionChange: (ActionDockPosition) -> Unit,
    activeColorPreset: ActiveColorPreset,
    onActiveColorPresetChange: (ActiveColorPreset) -> Unit,
    userId: String?,
    userEmail: String?,
    userDisplayName: String?,
    profileViewModel: ProfileViewModel,
    profileAvatarUrlForPath: (String?) -> String?,
    onSubmitFeedback: suspend (name: String?, email: String?, feedback: String) -> Unit,
    currentServerBaseUrl: String,
    onApplyServerBaseUrl: (String) -> Unit,
    onResetServerBaseUrl: () -> Unit,
    onResetTutorials: suspend () -> Unit,
    onSignOut: () -> Unit,
    selectedLibraryTab: LibraryTab,
    onSelectedLibraryTabChange: (LibraryTab) -> Unit,
    onLibraryCanvasOpenRequested: (LibraryCanvasRow) -> Unit,
    onLibraryRecordingOpenRequested: (LibraryRecordingRow) -> Unit,
    onLibraryRecordingTrackRequested: (LibraryRecordingRow) -> Unit,
    onTransientMapOpenRequested: (PendingTransientMapOpenRequest) -> Unit,
    onCommunityCanvasOpenRequested: (PendingTransientMapOpenRequest) -> Unit,
    canvasRepository: CanvasRepository,
    communityViewModel: CommunityViewModel,
    libraryViewModel: LibraryViewModel,
    geoJsonSyncCoordinator: GeoJsonSyncCoordinator,
    geoJsonSharingDataSource: GeoJsonSharingCloudDataSource,
    canvasPublishController: CanvasPublishController,
) {
    val currentTab = MAIN_MENU_TABS.firstOrNull { it.key == selectedTab }
        ?: MAIN_MENU_TABS.first()
    var isProfileSettingsOpen by rememberSaveable { mutableStateOf(false) }
    var isAnnouncementHistoryOpen by rememberSaveable { mutableStateOf(false) }
    Scaffold(
        modifier = modifier,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
            NavigationBar {
                MAIN_MENU_TABS.forEach { tab ->
                    val isSelected = currentTab.key == tab.key
                    val isUnavailableMap = tab.key == MAIN_MENU_TAB_MAP && !hasOpenRegion
                    NavigationBarItem(
                        modifier = if (tab.key == MAIN_MENU_TAB_COMMUNITY) {
                            Modifier.tutorialTarget(MapTutorials.mainMenuCommunityTarget)
                        } else {
                            Modifier
                        },
                        selected = isSelected,
                        onClick = { onSelectedTabChange(tab.key) },
                        icon = {
                            Icon(
                                imageVector = tab.icon,
                                contentDescription = tab.label,
                            )
                        },
                        label = {
                            Text(
                                text = tab.label,
                                maxLines = 1,
                                softWrap = false,
                                style = MaterialTheme.typography.labelSmall,
                            )
                        },
                        alwaysShowLabel = true,
                        colors = NavigationBarItemDefaults.colors(
                            indicatorColor = MaterialTheme.colorScheme.primary,
                            selectedIconColor = MaterialTheme.colorScheme.onPrimary,
                            selectedTextColor = MaterialTheme.colorScheme.onSurface,
                            unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(
                                alpha = if (isUnavailableMap) 0.38f else 1f
                            ),
                            unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(
                                alpha = if (isUnavailableMap) 0.38f else 1f
                            ),
                        ),
                    )
                }
            }
        },
    ) { innerPadding ->
        when (currentTab.key) {
            MAIN_MENU_TAB_REGIONS -> {
                RegionsScreen(
                    modifier = Modifier.padding(innerPadding),
                    selectedTab = selectedRegionsTab,
                    onSelectedTabChange = onSelectedRegionsTabChange,
                    currentRegion = currentRegion,
                    regionHistoryCount = regionHistoryCount,
                    pinnedOnlineRegions = pinnedOnlineRegions,
                    onPinClick = onPinClick,
                    onPinnedRegionClick = onPinnedRegionClick,
                    onUnpinClick = onUnpinClick,
                    onReorderPins = onReorderPins,
                    regionProviders = regionProviders,
                    rootNavRegion = rootNavRegion,
                    offlineRegions = offlineRegions,
                    hasServerConnectionIssue = hasServerConnectionIssue,
                    isLoadingInitial = isLoadingInitial,
                    isEntitlementsLoading = isEntitlementsLoading,
                    entitlements = entitlements,
                    isRefreshingRegions = isRefreshingRegions,
                    onRefreshPulled = onRefreshPulled,
                    onOnlineRegionClicked = onOnlineRegionClicked,
                    onRootProviderRegionClicked = onRootProviderRegionClicked,
                    onOfflineRegionClicked = onOfflineRegionClicked,
                    onRenameOfflineRegion = onRenameOfflineRegion,
                    onDeleteOfflineRegion = onDeleteOfflineRegion,
                    onBackClick = onBackClick,
                )
            }

            MAIN_MENU_TAB_LIBRARY -> {
                LibraryRoute(
                    userId = userId,
                    availableRegionsRoot = rootNavRegion,
                    offlineRegions = offlineRegions,
                    planRegionResolver = mapViewModel.makePlanRegionResolver(),
                    selectedTab = selectedLibraryTab,
                    onSelectedTabChange = onSelectedLibraryTabChange,
                    onCanvasOpenRequested = onLibraryCanvasOpenRequested,
                    onRecordingOpenRequested = onLibraryRecordingOpenRequested,
                    onRecordingTrackRequested = onLibraryRecordingTrackRequested,
                    onTransientMapOpenRequested = onTransientMapOpenRequested,
                    canvasRepository = canvasRepository,
                    canvasPublishController = canvasPublishController,
                    sharingDataSource = geoJsonSharingDataSource,
                    profileAvatarUrlForPath = profileAvatarUrlForPath,
                    libraryViewModel = libraryViewModel,
                    canSyncActivities = canSyncActivities,
                    onActivitySyncLocked = onActivitySyncLocked,
                    currentUserHasActivePro = entitlements.hasActivePro,
                    onSharingProFeatureRequired = onSharingProFeatureRequired,
                    modifier = Modifier.padding(innerPadding),
                )
            }

            MAIN_MENU_TAB_COMMUNITY -> {
                CommunityRoute(
                    userId = userId,
                    onlineRegion = selectedOnlineRegion,
                    offlineRegion = selectedOfflineRegion,
                    communityViewModel = communityViewModel,
                    onOpenPublishedDocumentRequested = onCommunityCanvasOpenRequested,
                    avatarUrlForPath = profileAvatarUrlForPath,
                    modifier = Modifier.padding(innerPadding),
                )
            }

            MAIN_MENU_TAB_PROFILE -> {
                if (isAnnouncementHistoryOpen && userId != null) {
                    AnnouncementHistoryScreen(
                        userId = userId,
                        onBackClick = { isAnnouncementHistoryOpen = false },
                        modifier = Modifier.padding(innerPadding),
                    )
                } else if (isProfileSettingsOpen) {
                    SettingsScreen(
                        userId = userId,
                        userEmail = userEmail,
                        onSubmitFeedback = onSubmitFeedback,
                        actionDockPosition = actionDockPosition,
                        onActionDockPositionChange = onActionDockPositionChange,
                        activeColorPreset = activeColorPreset,
                        onActiveColorPresetChange = onActiveColorPresetChange,
                        currentServerBaseUrl = currentServerBaseUrl,
                        onApplyServerBaseUrl = onApplyServerBaseUrl,
                        onResetServerBaseUrl = onResetServerBaseUrl,
                        onResetTutorials = onResetTutorials,
                        onSignOut = onSignOut,
                        onBackClick = { isProfileSettingsOpen = false },
                        onPreviousAnnouncementsClick = { isAnnouncementHistoryOpen = true },
                        subscriptionStatus = subscriptionStatus,
                        onSubscriptionClick = onSubscriptionClick,
                        showManageSubscription = showManageSubscription,
                        onManageSubscriptionClick = onManageSubscriptionClick,
                        canSyncActivities = canSyncActivities,
                        onActivitySyncLocked = onActivitySyncLocked,
                        modifier = Modifier.padding(innerPadding),
                    )
                } else {
                    ProfileRoute(
                        userId = userId,
                        defaultDisplayName = userDisplayName,
                        email = userEmail,
                        isOffline = hasServerConnectionIssue,
                        viewModel = profileViewModel,
                        onSettingsClick = { isProfileSettingsOpen = true },
                        modifier = Modifier.padding(innerPadding),
                    )
                }
            }
        }
    }
}
