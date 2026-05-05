package com.dmcdev.yama

import android.util.Log
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.dmcdev.yama.auth.User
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
import com.dmcdev.yama.map.model.ActionDockPosition
import com.dmcdev.yama.map.model.Destination
import com.dmcdev.yama.map.model.MapUiPreferences
import com.dmcdev.yama.map.model.MapUiPreferencesSaver
import com.dmcdev.yama.map.screen.MapScreen
import com.dmcdev.yama.offline.NavRegion
import com.dmcdev.yama.offline.OfflineRegionItem
import com.dmcdev.yama.offline.RegionNavigationList
import com.dmcdev.yama.offline.SavedRegionsScreen
import com.dmcdev.yama.settings.SettingsScreen
import com.dmcdev.yama.ui.theme.ActiveColorPreset
import com.dmcdev.yama.ui.theme.AppDarkGray
import com.dmcdev.yama.ui.theme.MaplibreComposeTheme
import com.dmcdev.yama.utils.MapUiPreferencesStore
import com.dmcdev.yama.utils.getCurrentServerBaseUrl
import com.dmcdev.yama.utils.resetDebugServerBaseUrlOverride
import com.dmcdev.yama.utils.setDebugServerBaseUrlOverride
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MainScreen(
    user: User?,
    onSignOut: () -> Unit,
    pendingExternalFileOpenRequest: ExternalFileOpenRequest? = null,
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    var mapUiPreferences by rememberSaveable(stateSaver = MapUiPreferencesSaver) {
        mutableStateOf(MapUiPreferences())
    }
    var currentServerBaseUrl by rememberSaveable {
        mutableStateOf(getCurrentServerBaseUrl())
    }
    val mapViewModel: MapViewModel = androidx.lifecycle.viewmodel.compose.viewModel()
    val uiState by mapViewModel.uiState.collectAsState()
    val navController = rememberNavController()
    val startDestination = Destination.MAIN_MENU

    LaunchedEffect(context) {
        MapUiPreferencesStore.preferencesFlow(context).collect { persistedPreferences ->
            mapUiPreferences = persistedPreferences
        }
    }

    LaunchedEffect(Unit) {
        mapViewModel.loadServerDataIfNeeded()
    }

    val currentBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = currentBackStackEntry?.destination?.route

    val currentRegion = uiState.regionHistory.lastOrNull() ?: uiState.rootNavRegion
    val selectedOnlineRegion = mapViewModel.resolveSelectedOnlineRegion()
    val selectedOfflineRegion = mapViewModel.resolveSelectedOfflineRegion()
    var pendingExternalFileOpenState by remember { mutableStateOf(PendingExternalFileOpenState()) }
    var confirmedExternalFileOpenRequestState by remember {
        mutableStateOf<ExternalFileOpenRequest?>(null)
    }

    LaunchedEffect(pendingExternalFileOpenRequest?.requestToken) {
        pendingExternalFileOpenState = enqueuePendingExternalFileOpenRequest(
            state = pendingExternalFileOpenState,
            request = pendingExternalFileOpenRequest,
        )
    }

    LaunchedEffect(
        pendingExternalFileOpenState.pendingRequest?.requestToken,
        user?.id,
        uiState.rootNavRegion?.id,
    ) {
        val gateResult = advancePendingExternalFileOpenGate(
            state = pendingExternalFileOpenState,
            userId = user?.id,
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

    fun dismissPendingExternalFileOpenRequest() {
        pendingExternalFileOpenState =
            clearPendingExternalFileOpenRequest(pendingExternalFileOpenState)
    }

    fun acceptPendingExternalFileOpenRequest() {
        val confirmResult = confirmPendingExternalFileOpenRequest(pendingExternalFileOpenState)
        pendingExternalFileOpenState = confirmResult.state
        confirmedExternalFileOpenRequestState = confirmResult.confirmedRequest
        if (confirmResult.confirmedRequest == null) return
        if (currentRoute != Destination.MAP.route) {
            navController.navigate(Destination.MAP.route) {
                launchSingleTop = true
            }
        }
    }

    MaplibreComposeTheme(activeColorPreset = mapUiPreferences.activeColorPreset) {
        Scaffold { contentPadding ->
            if (currentRoute == Destination.MAP.route) {
                MapScreen(
                    mapViewModel = mapViewModel,
                    onlineRegion = selectedOnlineRegion,
                    offlineRegion = selectedOfflineRegion,
                    baseMapStyles = uiState.baseMapStyles,
                    hasServerConnectionIssue = uiState.hasServerConnectionIssue,
                    regionNavigationNonce = uiState.regionNavigationNonce,
                    user = user,
                    onSignOut = onSignOut,
                    onBackToMainMenu = {
                        mapViewModel.onSelectedMainTabChange(uiState.mapReturnTab)
                        navController.navigate(Destination.MAIN_MENU.route) {
                            popUpTo(Destination.MAP.route) { inclusive = true }
                            launchSingleTop = true
                        }
                    },
                    backNavigationEnabled = true,
                    mapUiPreferences = mapUiPreferences,
                    pendingExternalFileOpenRequest = confirmedExternalFileOpenRequestState,
                    onPendingExternalFileOpenRequestSucceeded = {
                        navController.navigate(Destination.MAP.route) {
                            launchSingleTop = true
                        }
                    },
                    onPendingExternalFileOpenRequestConsumed = { requestToken ->
                        confirmedExternalFileOpenRequestState =
                            consumeConfirmedExternalFileOpenRequest(
                                confirmedRequest = confirmedExternalFileOpenRequestState,
                                requestToken = requestToken,
                            )
                    },
                    modifier = Modifier.padding(contentPadding),
                )
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(contentPadding)
                        .background(AppDarkGray),
                )
            }
            NavHost(navController = navController, startDestination = startDestination.route) {
                composable(Destination.MAP.route) {}
                composable(Destination.MAIN_MENU.route) {
                    MainMenuScreen(
                        modifier = Modifier.padding(contentPadding),
                        selectedTab = uiState.selectedMainMenuTab,
                        onSelectedTabChange = mapViewModel::onSelectedMainTabChange,
                        currentRegion = currentRegion,
                        regionHistoryCount = uiState.regionHistoryNames.size,
                        rootNavRegion = uiState.rootNavRegion,
                        offlineRegions = uiState.offlineRegions,
                        hasServerConnectionIssue = uiState.hasServerConnectionIssue,
                        isLoadingInitial = uiState.isLoadingInitial,
                        isRefreshingRegions = uiState.isRefreshingRegions,
                        onRefreshPulled = { mapViewModel.refreshServerData() },
                        onOnlineRegionClicked = { region ->
                            mapViewModel.onOnlineRegionClicked(region)
                            if (region.subRegions.isEmpty()) {
                                mapViewModel.onMapReturnTabChange(MAIN_MENU_TAB_REGIONS)
                                navController.navigate(Destination.MAP.route) {
                                    launchSingleTop = true
                                }
                            }
                        },
                        onOfflineRegionClicked = { region ->
                            mapViewModel.onOfflineRegionClicked(region)
                            mapViewModel.onMapReturnTabChange(MAIN_MENU_TAB_DOWNLOADED)
                            navController.navigate(Destination.MAP.route) { launchSingleTop = true }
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
                        userId = user?.id,
                        userEmail = user?.email,
                        onSubmitFeedback = { userId, name, email, feedback ->
                            submitFeedback(
                                httpClient = mapViewModel.getHttpClient(),
                                userId = userId,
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
                        onSignOut = onSignOut,
                    )
                }
            }
        }
        val activeExternalFileOpenRequest = pendingExternalFileOpenState.pendingRequest
        if (pendingExternalFileOpenState.showConfirmDialog && activeExternalFileOpenRequest != null) {
            ExternalFileOpenConfirmDialog(
                request = activeExternalFileOpenRequest,
                onConfirm = ::acceptPendingExternalFileOpenRequest,
                onDismiss = ::dismissPendingExternalFileOpenRequest,
            )
        }
    }
}

private const val MAIN_MENU_TAB_REGIONS = "REGIONS"
private const val MAIN_MENU_TAB_DOWNLOADED = "DOWNLOADED"
private const val MAIN_MENU_TAB_SETTINGS = "SETTINGS"

private data class MainMenuTab(
    val key: String,
    val label: String,
)

private val MAIN_MENU_TABS = listOf(
    MainMenuTab(MAIN_MENU_TAB_REGIONS, "Regions"),
    MainMenuTab(MAIN_MENU_TAB_DOWNLOADED, "Downloaded"),
    MainMenuTab(MAIN_MENU_TAB_SETTINGS, "Settings"),
)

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
    selectedTab: String,
    onSelectedTabChange: (String) -> Unit,
    currentRegion: NavRegion?,
    regionHistoryCount: Int,
    rootNavRegion: NavRegion?,
    offlineRegions: List<OfflineRegionItem>,
    hasServerConnectionIssue: Boolean,
    isLoadingInitial: Boolean,
    isRefreshingRegions: Boolean,
    onRefreshPulled: suspend () -> Unit,
    onOnlineRegionClicked: (NavRegion) -> Unit,
    onOfflineRegionClicked: (OfflineRegionItem) -> Unit,
    onRenameOfflineRegion: suspend (OfflineRegionItem, String) -> Unit,
    onDeleteOfflineRegion: (OfflineRegionItem) -> Unit,
    onBackClick: () -> Unit,
    actionDockPosition: ActionDockPosition,
    onActionDockPositionChange: (ActionDockPosition) -> Unit,
    activeColorPreset: ActiveColorPreset,
    onActiveColorPresetChange: (ActiveColorPreset) -> Unit,
    userId: String?,
    userEmail: String?,
    onSubmitFeedback: suspend (userId: String, name: String?, email: String?, feedback: String) -> Unit,
    currentServerBaseUrl: String,
    onApplyServerBaseUrl: (String) -> Unit,
    onResetServerBaseUrl: () -> Unit,
    onSignOut: () -> Unit,
) {
    val currentTab = MAIN_MENU_TABS.firstOrNull { it.key == selectedTab }
        ?: MAIN_MENU_TABS.first()
    val coroutineScope = rememberCoroutineScope()
    var pendingOfflineRegionRename by remember {
        mutableStateOf<OfflineRegionItem?>(null)
    }
    var renameOfflineRegionName by rememberSaveable { mutableStateOf("") }

    Scaffold(
        modifier = modifier,
        bottomBar = {
            NavigationBar {
                MAIN_MENU_TABS.forEach { tab ->
                    NavigationBarItem(
                        selected = currentTab.key == tab.key,
                        onClick = { onSelectedTabChange(tab.key) },
                        icon = {},
                        label = { Text(tab.label) },
                        colors = NavigationBarItemDefaults.colors(
                            indicatorColor = MaterialTheme.colorScheme.primary,
                            selectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        ),
                    )
                }
            }
        },
    ) { innerPadding ->
        when (currentTab.key) {
            MAIN_MENU_TAB_REGIONS -> {
                RegionNavigationList(
                    modifier = Modifier.padding(innerPadding),
                    currentRegion = currentRegion,
                    regionHistoryCount = regionHistoryCount,
                    hasServerConnectionIssue = hasServerConnectionIssue,
                    isLoadingInitial = isLoadingInitial,
                    isRefreshing = isRefreshingRegions,
                    rootNavRegion = rootNavRegion,
                    onRefreshPulled = onRefreshPulled,
                    onRegionClick = onOnlineRegionClicked,
                    onOpenInMap = {},
                    onBackClick = onBackClick,
                )
            }

            MAIN_MENU_TAB_DOWNLOADED -> {
                SavedRegionsScreen(
                    regions = offlineRegions,
                    modifier = Modifier.padding(innerPadding),
                    onRegionClicked = onOfflineRegionClicked,
                    onRegionRenameRequested = { region ->
                        pendingOfflineRegionRename = region
                        renameOfflineRegionName = region.userLabel
                    },
                    pendingRegionRename = pendingOfflineRegionRename,
                    renameRegionName = renameOfflineRegionName,
                    onRenameRegionNameChange = { renameOfflineRegionName = it },
                    onDismissRegionRename = {
                        pendingOfflineRegionRename = null
                        renameOfflineRegionName = ""
                    },
                    onConfirmRegionRename = {
                        val region = pendingOfflineRegionRename
                        val trimmedName = renameOfflineRegionName.trim()
                        if (region != null && trimmedName.isNotEmpty()) {
                            coroutineScope.launch {
                                runCatching {
                                    onRenameOfflineRegion(region, trimmedName)
                                }.onSuccess {
                                    pendingOfflineRegionRename = null
                                    renameOfflineRegionName = ""
                                }.onFailure { exception ->
                                    Log.e(
                                        MAP_SCREEN_TAG,
                                        "Failed to rename offline region ${region.id}",
                                        exception,
                                    )
                                }
                            }
                        }
                    },
                    onRegionDeleted = onDeleteOfflineRegion,
                )
            }

            MAIN_MENU_TAB_SETTINGS -> {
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
                    onSignOut = onSignOut,
                    modifier = Modifier.padding(innerPadding),
                )
            }
        }
    }
}
