package com.example.mapapp

import android.annotation.SuppressLint
import android.content.Context
import android.location.Location
import android.net.Uri
import android.os.Parcelable
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.util.Log
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SheetState
import androidx.compose.material3.Slider
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.mapapp.auth.SuperTokensAuthInterceptor
import com.example.mapapp.auth.SuperTokensRefreshAuthenticator
import com.example.mapapp.auth.User
import com.example.mapapp.auth.UserManager
import com.example.mapapp.draw.CanvasDraft
import com.example.mapapp.draw.CanvasPickerSheet
import com.example.mapapp.draw.CanvasRepository
import com.example.mapapp.draw.CanvasSaveDialog
import com.example.mapapp.draw.DrawMode
import com.example.mapapp.draw.DrawingCanvasOverlay
import com.example.mapapp.draw.DrawingCanvasState
import com.example.mapapp.draw.DrawingGestureOverlay
import com.example.mapapp.draw.DrawingPalette
import com.example.mapapp.draw.SavedCanvas
import com.example.mapapp.draw.resolveCanvasIdForSave
import com.example.mapapp.ui.theme.ActiveColorPreset
import com.example.mapapp.ui.theme.AppDarkGray
import com.example.mapapp.ui.theme.MaplibreComposeTheme
import com.example.mapapp.utils.MapLibreFusedLocationProviderImplCustom
import com.example.mapapp.utils.MapUiPreferencesStore
import com.example.mapapp.utils.calculateTileCount
import com.example.mapapp.utils.checkLocationPermissions
import com.example.mapapp.utils.createNewPolygon
import com.example.mapapp.utils.buildFilteredStyleJson
import com.example.mapapp.utils.getAvailableRegionsURL
import com.example.mapapp.utils.getBaseStylesURL
import com.example.mapapp.utils.isCoordinateInsideBounds
import com.example.mapapp.utils.getStyleIdFromURL
import com.example.mapapp.utils.getStyleURL
import com.example.mapapp.utils.locationPermissions
import com.example.mapapp.utils.rememberLocationPermissionLauncher
import com.example.mapapp.utils.rotatePolygon
import com.example.mapapp.utils.saveOfflineStyleJson
import com.example.mapapp.utils.verticesToBounds
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.parcelize.Parcelize
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONException
import org.json.JSONObject
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.location.LocationComponentActivationOptions
import org.maplibre.android.location.engine.LocationEngineCallback
import org.maplibre.android.location.engine.LocationEngineResult
import org.maplibre.android.location.modes.CameraMode
import org.maplibre.android.location.modes.RenderMode
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.offline.OfflineRegion
import org.maplibre.android.style.layers.PropertyFactory
import org.ramani.compose.CameraPosition
import org.ramani.compose.Circle
import org.ramani.compose.LocationPriority
import org.ramani.compose.LocationRequestProperties
import org.ramani.compose.LocationStyling
import org.ramani.compose.MapLibre
import org.ramani.compose.Polygon
import org.ramani.compose.UiSettings
import org.ramani.compose.rememberMapViewWithLifecycle
import java.io.File
import java.net.URI


enum class MapActivityState {
    DEFAULT, CREATE_REGION, DRAW
}

enum class CameraModeCustom {
    NONE, TRACKING, TRACKING_COMPASS
}

enum class ActionDockPosition {
    BOTTOM_RIGHT, BOTTOM_LEFT
}

data class MapUiPreferences(
    val actionDockPosition: ActionDockPosition = ActionDockPosition.BOTTOM_RIGHT,
    val activeColorPreset: ActiveColorPreset = ActiveColorPreset.SKY_BLUE,
)

val MapUiPreferencesSaver = listSaver<MapUiPreferences, String>(
    save = { preferences ->
        listOf(
            preferences.actionDockPosition.name,
            preferences.activeColorPreset.name,
        )
    },
    restore = { values ->
        MapUiPreferences(
            actionDockPosition = values.firstOrNull()?.let { value ->
                ActionDockPosition.entries.firstOrNull { it.name == value }
            } ?: ActionDockPosition.BOTTOM_RIGHT,
            activeColorPreset = values.getOrNull(1)?.let { value ->
                ActiveColorPreset.entries.firstOrNull { it.name == value }
            } ?: ActiveColorPreset.SKY_BLUE,
        )
    },
)

@Parcelize
data class MapStyle(
    val id: String, val label: String
) : Parcelable

@Parcelize
data class TileSource(
    val id: String,
    val label: String,
    val isRaster: Boolean = false,
    val layers: MutableList<LayerProps>
) : Parcelable

@Parcelize
data class LayerGroup(
    val id: String,
    val label: String,
    var isRaster: Boolean = false,
    val layers: MutableList<LayerProps>,
    var visible: Boolean = false,
    var opacity: Float = 0.6f
) : Parcelable

@Parcelize
data class LayerProps(
    val id: String,
) : Parcelable

data class TilesetEnabled(val tileSource: TileSource, var enabled: Boolean)


const val MAP_LAYER_NAME_BASE = "base"
const val DEFAULT_MAP_STYLE = "asset://defaultstyle.json"
private const val MAP_SCREEN_TAG = "MapScreen"


@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(user: User?, onSignOut: () -> Unit) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    var mapUiPreferences by rememberSaveable(stateSaver = MapUiPreferencesSaver) {
        mutableStateOf(MapUiPreferences())
    }

    LaunchedEffect(context) {
        MapUiPreferencesStore.preferencesFlow(context).collect { persistedPreferences ->
            mapUiPreferences = persistedPreferences
        }
    }

    MaplibreComposeTheme(activeColorPreset = mapUiPreferences.activeColorPreset) {
        var baseMapStyles by remember {
            mutableStateOf<List<MapStyle>?>(emptyList())
        }
        var rootNavRegion by remember { mutableStateOf<NavRegion?>(null) }
        val offlineManager = remember { mutableStateOf<OfflineRegionManager?>(null) }
        val navController = rememberNavController()
        val startDestination = Destination.MAIN_MENU
        var onlineRegion by remember { mutableStateOf<NavRegion?>(null) }
        var offlineRegion by remember { mutableStateOf<OfflineRegion?>(null) }
        val httpClient = remember {
            OkHttpClient.Builder()
                .addInterceptor(SuperTokensAuthInterceptor())
                .authenticator(SuperTokensRefreshAuthenticator())
                .build()
        }

        val loadServerData: suspend () -> Unit = {
            Log.d("yeet", "!!!!!!!!!!!!!!!!! LOADING SERVER DATA")
            try {
                val (styles, parsedRegion) = withContext(Dispatchers.IO) {
                    val stylesUrl = getBaseStylesURL("") // ID is not used in the implementation
                    Log.d("MapScreen", "Fetching base map styles from: $stylesUrl")
                    val stylesRequest = Request.Builder().url(stylesUrl).build()

                    val styles = httpClient.newCall(stylesRequest).execute().use { response ->
                        if (!response.isSuccessful) {
                            throw Exception("Failed to fetch base map styles: ${response.code}")
                        }

                        val body = response.body?.string()
                            ?: throw Exception("Empty response body for base map styles")

                        val jsonArray = org.json.JSONArray(body)
                        List(jsonArray.length()) { i ->
                            val jsonObject = jsonArray.getJSONObject(i)
                            val id = jsonObject.getString("id")
                            val name = jsonObject.getString("name")
                            MapStyle(id, name)
                        }
                    }

                    val parsedRegion = try {
                        val availableRegionsUrl = getAvailableRegionsURL()
                        Log.d("MapScreen", "Fetching available regions from: $availableRegionsUrl")
                        val regionsRequest = Request.Builder().url(availableRegionsUrl).build()
                        httpClient.newCall(regionsRequest).execute().use { response ->
                            if (!response.isSuccessful) {
                                throw Exception("Failed to fetch available_regions: ${response.code}")
                            }
                            val body = response.body?.string()
                                ?: throw Exception("Empty response body for available_regions")
                            parseNavRegion(JSONObject(body))
                                ?: throw Exception("Failed to parse available_regions")
                        }
                    } catch (e: Exception) {
                        Log.e("MapScreen", "Failed to load available regions", e)
                        null
                    }

                    styles to parsedRegion
                }

                baseMapStyles = styles
                rootNavRegion = parsedRegion
            } catch (e: Exception) {
                Log.w("MapScreen", "Failed to load base map styles", e)
            }
        }

        // Persist region history
        val currentBackStackEntry by navController.currentBackStackEntryAsState()
        val currentRoute = currentBackStackEntry?.destination?.route
        var selectedMainMenuTab by rememberSaveable { mutableStateOf(MainMenuTab.REGIONS.name) }
        var mapReturnTab by rememberSaveable { mutableStateOf(MainMenuTab.REGIONS.name) }
        var regionNavigationNonce by rememberSaveable { mutableIntStateOf(0) }
        val regionHistory = if (rootNavRegion != null) {
            rememberSaveable(
                rootNavRegion?.id,
                saver = listSaver(
                    save = { history -> history.map { it.name } },
                    restore = { names ->
                        val allRegions = flattenRegions(rootNavRegion!!)
                        val restored = names.mapNotNull { name ->
                            allRegions.find { it.name == name }
                        }
                        if (restored.isEmpty()) mutableStateListOf(rootNavRegion!!) else mutableStateListOf(
                            *restored.toTypedArray()
                        )
                    }
                )
            ) {
                mutableStateListOf(rootNavRegion!!)
            }
        } else {
            null
        }

        Scaffold { contentPadding ->
            MapScreen(
                offlineManager = offlineManager,
                onlineRegion = onlineRegion,
                offlineRegion = offlineRegion,
                baseMapStyles = baseMapStyles,
                regionNavigationNonce = regionNavigationNonce,
                user = user,
                onSignOut,
                httpClient,
                onBackToMainMenu = {
                    selectedMainMenuTab = mapReturnTab
                    navController.navigate(Destination.MAIN_MENU.route) {
                        popUpTo(Destination.MAP.route) {
                            inclusive = true
                        }
                        launchSingleTop = true
                    }
                },
                backNavigationEnabled = currentRoute == Destination.MAP.route,
                mapUiPreferences = mapUiPreferences,
                modifier = Modifier.padding(contentPadding),
            )
            if (currentRoute != Destination.MAP.route) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(contentPadding)
                        .background(AppDarkGray)
                        .clickable(
                            interactionSource = null, indication = null, onClick = {})
                )
            }
            NavHost(
                navController = navController, startDestination = startDestination.route
            ) {
                composable(Destination.MAP.route) {}
                composable(Destination.MAIN_MENU.route) {
                    MainMenuScreen(
                        modifier = Modifier.padding(contentPadding),
                        selectedTab = selectedMainMenuTab,
                        onSelectedTabChange = { selectedMainMenuTab = it },
                        regionHistory = regionHistory,
                        rootNavRegion = rootNavRegion,
                        offlineManager = offlineManager.value,
                        onRefreshPulled = loadServerData,
                        onOnlineRegionClicked = { region ->
                            if (region.subRegions.isEmpty()) {
                                offlineRegion = null
                                onlineRegion = region
                                regionNavigationNonce += 1
                                mapReturnTab = MainMenuTab.REGIONS.name
                                navController.navigate(Destination.MAP.route) {
                                    launchSingleTop = true
                                }
                            } else {
                                regionHistory?.add(region)
                            }
                        },
                        onOfflineRegionClicked = { region ->
                            onlineRegion = null
                            offlineRegion = region.layers.firstOrNull()
                            regionNavigationNonce += 1
                            mapReturnTab = MainMenuTab.DOWNLOADED.name
                            navController.navigate(Destination.MAP.route) {
                                launchSingleTop = true
                            }
                        },
                        onBackClick = {
                            if ((regionHistory?.size ?: 0) > 1) {
                                regionHistory?.removeLastOrNull()
                            }
                        },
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
                                        "MapScreen",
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
                                        "MapScreen",
                                        "Failed to persist active color preference",
                                        exception,
                                    )
                                }
                            }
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
    regionHistory: MutableList<NavRegion>?,
    rootNavRegion: NavRegion?,
    offlineManager: OfflineRegionManager?,
    onRefreshPulled: suspend () -> Unit,
    onOnlineRegionClicked: (NavRegion) -> Unit,
    onOfflineRegionClicked: (OfflineRegionLayerGroup) -> Unit,
    onBackClick: () -> Unit,
    actionDockPosition: ActionDockPosition,
    onActionDockPositionChange: (ActionDockPosition) -> Unit,
    activeColorPreset: ActiveColorPreset,
    onActiveColorPresetChange: (ActiveColorPreset) -> Unit,
    onSignOut: () -> Unit,
) {
    val currentTab = MainMenuTab.entries.firstOrNull { it.name == selectedTab }
        ?: MainMenuTab.REGIONS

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
                    currentRegion = regionHistory?.lastOrNull(),
                    regionHistory = regionHistory,
                    rootNavRegion = rootNavRegion,
                    onRefreshPulled = onRefreshPulled,
                    onRegionClick = onOnlineRegionClicked,
                    onOpenInMap = {},
                    onBackClick = onBackClick,
                )
            }

            MainMenuTab.DOWNLOADED -> {
                SavedRegionsScreen(
                    offlineManager = offlineManager,
                    modifier = Modifier.padding(innerPadding),
                    onRegionClicked = onOfflineRegionClicked,
                )
            }

            MainMenuTab.SETTINGS -> {
                SettingsScreen(
                    actionDockPosition = actionDockPosition,
                    onActionDockPositionChange = onActionDockPositionChange,
                    activeColorPreset = activeColorPreset,
                    onActiveColorPresetChange = onActiveColorPresetChange,
                    onSignOut = onSignOut,
                    modifier = Modifier.padding(innerPadding),
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@SuppressLint("MissingPermission")
@Composable
fun MapScreen(
    offlineManager: MutableState<OfflineRegionManager?>,
    onlineRegion: NavRegion?,
    offlineRegion: OfflineRegion?,
    baseMapStyles: List<MapStyle>?,
    regionNavigationNonce: Int,
    user: User?,
    onSignOut: () -> Unit,
    httpClient: OkHttpClient,
    onBackToMainMenu: () -> Unit,
    backNavigationEnabled: Boolean = true,
    mapUiPreferences: MapUiPreferences = MapUiPreferences(),
    modifier: Modifier = Modifier
) {
    BackHandler(enabled = backNavigationEnabled) {
        onBackToMainMenu()
    }
    val thisContext = LocalContext.current
    DisposableEffect(onSignOut) {
        UserManager.addUnauthorizedListener(onSignOut)
        onDispose {
            UserManager.removeUnauthorizedListener(onSignOut)
        }
    }

    // fetch the available styles from server
    var styleBuilder by remember {
        mutableStateOf(
            Style.Builder().fromUri(DEFAULT_MAP_STYLE)
        )
    }
    var currentMapStyle by remember { mutableStateOf<MapStyle?>(null) }
    var offlineRegionStyleId by remember { mutableStateOf<String?>(null) }

    var tileSettings by rememberSaveable { mutableStateOf(emptyMap<String, TileSource>()) }
    var layerGroups by rememberSaveable { mutableStateOf(emptyMap<String, LayerGroup>()) }

    LaunchedEffect(currentMapStyle) {
        currentMapStyle?.let { mapStyle ->
            val newStyleUri = getStyleURL(mapStyle.id)
            if (styleBuilder.uri != newStyleUri) {
                // TODO: fix this behaviour for offline styles
//                styleBuilder = Style.Builder().fromUri(newStyleUri)
            }
        }
    }

    val mapView: MapView = rememberMapViewWithLifecycle()
    val mapLibreMap = remember { mutableStateOf<MapLibreMap?>(null) }
    val actionDockAlignment =
        if (mapUiPreferences.actionDockPosition == ActionDockPosition.BOTTOM_LEFT) Alignment.BottomStart else Alignment.BottomEnd
    val userLocation = rememberSaveable { mutableStateOf(Location(null)) }
    val locationEngine = remember { MapLibreFusedLocationProviderImplCustom(thisContext) }
    val locationRequestProperties = rememberSaveable {
        mutableStateOf(
            LocationRequestProperties(
                priority = LocationPriority.PRIORITY_HIGH_ACCURACY,
                interval = 750,
            )
        )
    }
    val locationStyling = LocationStyling(
        enablePulse = true,
        pulseColor = Color.Yellow.value.toInt(),
    )
    val compassBearing by rememberCompassBearing()

    var locationEnabled by rememberSaveable { mutableStateOf(false) }
    val defaultCameraPosition = CameraPosition(
        target = LatLng(
            -36.4560494, 148.2636783
        ), zoom = 9.0
    )
    val cameraPosition = rememberSaveable { mutableStateOf(defaultCameraPosition) }
    var cameraPositionDebug by remember { mutableStateOf(cameraPosition.value) }
    val cameraModeCustom = rememberSaveable { mutableStateOf(CameraModeCustom.NONE) }
    val cameraMode = rememberSaveable { mutableIntStateOf(CameraMode.NONE) }
    val renderMode = rememberSaveable { mutableIntStateOf(RenderMode.COMPASS) }
    fun resetLocationTrackingState() {
        cameraModeCustom.value = CameraModeCustom.NONE
        cameraMode.intValue = CameraMode.NONE
        locationEnabled = false
    }
    fun getActiveRegionBounds(): LatLngBounds? = onlineRegion?.bounds ?: offlineRegion?.definition?.bounds
    fun isUserLocationInsideActiveRegion(location: Location): Boolean {
        val bounds = getActiveRegionBounds() ?: return true
        return isCoordinateInsideBounds(location.latitude, location.longitude, bounds)
    }
    fun notifyLocationOutsideRegion() {
        Toast.makeText(
            thisContext,
            thisContext.getString(R.string.location_outside_region_tracking_disabled),
            Toast.LENGTH_SHORT
        ).show()
    }

    DisposableEffect(mapView) {
        mapView.getMapAsync { map ->
            mapLibreMap.value = map
            if (offlineManager.value == null) {
                offlineManager.value = OfflineRegionManager(thisContext.applicationContext).also { manager ->
                    manager.initOfflineRegions()
                }
            }
            map.addOnCameraIdleListener {
                if (cameraModeCustom.value == CameraModeCustom.TRACKING && map.cameraPosition.target!!.latitude != userLocation.value.latitude) cameraModeCustom.value =
                    CameraModeCustom.NONE
            }

            map.addOnCameraMoveListener {
                cameraPositionDebug = CameraPosition(
                    map.cameraPosition.target,
                    map.cameraPosition.zoom,
                    map.cameraPosition.tilt,
                    map.cameraPosition.bearing
                )
            }
        }
        onDispose {
            mapLibreMap.value = null
        }
    }

    val permissionLauncher = rememberLocationPermissionLauncher(onAccess = {
        if (locationEnabled) {
            Log.d("MapScreen", "Location Allowed returning early")
            return@rememberLocationPermissionLauncher
        }
        locationEnabled = true
        locationEngine.getLastLocation(object : LocationEngineCallback<LocationEngineResult?> {
            override fun onSuccess(result: LocationEngineResult?) {
                result?.lastLocation?.let { newLocation ->
                    Log.d("MapScreen", "Last location: $newLocation")
                    userLocation.value = newLocation
                    if (!isUserLocationInsideActiveRegion(newLocation)) {
                        notifyLocationOutsideRegion()
                        resetLocationTrackingState()
                        return
                    }
                    setNextCameraMode(
                        cameraModeCustom, cameraMode, cameraPosition, userLocation.value
                    )

                    mapView.getMapAsync { map ->
                        Log.d("MapScreen", "Checking Location Cmp Activated")
                        if (map.style == null) return@getMapAsync

                        map.getStyle { style ->
                            val locationComponent = map.locationComponent
                            if (!locationComponent.isLocationComponentActivated) {
                                val options = LocationComponentActivationOptions.builder(
                                    thisContext, style
                                ).build()
                                locationComponent.activateLocationComponent(options)
                                Log.d("MapScreen", "Setting Location Cmp Activated")
                            }

                            Log.d("MapScreen", "End Location Cmp Activated")
                            locationComponent.isLocationComponentEnabled = true
                            locationComponent.cameraMode = CameraMode.TRACKING
                        }
                    }
                }
            }

            override fun onFailure(exception: Exception) {
                Log.d("MapScreen", "Last location error: ${exception.message}")
                resetLocationTrackingState()
                Toast.makeText(
                    thisContext,
                    thisContext.getString(R.string.location_unavailable),
                    Toast.LENGTH_SHORT
                ).show()
            }
        })

        Log.i("MapScreen", "Location permission allowed")
    }, onFailed = { Log.w("MapScreen", "Location permission denied") })

    val downloadRegionSelection = remember { mutableStateOf(RememberRegionSelection()) }
    val canvasRepository = remember(thisContext) {
        CanvasRepository(thisContext.applicationContext)
    }
    val coroutineScope = rememberCoroutineScope()
    val currentUserId = user?.id
    // Freehand strokes can grow without bound, so keep them out of the saved-state Bundle.
    val drawingCanvasState = remember {
        DrawingCanvasState()
    }
    val wipCanvasesByRegion = remember { mutableStateMapOf<String, CanvasDraft>() }
    var savedCanvases by remember { mutableStateOf<List<SavedCanvas>>(emptyList()) }
    var activeRegionId by rememberSaveable { mutableStateOf<String?>(null) }
    var activeRegionName by rememberSaveable { mutableStateOf<String?>(null) }
    var loadedCanvasRegionId by remember { mutableStateOf<String?>(null) }
    var currentCanvasSourceId by rememberSaveable { mutableStateOf<String?>(null) }
    var currentCanvasName by rememberSaveable { mutableStateOf<String?>(null) }
    var showCanvasPicker by rememberSaveable { mutableStateOf(false) }
    var showSaveCanvasDialog by rememberSaveable { mutableStateOf(false) }
    var saveCanvasName by rememberSaveable { mutableStateOf("") }

    val activityState = rememberSaveable { mutableStateOf(MapActivityState.DEFAULT) }
    val layersSheetState = rememberModalBottomSheetState()
    var showLayersSheet by rememberSaveable { mutableStateOf(false) }
    var isDrawingCanvasVisible by rememberSaveable { mutableStateOf(true) }
    var loadedStyleUri by remember { mutableStateOf<String?>(null) }
    var loadedStyleJson by remember { mutableStateOf<String?>(null) }

    fun cacheCurrentDraft(regionId: String? = activeRegionId) {
        regionId ?: return
        wipCanvasesByRegion[regionId] = CanvasDraft(
            sourceCanvasId = currentCanvasSourceId,
            name = currentCanvasName,
            drawings = drawingCanvasState.snapshotDrawings(),
            history = drawingCanvasState.snapshotHistory(),
        )
    }

    fun snapshotCurrentDraft(
        sourceCanvasId: String? = currentCanvasSourceId,
        name: String? = currentCanvasName,
    ): CanvasDraft = CanvasDraft(
        sourceCanvasId = sourceCanvasId,
        name = name,
        drawings = drawingCanvasState.snapshotDrawings(),
        history = drawingCanvasState.snapshotHistory(),
    )

    fun loadDraftForRegion(regionId: String) {
        val draft = wipCanvasesByRegion[regionId] ?: CanvasDraft()
        drawingCanvasState.loadCanvas(
            savedDrawings = draft.drawings,
            historySnapshot = draft.history,
        )
        currentCanvasSourceId = draft.sourceCanvasId
        currentCanvasName = draft.name
    }

    fun enterDrawSession() {
        isDrawingCanvasVisible = true
        if (drawingCanvasState.selectedMode == DrawMode.HAND) {
            drawingCanvasState.setMode(DrawMode.PENCIL)
        }
        activityState.value = MapActivityState.DRAW
    }

    fun beginDrawingForActiveRegion() {
        val regionId = activeRegionId ?: return
        loadDraftForRegion(regionId)
        enterDrawSession()
    }

    fun openCanvasPicker() {
        val regionId = activeRegionId ?: return
        if (activityState.value == MapActivityState.DRAW) {
            cacheCurrentDraft()
        } else if (!wipCanvasesByRegion.containsKey(regionId)) {
            wipCanvasesByRegion[regionId] = CanvasDraft()
        }
        showCanvasPicker = true
    }

    suspend fun refreshSavedCanvases(regionId: String?) {
        val userId = currentUserId
        if (regionId == null || userId == null) {
            savedCanvases = emptyList()
            return
        }
        savedCanvases = canvasRepository.loadCanvases(userId, regionId)
    }

    fun detachDeletedCanvasFromDrafts(
        regionId: String,
        deletedCanvasId: String,
    ) {
        val existingDraft = wipCanvasesByRegion[regionId]
        if (existingDraft?.sourceCanvasId == deletedCanvasId) {
            wipCanvasesByRegion[regionId] = existingDraft.copy(sourceCanvasId = null)
        }

        if (activeRegionId == regionId && currentCanvasSourceId == deletedCanvasId) {
            currentCanvasSourceId = null
            val activeDraft = wipCanvasesByRegion[regionId]
            currentCanvasName = activeDraft?.name ?: currentCanvasName
        }
    }

    LaunchedEffect(onlineRegion, regionNavigationNonce) {
        onlineRegion?.let {
            org.maplibre.android.MapLibre.setConnected(true)
            activeRegionId = it.id
            activeRegionName = it.name
            offlineRegionStyleId = null
            val newStyleUri = getStyleURL(baseMapStyles!!.last().id)
            if (styleBuilder.uri != newStyleUri) {
                styleBuilder = Style.Builder().fromUri(newStyleUri)
            }
            setMapToRegion(mapView, onlineRegion.bounds)
        }
    }

    LaunchedEffect(offlineRegion, regionNavigationNonce) {
        offlineRegion?.let {
            org.maplibre.android.MapLibre.setConnected(false)
            offlineRegionStyleId = null
            Log.d(
                "MapScreen",
                "Switching to offline region id=${it.id}, styleUrl=${it.definition.styleURL}, bounds=${it.definition.bounds}"
            )
            runCatching {
                JSONObject(String(it.metadata))
            }.getOrNull()?.let { metadata ->
                Log.d("MapScreen", "Offline region metadata: $metadata")
                activeRegionId = metadata.optString("region_id").ifBlank { activeRegionId }
                if (activeRegionName == null) {
                    activeRegionName = metadata.optString("user_label").ifBlank { null }
                }
                offlineRegionStyleId = metadata.optString("style_id").ifBlank { null }
            }
            val newStyleUri = offlineRegion.definition.styleURL
            if (newStyleUri != null && styleBuilder.uri != newStyleUri) {
                styleBuilder = Style.Builder().fromUri(newStyleUri)
            }
            mapView.getMapAsync { map ->
                map.setOfflineRegionDefinition(offlineRegion.definition)
                offlineRegion.definition.bounds?.let {
                    setMapToRegion(mapView, it)
                }
            }
        }
    }

    LaunchedEffect(activeRegionId) {
        if (loadedCanvasRegionId != activeRegionId) {
            cacheCurrentDraft(loadedCanvasRegionId)
            drawingCanvasState.cancelActiveStroke()
        }
        refreshSavedCanvases(activeRegionId)
        activeRegionId?.let(::loadDraftForRegion) ?: run {
            drawingCanvasState.clear(resetHistory = true)
            currentCanvasSourceId = null
            currentCanvasName = null
        }
        loadedCanvasRegionId = activeRegionId
    }

    val drawUiSettings = remember {
        UiSettings(
            scrollGesturesEnabled = true,
            horizontalScrollGesturesEnabled = true,
            zoomGesturesEnabled = true,
            rotateGesturesEnabled = true,
            quickZoomGesturesEnabled = true,
            tiltGesturesEnabled = true,
            doubleTapGesturesEnabled = true,
        )
    }

    LaunchedEffect(activityState.value) {
        if (activityState.value == MapActivityState.DRAW) {
            showLayersSheet = false
            downloadRegionSelection.value.clear()
        }
        if (activityState.value != MapActivityState.DRAW) {
            cacheCurrentDraft()
            drawingCanvasState.cancelActiveStroke()
        }
    }

    Box(
        modifier = modifier.fillMaxSize()
    ) {
        MapLibre(
            modifier = Modifier.fillMaxSize(),
            mapView = mapView,
            styleBuilder = styleBuilder,
            cameraPosition = cameraPosition.value,
            locationRequestProperties = locationRequestProperties.value,
            locationStyling = locationStyling,
            userLocation = userLocation,
            cameraMode = cameraMode,
            renderMode = renderMode.intValue,
            uiSettings = drawUiSettings,
            httpClient = httpClient,
            onStyleLoaded = { loadedStyle ->
                loadedStyleUri = loadedStyle.uri
                loadedStyleJson = loadedStyle.json
                mapView.getMapAsync { map ->
                    map.getStyle { style ->
                        Log.d(
                            MAP_SCREEN_TAG,
                            "map.getStyle callback: style.uri=${style.uri}, isDefault=${style.uri == DEFAULT_MAP_STYLE}"
                        )
                        if (style.uri != DEFAULT_MAP_STYLE) {
                            if (baseMapStyles != null) {
                                val resolvedStyleId = if (offlineRegion != null) {
                                    offlineRegionStyleId
                                } else {
                                    getStyleIdFromURL(style.uri)
                                }
                                currentMapStyle =
                                    baseMapStyles.find { it.id == resolvedStyleId }
                            }
                            val pair = parseStyleJson(style)
                            tileSettings = pair.first
                            layerGroups = pair.second
                        }
                    }
                }
            }) {
            if (isDrawingCanvasVisible && loadedStyleUri == styleBuilder.uri) {
                DrawingCanvasOverlay(canvasState = drawingCanvasState)
            }

            if (onlineRegion != null && activityState.value == MapActivityState.CREATE_REGION) {
                if (downloadRegionSelection.value.isEmpty()) {
                    val zoom = cameraPosition.value.zoom
                    val center = cameraPosition.value.target
                    downloadRegionSelection.value.vertices.value =
                        createNewPolygon(center!!, zoom!!)
                }
                val startZoom by remember {
                    mutableIntStateOf(
                        cameraPosition.value.zoom?.toInt() ?: 10
                    )
                }
                DownloadRegionSelector(
                    downloadRegionSelection,
                    startZoom,
                    tileSettings,
                    onSave = { selectedTilesets ->
                        val savedDownloadRegion = RegionSelection(downloadRegionSelection.value)
                        val selectedSourceIds = selectedTilesets.map { it.id }
                        Log.d("MapScreen", "Selected tilesets for offline region: $selectedSourceIds")
                        val styleUriForOffline = if (BuildConfig.USE_OFFLINE_FILTERED_STYLE_FILE) {
                            val filteredStyleUri = loadedStyleJson?.let { styleJson ->
                                buildFilteredStyleJson(styleJson, selectedSourceIds.toSet())?.let {
                                    Log.d("MapScreen", "Filtered style json for offline region: $it")
                                    saveOfflineStyleJson(thisContext, onlineRegion.id, it)
                                }
                            }
                            if (filteredStyleUri == null) {
                                // TODO: display error to user
                                error("Unable to create filtered style URI for offline region ${onlineRegion.id}")
                            }
                            filteredStyleUri
                        } else {
                            loadedStyleUri ?: styleBuilder.uri
                        }
                        Log.d(
                            "MapScreen",
                            "Offline region style URI: $styleUriForOffline (useFilteredFile=${BuildConfig.USE_OFFLINE_FILTERED_STYLE_FILE})"
                        )
                        offlineManager.value?.createOfflineRegion(
                            region = savedDownloadRegion,
                            regionId = onlineRegion.id,
                            styleUri = styleUriForOffline,
                            styleId = currentMapStyle?.id ?: getStyleIdFromURL(loadedStyleUri),
                            context = thisContext,
                            selectedSourceIds = selectedSourceIds
                        )
                    },
                    onDismiss = { activityState.value = MapActivityState.DEFAULT })
            }
        }
        if (activityState.value == MapActivityState.DRAW && isDrawingCanvasVisible && loadedStyleUri == styleBuilder.uri) {
            DrawingGestureOverlay(
                mapView = mapView,
                map = mapLibreMap.value,
                canvasState = drawingCanvasState,
                enabled = true,
            )
        }
        CenterMapTargetIndicator()
        Box(
            modifier = Modifier
                .align(actionDockAlignment)
                .padding(16.dp)
        ) {
            when (activityState.value) {
                MapActivityState.DEFAULT -> MapActionDock(
                    dockOnLeft = mapUiPreferences.actionDockPosition == ActionDockPosition.BOTTOM_LEFT,
                    canDraw = activeRegionId != null,
                    canDownloadRegion = onlineRegion != null,
                    onMainMenuClick = {
                        onBackToMainMenu()
                    },
                    onCanvasPickerClick = { openCanvasPicker() },
                    onDrawClick = { beginDrawingForActiveRegion() },
                    onDownloadRegionClick = {
                        if (onlineRegion != null) {
                            activityState.value = MapActivityState.CREATE_REGION
                        } else {
                            Log.w("MapScreen", "Download region is only available for online regions")
                        }
                    },
                    utilityButtons = {
                        DrawingCanvasVisibilityButton(
                            isVisible = isDrawingCanvasVisible,
                            onClick = { isDrawingCanvasVisible = !isDrawingCanvasVisible },
                        )
                        LayerSelectButton(
                            onClick = { showLayersSheet = true }
                        )
                        UserLocationButton(
                            cameraModeCustom = cameraModeCustom.value,
                            onClick = {
                                if (!locationEnabled || !checkLocationPermissions(thisContext)) {
                                    permissionLauncher.launch(locationPermissions)
                                    return@UserLocationButton
                                }

                                if (!isUserLocationInsideActiveRegion(userLocation.value)) {
                                    notifyLocationOutsideRegion()
                                    resetLocationTrackingState()
                                    return@UserLocationButton
                                }
                                setNextCameraMode(
                                    cameraModeCustom,
                                    cameraMode,
                                    cameraPosition,
                                    userLocation.value,
                                )
                            }
                        )
                    },
                )

                MapActivityState.CREATE_REGION -> RegionSelectionFAB(
                    activityState, downloadRegionSelection
                )

                MapActivityState.DRAW -> DrawingPalette(
                    selectedMode = drawingCanvasState.selectedMode,
                    selectedColor = drawingCanvasState.selectedColor,
                    hasCanvasContent = drawingCanvasState.hasCanvasContent,
                    canUndo = drawingCanvasState.canUndo,
                    canRedo = drawingCanvasState.canRedo,
                    canCompleteActiveShape = drawingCanvasState.canCompleteActiveShape,
                    canCancelActiveShape = drawingCanvasState.canCancelActiveShape,
                    isCanvasVisible = isDrawingCanvasVisible,
                    onCanvasVisibilityToggle = {
                        isDrawingCanvasVisible = !isDrawingCanvasVisible
                    },
                    onModeSelected = drawingCanvasState::setMode,
                    onColorSelected = drawingCanvasState::setColor,
                    onOpenCanvasPicker = { openCanvasPicker() },
                    onSave = {
                        saveCanvasName = currentCanvasName.orEmpty()
                        showSaveCanvasDialog = true
                    },
                    onUndo = drawingCanvasState::undo,
                    onRedo = drawingCanvasState::redo,
                    onClear = drawingCanvasState::clear,
                    onCancelActiveShape = drawingCanvasState::cancelActiveStroke,
                    onCompleteActiveShape = drawingCanvasState::finishStroke,
                    onDone = {
                        cacheCurrentDraft()
                        activityState.value = MapActivityState.DEFAULT
                    },
                )
            }
        }
        Card(
            modifier = Modifier
                .padding(8.dp)
                .align(Alignment.TopCenter),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.secondary.copy(alpha = 0.92f),
            ),
        ) {
            Column(
                modifier = Modifier.padding(4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = "%.5f, %.5f, %.2f".format(
                        cameraPositionDebug.target!!.latitude,
                        cameraPositionDebug.target!!.longitude,
                        cameraPositionDebug.zoom!!
                    ),
                    color = Color.White,
                    fontSize = 12.sp,
                )
                Text(
                    text = "${bearingToCardinal(compassBearing)} | %.1f°".format(compassBearing),
                    color = Color.White,
                    fontSize = 12.sp,
                )
                if (activityState.value == MapActivityState.DRAW) {
                    Text(
                        text = currentCanvasName ?: "New / unsaved canvas",
                        color = Color.White,
                        fontSize = 12.sp,
                    )
                }
            }
        }

        if (showLayersSheet) {
            LayerSelection(
                sheetState = layersSheetState,
                onDismiss = {
                    showLayersSheet = false
                    applyLayerSettings(layerGroups, mapView)
                },
                items = layerGroups.map { groupEntry ->
                    LayerGroupItem(source = groupEntry.value) {
                        val group = groupEntry.value
                        var isExpanded by remember { mutableStateOf(false) }
                        var enabled by remember { mutableStateOf(group.visible) }
                        Column {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.Start,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                IconButton(onClick = { isExpanded = !isExpanded }) {
                                    Icon(
                                        imageVector = if (isExpanded) Icons.Default.KeyboardArrowDown else Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                        contentDescription = "Expand/Collapse",
                                        modifier = Modifier.size(24.dp)
                                    )
                                }
                                Text(group.label)
                                Spacer(Modifier.weight(1f))
                                Checkbox(checked = enabled, onCheckedChange = {
                                    group.visible = it
                                    enabled = it
                                })
                            }
                            if (isExpanded) {
                                var opacity by remember { mutableFloatStateOf(group.opacity) }
                                Column {
                                    Text("Opacity")
                                    Slider(
                                        value = opacity, onValueChange = {
                                            group.opacity = it
                                            opacity = it
                                        }, valueRange = 0.0f..1.0f, steps = 20
                                    )
                                }
                            }
                        }
                    }
                },
                baseMaps = baseMapStyles ?: emptyList(),
                selectedBaseMap = currentMapStyle,
                onBaseMapSelected = { newStyle ->
                    currentMapStyle = newStyle
                })
        }
        if (showCanvasPicker) {
            CanvasPickerSheet(
                canvases = savedCanvases,
                currentCanvasId = currentCanvasSourceId,
                regionName = activeRegionName,
                hasWipCanvas = activeRegionId?.let { regionId ->
                    val draft = wipCanvasesByRegion[regionId]
                    draft?.drawings?.isNotEmpty() == true || draft?.sourceCanvasId != null
                } == true,
                onDismiss = { showCanvasPicker = false },
                onNewCanvas = {
                    val regionId = activeRegionId
                    if (regionId != null) {
                        drawingCanvasState.clear(resetHistory = true)
                        currentCanvasSourceId = null
                        currentCanvasName = null
                        wipCanvasesByRegion[regionId] = CanvasDraft()
                        showCanvasPicker = false
                        enterDrawSession()
                    }
                },
                onOpenWipCanvas = {
                    val regionId = activeRegionId
                    if (regionId != null) {
                        loadDraftForRegion(regionId)
                        showCanvasPicker = false
                        enterDrawSession()
                    }
                },
                onCanvasSelected = { savedCanvas ->
                    val regionId = activeRegionId
                    if (regionId != null) {
                        drawingCanvasState.loadCanvas(savedCanvas.drawings)
                        currentCanvasSourceId = savedCanvas.id
                        currentCanvasName = savedCanvas.name
                        wipCanvasesByRegion[regionId] = CanvasDraft(
                            sourceCanvasId = savedCanvas.id,
                            name = savedCanvas.name,
                            drawings = savedCanvas.drawings,
                        )
                        showCanvasPicker = false
                        enterDrawSession()
                    }
                },
                onCanvasDeleteRequested = { savedCanvas ->
                    val regionId = activeRegionId
                    val userId = currentUserId
                    if (regionId != null && userId != null) {
                        coroutineScope.launch {
                            canvasRepository.deleteCanvas(
                                userId = userId,
                                regionId = regionId,
                                canvasId = savedCanvas.id,
                            )
                            detachDeletedCanvasFromDrafts(
                                regionId = regionId,
                                deletedCanvasId = savedCanvas.id,
                            )
                            refreshSavedCanvases(regionId)
                        }
                    }
                },
            )
        }
        if (showSaveCanvasDialog) {
            CanvasSaveDialog(
                canvasName = saveCanvasName,
                onCanvasNameChange = { saveCanvasName = it },
                onDismiss = { showSaveCanvasDialog = false },
                onConfirm = {
                    val regionId = activeRegionId
                    val userId = currentUserId
                    val requestedName = saveCanvasName.trim()
                    if (regionId != null && userId != null && requestedName.isNotEmpty()) {
                        val drawingsToSave = drawingCanvasState.snapshotDrawings()
                        coroutineScope.launch {
                            val savedCanvas = canvasRepository.saveCanvas(
                                userId = userId,
                                regionId = regionId,
                                canvasId = resolveCanvasIdForSave(
                                    currentCanvasId = currentCanvasSourceId,
                                    currentCanvasName = currentCanvasName,
                                    requestedName = requestedName,
                                ),
                                name = requestedName,
                                drawings = drawingsToSave,
                            )
                            currentCanvasSourceId = savedCanvas.id
                            currentCanvasName = savedCanvas.name
                            wipCanvasesByRegion[regionId] = snapshotCurrentDraft(
                                sourceCanvasId = savedCanvas.id,
                                name = savedCanvas.name,
                            )
                            refreshSavedCanvases(regionId)
                            showSaveCanvasDialog = false
                        }
                    }
                },
            )
        }
    }
}

@Composable
private fun CenterMapTargetIndicator() {
    Box(
        modifier = Modifier
            .fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        val crossColor = Color.Black.copy(alpha = 0.88f)
        val armLength = 18.dp
        val armThickness = 2.dp

        CenterCrossArm(
            modifier = Modifier
                .size(width = armLength, height = armThickness)
                .background(crossColor)
        )
        CenterCrossArm(
            modifier = Modifier
                .size(width = armThickness, height = armLength)
                .background(crossColor)
        )
    }
}

@Composable
private fun CenterCrossArm(modifier: Modifier) {
    Box(modifier = modifier)
}

fun parseStyleJson(
    style: Style
): Pair<Map<String, TileSource>, Map<String, LayerGroup>> {
    val styleJson = style.json
    val parsedSources = mutableMapOf<String, TileSource>()
    val parsedGroups = mutableMapOf<String, LayerGroup>()
    val parsedGroupsTmp = mutableMapOf<String, List<String>>()

    fun String.toHumanReadable() = this.replace(Regex("[_-]"), " ").split(" ")
        .joinToString(" ") { it.replaceFirstChar(Char::uppercase) }

    try {
        val rootObject = JSONObject(styleJson)

        val jsonSources = rootObject.getJSONObject("sources")
        for (key in jsonSources.keys()) {
            val source = jsonSources.getJSONObject(key)
            val isRaster = source.getString("type") == "raster"
            parsedSources[key] = TileSource(key, key.toHumanReadable(), isRaster, mutableListOf())
        }

        if (!rootObject.has("layer-groups")) {
            return Pair(parsedSources, parsedGroups)
        }
        val jsonLayerGroups = rootObject.getJSONObject("layer-groups")
        for (key in jsonLayerGroups.keys()) {
            val group = jsonLayerGroups.getJSONObject(key)
            val label = group.getString("label")
            val jsonLayers = group.getJSONArray("layers")
            parsedGroupsTmp[key] = buildList {
                for (i in 0 until jsonLayers.length()) {
                    add(jsonLayers.getString(i))
                }
            }
            parsedGroups[key] = LayerGroup(key, label, false, mutableListOf())
        }

        // parse layers
        val jsonLayers = rootObject.getJSONArray("layers")
        for (i in 0 until jsonLayers.length()) {
            val layer = jsonLayers.getJSONObject(i)

            val sourceName = layer.optString("source")
            if (sourceName.isEmpty()) {
                continue
            }
            val layerSource = parsedSources[sourceName]!!

            val id = layer.getString("id")
            val layerGroupTmp = parsedGroupsTmp.filter { it.value.contains(id) }
            if (layerGroupTmp.isEmpty()) {
                continue
            }
            val layerGroup = parsedGroups[layerGroupTmp.keys.first()]!!

            val layout = layer.optJSONObject("layout")
            val visibility = layout?.optString("visibility") ?: "visible"
            val isVisible = visibility == "visible"
            layerGroup.visible = isVisible // apply every time cause can't hurt...

            var opacity = 0.6f // Default opacity
            val paint = layer.optJSONObject("paint")
            val rasterOpacityJson = paint?.opt("raster-opacity")

            if (rasterOpacityJson is Number) {
                opacity = rasterOpacityJson.toFloat()
            } else if (rasterOpacityJson is JSONObject) {
                rasterOpacityJson.optJSONArray("stops")?.let { stops ->
                    if (stops.length() > 0) {
                        val lastStop = stops.optJSONArray(stops.length() - 1)
                        lastStop?.let {
                            if (it.length() == 2) {
                                // The opacity is the second value in the stop array
                                opacity = it.optDouble(
                                    1, opacity.toDouble()
                                ).toFloat()
                            }
                        }
                    }
                }
            }
            layerGroup.opacity = opacity // apply every time cause can't hurt...

            if (layerSource.isRaster && layerSource.layers.isNotEmpty()) {
                throw Exception("more than one layer for a raster source")
            } else if (layerSource.isRaster) {
                layerGroup.isRaster = true
            }

            layerSource.layers.add(
                LayerProps(
                    id
                )
            )
            layerGroup.layers.add(
                LayerProps(
                    id
                )
            )
        }
    } catch (e: JSONException) {
        Log.e("MapScreen", "Error parsing server style JSON", e)
    }
    val tileSources = parsedSources.filter { it.value.layers.isNotEmpty() }
    val layerGroups = parsedGroups.filter { it.value.layers.isNotEmpty() }
    return Pair(tileSources, layerGroups)
}

data class LayerGroupItem(
    val source: LayerGroup, val content: @Composable () -> Unit
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LayerSelection(
    items: List<LayerGroupItem>,
    sheetState: SheetState,
    onDismiss: () -> Unit = {},
    baseMaps: List<MapStyle>,
    selectedBaseMap: MapStyle?,
    onBaseMapSelected: (MapStyle) -> Unit
) {
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        LazyColumn(
            contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item {
                Text("Base Maps", style = MaterialTheme.typography.titleMedium)
            }
            items(baseMaps) { mapStyle ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onBaseMapSelected(mapStyle) },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(
                        selected = (mapStyle.id == selectedBaseMap?.id),
                        onClick = { onBaseMapSelected(mapStyle) })
                    Text(text = mapStyle.label, modifier = Modifier.padding(start = 8.dp))
                }
            }
            item {
                Text("Layers", style = MaterialTheme.typography.titleMedium)
            }
            itemsIndexed(items) { _, item ->
                item.content()
            }
        }
    }
}

@Composable
fun MapActionDock(
    dockOnLeft: Boolean,
    canDraw: Boolean,
    canDownloadRegion: Boolean,
    onMainMenuClick: () -> Unit,
    onCanvasPickerClick: () -> Unit,
    onDrawClick: () -> Unit,
    onDownloadRegionClick: () -> Unit,
    utilityButtons: @Composable ColumnScope.() -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }

    Column(
        horizontalAlignment = if (dockOnLeft) Alignment.Start else Alignment.End,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (expanded) {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
                ),
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    DockActionButton(
                        icon = R.drawable.iconsearchlist,
                        label = "Main menu",
                        onClick = {
                            onMainMenuClick()
                            expanded = false
                        },
                    )
                    Text(
                        text = "Map tools",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    DockActionButton(
                        icon = R.drawable.iconcanvasfolder,
                        label = "Canvases",
                        enabled = canDraw,
                        onClick = {
                            onCanvasPickerClick()
                            expanded = false
                        },
                    )
                    DockActionButton(
                        iconVector = Icons.Default.Edit,
                        label = "Draw",
                        enabled = canDraw,
                        onClick = {
                            if (canDraw) {
                                onDrawClick()
                            }
                            expanded = false
                        },
                    )
                    DockActionButton(
                        icon = R.drawable.icondownload,
                        label = "Download region",
                        enabled = canDownloadRegion,
                        onClick = {
                            onDownloadRegionClick()
                            expanded = false
                        },
                    )
                }
            }
        }

        if (!expanded) {
            utilityButtons()
        }

        FloatingActionButton(
            onClick = { expanded = !expanded },
            containerColor = MaterialTheme.colorScheme.secondary,
            contentColor = Color.White,
        ) {
            Icon(
                imageVector = if (expanded) Icons.Default.Close else Icons.Default.Menu,
                contentDescription = if (expanded) "Close action dock" else "Open action dock",
            )
        }
    }
}

@Composable
private fun DockActionButton(
    label: String,
    icon: Int? = null,
    iconVector: androidx.compose.ui.graphics.vector.ImageVector? = null,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    FloatingActionButton(
        onClick = { if (enabled) onClick() },
        modifier = Modifier.size(width = 180.dp, height = 44.dp),
        containerColor = MaterialTheme.colorScheme.secondary,
        contentColor = if (enabled) Color.White else Color.LightGray,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (iconVector != null) {
                Icon(
                    imageVector = iconVector,
                    contentDescription = label,
                    modifier = Modifier.requiredSize(18.dp),
                )
            } else if (icon != null) {
                Icon(
                    painter = painterResource(id = icon),
                    contentDescription = label,
                    modifier = Modifier.requiredSize(18.dp),
                )
            }
            Text(text = label, style = MaterialTheme.typography.labelLarge)
        }
    }
}

@Composable
fun DrawingCanvasVisibilityButton(
    isVisible: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    SmallFloatingActionButton(
        onClick = onClick,
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.secondary,
        contentColor = if (isVisible) Color.White else Color.LightGray,
    ) {
        Icon(
            imageVector = if (isVisible) Icons.Default.Visibility else Icons.Default.VisibilityOff,
            contentDescription = if (isVisible) "Hide drawing canvas" else "Show drawing canvas",
            modifier = Modifier.size(24.dp)
        )
    }
}

@Composable
fun UserLocationButton(
    cameraModeCustom: CameraModeCustom, onClick: () -> Unit, modifier: Modifier = Modifier
) {
    val image =
        if (cameraModeCustom == CameraModeCustom.TRACKING_COMPASS) painterResource(id = R.drawable.iconlocationlocked) else painterResource(
            id = R.drawable.iconlocation
        )
    SmallFloatingActionButton(
        onClick = onClick,
        modifier = modifier,
        containerColor =
            if (cameraModeCustom == CameraModeCustom.NONE) {
                MaterialTheme.colorScheme.secondary
            } else {
                MaterialTheme.colorScheme.primary
            },
        contentColor = if (cameraModeCustom == CameraModeCustom.NONE) Color.LightGray else Color.White,
    ) {
        Icon(
            painter = image,
            contentDescription = "Center on user location",
            modifier = Modifier.size(24.dp)
        )
    }
}

@Composable
fun LayerSelectButton(
    onClick: () -> Unit, modifier: Modifier = Modifier
) {
    SmallFloatingActionButton(
        onClick = onClick,
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.secondary,
        contentColor = Color.White,
    ) {
        Icon(
            painter = painterResource(id = R.drawable.iconlayers),
            contentDescription = "Center on user location",
            modifier = Modifier.size(24.dp)
        )
    }
}

@Composable
fun RegionSelectionFAB(
    activityState: MutableState<MapActivityState>,
    regionSelection: MutableState<RememberRegionSelection>
) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.BottomEnd) {
        Column(
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FloatingActionButton(
                onClick = {
                    regionSelection.value.pendingAccept.value = true
                },
                containerColor = Color.Green,
                contentColor = Color.Black,
            ) {
                Icon(
                    imageVector = Icons.Default.Check,
                    contentDescription = "Accept region selection"
                )
            }
            FloatingActionButton(
                onClick = {
                    activityState.value = MapActivityState.DEFAULT
                    regionSelection.value.clear()
                },
                containerColor = Color.Red,
                contentColor = Color.Black,
            ) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = "Cancel region selection"
                )
            }
        }
    }
}

@Composable
fun DownloadRegionSelector(
    region: MutableState<RememberRegionSelection>,
    startZoom: Int,
    tilesets: Map<String, TileSource>,
    onSave: (List<TileSource>) -> Unit,
    onDismiss: () -> Unit
) {
    region.value.vertices.value.forEachIndexed { index, vertex ->
        Circle(
            center = vertex,
            radius = 10.0F,
            color = "Blue",
            zIndex = 1,
            isDraggable = true,
            onCenterDragged = { newCenter ->
                region.value.vertices.value =
                    region.value.vertices.value.toMutableList().apply { this[index] = newCenter }
            })
    }
    Polygon(
        vertices = region.value.vertices.value,
        azimuth = 1.9f,
        isDraggable = true,
//        draggerImageId = R.drawable.icondragcenter,
        fillColor = "Red",
        borderColor = "Red",
        opacity = 0.2f,
        onCenterChanged = { newCenter -> region.value.center.value = newCenter },
        onVerticesChanged = { newVertices -> region.value.vertices.value = newVertices },
        onAzimuthChanged = { newAzimuth ->
            val azimuthDelta = newAzimuth - region.value.azimuth.floatValue
            region.value.vertices.value =
                rotatePolygon(region.value.vertices.value, region.value.center.value, azimuthDelta)
            region.value.azimuth.floatValue = newAzimuth
        })
    if (region.value.pendingAccept.value) {
        SaveDialog(
            region.value,
            startZoom,
            tilesets,
            onSave = { name, minZoom, maxZoom, selectedTilesets ->
                region.value.userLabel = name
                region.value.minZoom.value = minZoom
                region.value.maxZoom.value = maxZoom
                onSave(selectedTilesets)
            },
            onDismiss = {
                region.value.clear()
                onDismiss()
            },
        )
    }
}

@Composable
fun SaveDialog(
    region: RememberRegionSelection,
    startZoom: Int,
    tileSets: Map<String, TileSource>,
    onSave: (String, Double, Double, List<TileSource>) -> Unit,
    onBack: () -> Unit = {},
    onDismiss: () -> Unit,
) {
    var name by remember { mutableStateOf("") }
    var zoom by remember { mutableStateOf(startZoom.toFloat()..16f) }

    var tilesetsSelected by remember {
        mutableStateOf(
            tileSets.map { tileset -> TilesetEnabled(tileset.value, false) })
    }

    var tileCount by remember {
        mutableIntStateOf(
            calculateTileCount(
                verticesToBounds(region.vertices.value),
                zoom.start.toInt(),
                zoom.endInclusive.toInt(),
                tilesetsSelected
            )
        )
    }

    Dialog(onDismissRequest = { onDismiss() }) {
        // Draw a rectangle shape with rounded corners inside the dialog
        Card(
            modifier = Modifier.padding(8.dp),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.Start,
            ) {
                var isExpanded by remember { mutableStateOf(false) }
                TextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Region Name") },
                    modifier = Modifier.padding(4.dp),
                    singleLine = true
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp),
                    horizontalArrangement = Arrangement.Start,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = { isExpanded = !isExpanded }) {
                        Icon(
                            imageVector = if (isExpanded) Icons.Default.KeyboardArrowDown else Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = "Expand/Collapse",
                            modifier = Modifier.size(24.dp)
                        )
                    }
                    Text("Layers")
                }
                if (isExpanded) {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 32.dp),
//                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        items(tilesetsSelected) { tileset ->
                            var enabled by remember { mutableStateOf(tileset.enabled) }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.Start,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(tileset.tileSource.label)
                                Spacer(Modifier.weight(1f))
                                Checkbox(
                                    checked = enabled, onCheckedChange = {
                                        tileset.enabled = it
                                        enabled = it
                                        tileCount = calculateTileCount(
                                            verticesToBounds(region.vertices.value),
                                            zoom.start.toInt(),
                                            zoom.endInclusive.toInt(),
                                            tilesetsSelected
                                        )
                                    })
                            }
                        }
                    }
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(8.dp),
                ) {
                    Text("Zoom:")
                    RangeSlider(
                        value = zoom, onValueChange = { range ->
                            zoom = range
                        }, onValueChangeFinished = {
                            tileCount = calculateTileCount(
                                verticesToBounds(region.vertices.value),
                                zoom.start.toInt(),
                                zoom.endInclusive.toInt(),
                                tilesetsSelected
                            )
                        }, valueRange = 0f..16f, steps = 16
                    )
                }
                Text("Tile count: ~$tileCount")
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp),
                    horizontalArrangement = Arrangement.End,
                ) {
                    TextButton(
                        onClick = { onBack(); onDismiss() },
                        modifier = Modifier.padding(end = 16.dp),
                    ) {
                        Text("Dismiss")
                    }
                    TextButton(
                        onClick = {
                            val finalTilesets =
                                tilesetsSelected.filter { it.enabled }.map { it.tileSource }
                            onSave(
                                name,
                                zoom.start.toDouble(),
                                zoom.endInclusive.toDouble(),
                                finalTilesets
                            ); onDismiss()
                        },
                    ) {
                        Text("Confirm")
                    }
                }
            }
        }
    }
}

enum class Destination(
    val route: String, val label: String, val icon: Int, val contentDescription: String
) {
    MAIN_MENU(
        "main_menu", "Menu", R.drawable.iconsearchlist, "Main menu"
    ),
    MAP("map", "Map", R.drawable.iconmap, "Map"),
}

fun getBoundsFromOfflineRegion(region: OfflineRegionLayerGroup): LatLngBounds {
    val base = region.layers[0]
    val bounds = try {
        val json = JSONObject(String(base.metadata))
        val centerObj = json.optJSONObject("bounds")
        val latN = centerObj?.optDouble("latN", 0.0)
        val lonE = centerObj?.optDouble("lonE", 0.0)
        val latS = centerObj?.optDouble("latS", 0.0)
        val lonW = centerObj?.optDouble("lonW", 0.0)
        LatLngBounds.from(latN!!, lonE!!, latS!!, lonW!!)
    } catch (e: Exception) {
        Log.w("MapScreen", "Error setting map center: ${e.message}")
        LatLngBounds.from(0.0, 0.0, 0.0, 0.0)
    }
    return bounds
}

fun setMapToRegion(mapView: MapView, bounds: LatLngBounds) {
    mapView.getMapAsync { map ->
        map.setLatLngBoundsForCameraTarget(bounds)
        map.setMinZoomPreference(1.0)
        map.moveCamera(
            CameraUpdateFactory.newLatLngBounds(
                bounds, 64 // Padding in pixels
            )
        )
        map.setMinZoomPreference(map.cameraPosition.zoom)
    }
}

fun setNextCameraMode(
    cameraModeCustom: MutableState<CameraModeCustom>,
    cameraMode: MutableIntState,
    cameraPosition: MutableState<CameraPosition>,
    userLocation: Location
) {
    when (cameraModeCustom.value) {
        CameraModeCustom.NONE -> {
            cameraModeCustom.value = CameraModeCustom.TRACKING
            val newCam = CameraPosition(cameraPosition.value)
            newCam.target = LatLng(userLocation.latitude, userLocation.longitude)
            cameraPosition.value = newCam
        }

        CameraModeCustom.TRACKING -> {
            cameraModeCustom.value = CameraModeCustom.TRACKING_COMPASS
            cameraMode.intValue = CameraMode.TRACKING_COMPASS
        }

        else -> {
            cameraModeCustom.value = CameraModeCustom.NONE
            cameraMode.intValue = CameraMode.NONE
            val newCam = CameraPosition(cameraPosition.value)
            newCam.bearing = 0.0
            newCam.target = LatLng(userLocation.latitude, userLocation.longitude)
            cameraPosition.value = newCam
        }
    }
}

private fun bearingToCardinal(bearing: Double): String {
    val normalizedBearing = ((bearing % 360.0) + 360.0) % 360.0
    val cardinalDirections = listOf(
        "N", "NNE", "NE", "ENE",
        "E", "ESE", "SE", "SSE",
        "S", "SSW", "SW", "WSW",
        "W", "WNW", "NW", "NNW"
    )
    val index = ((normalizedBearing + 11.25) / 22.5).toInt() % cardinalDirections.size
    return cardinalDirections[index]
}

@Composable
private fun rememberCompassBearing(): MutableState<Double> {
    val context = LocalContext.current
    val compassBearing = remember { mutableStateOf(0.0) }

    DisposableEffect(context) {
        val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val rotationSensor = sensorManager?.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
        if (sensorManager == null || rotationSensor == null) {
            onDispose { }
        } else {
            val rotationMatrix = FloatArray(9)
            val orientationAngles = FloatArray(3)
            val listener = object : SensorEventListener {
                override fun onSensorChanged(event: SensorEvent?) {
                    val values = event?.values ?: return
                    SensorManager.getRotationMatrixFromVector(rotationMatrix, values)
                    SensorManager.getOrientation(rotationMatrix, orientationAngles)
                    val azimuthDeg = Math.toDegrees(orientationAngles[0].toDouble())
                    val normalized = (azimuthDeg + 360.0) % 360.0
                    compassBearing.value = normalized
                }

                override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
            }

            sensorManager.registerListener(
                listener,
                rotationSensor,
                SensorManager.SENSOR_DELAY_UI
            )

            onDispose {
                sensorManager.unregisterListener(listener)
            }
        }
    }

    return compassBearing
}

fun applyLayerSettings(
    settings: Map<String, LayerGroup>, mapView: MapView
) {
    mapView.getMapAsync { map ->
        map.getStyle { style ->
            for (it in settings) {
                val layerGroup = it.value
                for (layer in layerGroup.layers) {
                    val currLayer = style.getLayer(layer.id)
                    var visible = "none"
                    if (layerGroup.visible) {
                        visible = "visible"
                    }
                    currLayer!!.setProperties(
                        PropertyFactory.rasterOpacity(layerGroup.opacity),
                        PropertyFactory.visibility(visible)
                    )
                }
            }
        }
    }
}
