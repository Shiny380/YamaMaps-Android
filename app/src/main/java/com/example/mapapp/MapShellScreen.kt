package com.example.mapapp

import android.util.Log
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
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
import com.example.mapapp.auth.User
import com.example.mapapp.ui.theme.ActiveColorPreset
import com.example.mapapp.ui.theme.AppDarkGray
import com.example.mapapp.ui.theme.MaplibreComposeTheme
import com.example.mapapp.utils.MapUiPreferencesStore
import com.example.mapapp.utils.getCurrentServerBaseUrl
import com.example.mapapp.utils.resetDebugServerBaseUrlOverride
import com.example.mapapp.utils.setDebugServerBaseUrlOverride
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(user: User?, onSignOut: () -> Unit) {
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
                                mapViewModel.onMapReturnTabChange(MainMenuTab.REGIONS.name)
                                navController.navigate(Destination.MAP.route) {
                                    launchSingleTop = true
                                }
                            }
                        },
                        onOfflineRegionClicked = { region ->
                            mapViewModel.onOfflineRegionClicked(region)
                            mapViewModel.onMapReturnTabChange(MainMenuTab.DOWNLOADED.name)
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
    }
}

private enum class MainMenuTab(val label: String) {
    REGIONS("Regions"),
    DOWNLOADED("Downloaded"),
    SETTINGS("Settings"),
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
    val currentTab = MainMenuTab.entries.firstOrNull { it.name == selectedTab }
        ?: MainMenuTab.REGIONS
    val coroutineScope = rememberCoroutineScope()
    var pendingOfflineRegionRename by remember {
        mutableStateOf<OfflineRegionItem?>(null)
    }
    var renameOfflineRegionName by rememberSaveable { mutableStateOf("") }

    Scaffold(
        modifier = modifier,
        bottomBar = {
            NavigationBar {
                MainMenuTab.entries.forEach { tab ->
                    NavigationBarItem(
                        selected = currentTab == tab,
                        onClick = { onSelectedTabChange(tab.name) },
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
        when (currentTab) {
            MainMenuTab.REGIONS -> {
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

            MainMenuTab.DOWNLOADED -> {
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

            MainMenuTab.SETTINGS -> {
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
