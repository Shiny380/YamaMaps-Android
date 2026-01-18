package com.example.mapapp

import android.annotation.SuppressLint
import android.location.Location
import android.os.Parcelable
import android.util.Log
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBackIosNew
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarDefaults
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SheetState
import androidx.compose.material3.Slider
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import androidx.navigation.NavController
import androidx.navigation.NavOptions
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.mapapp.auth.User
import com.example.mapapp.auth.UserManager
import com.example.mapapp.ui.theme.MaplibreComposeTheme
import com.example.mapapp.utils.MapLibreFusedLocationProviderImplCustom
import com.example.mapapp.utils.calculateTileCount
import com.example.mapapp.utils.checkLocationPermissions
import com.example.mapapp.utils.createNewPolygon
import com.example.mapapp.utils.getAvailableRegionsURL
import com.example.mapapp.utils.getAvailableTilesURL
import com.example.mapapp.utils.getSourceURL
import com.example.mapapp.utils.getStyleURL
import com.example.mapapp.utils.locationPermissions
import com.example.mapapp.utils.rememberLocationPermissionLauncher
import com.example.mapapp.utils.rotatePolygon
import com.example.mapapp.utils.verticesToBounds
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.parcelize.Parcelize
import okhttp3.Interceptor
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
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.offline.OfflineRegion
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.layers.RasterLayer
import org.maplibre.android.style.sources.RasterSource
import org.ramani.compose.CameraPosition
import org.ramani.compose.Circle
import org.ramani.compose.LocationPriority
import org.ramani.compose.LocationRequestProperties
import org.ramani.compose.LocationStyling
import org.ramani.compose.MapLibre
import org.ramani.compose.Polygon
import org.ramani.compose.rememberMapViewWithLifecycle


enum class MapActivityState {
    DEFAULT, CREATE_REGION
}

enum class CameraModeCustom {
    NONE, TRACKING, TRACKING_COMPASS
}

@Parcelize
data class MapLayer(
    val id: String,
    val label: String,
    val isRaster: Boolean = true,
    val defaultOpacity: Float = 0.6f,
    val defaultEnabled: Boolean = false
) : Parcelable

@Parcelize
data class MapStyle(
    val id: String,
    val label: String,
    val layers: List<MapLayer>
) : Parcelable

@Parcelize
data class LayerSettings(
    var layers: List<LayerProps>
) : Parcelable

@Parcelize
data class LayerProps(
    val layer: MapLayer,
    var enabled: Boolean = false,
    var opacity: Float = 0.6f
) : Parcelable

@Parcelize
data class LayerURL(
    val layer: MapLayer,
    var url: String
) : Parcelable

data class LayerEnabled(val layer: MapLayer, var enabled: Boolean)


const val MAP_SOURCE_RASTER_LAYER_ABOVE = "landuse"
const val MAP_LAYER_NAME_BASE = "base"

@Parcelize
data class NavRegion(
    val name: String, val bounds: LatLngBounds, val subRegions: List<NavRegion> = emptyList()
) : Parcelable

fun parseNavRegion(json: JSONObject): NavRegion? {
    val name = json.optString("name")
    if (name.isEmpty()) {
        Log.e("MapScreen", "Region name is missing in JSON object")
        return null
    }
    val boundsObject = json.optJSONObject("bounds")
    if (boundsObject == null) {
        Log.e("MapScreen", "Region bounds are missing for '$name'")
        return null
    }
    val bounds = LatLngBounds.from(
        boundsObject.optDouble("north", 0.0),
        boundsObject.optDouble("east", 0.0),
        boundsObject.optDouble("south", 0.0),
        boundsObject.optDouble("west", 0.0)
    )
    val subRegionsArray = json.optJSONArray("subRegions")
    val subRegions = mutableListOf<NavRegion>()
    if (subRegionsArray != null) {
        for (i in 0 until subRegionsArray.length()) {
            try {
                parseNavRegion(subRegionsArray.getJSONObject(i))?.let {
                    subRegions.add(it)
                }
            } catch (e: JSONException) {
                Log.e("MapScreen", "Failed to parse sub-region", e)
            }
        }
    }
    return NavRegion(name, bounds, subRegions)
}


@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(user: User?, onSignOut: () -> Unit) {
    MaplibreComposeTheme {
        var rootNavRegion by remember { mutableStateOf<NavRegion?>(null) }
        var isLoadingError by remember { mutableStateOf<String?>(null) }
        var isRegionLoading by remember { mutableStateOf(true) }
        var regionRefreshTrigger by remember { mutableIntStateOf(0) }
        val offlineManager = remember { mutableStateOf<OfflineRegionManager?>(null) }
        val navController = rememberNavController()
        val startDestination = Destination.MAP
        var currRegion by remember { mutableStateOf<LatLngBounds?>(null) }
        val httpClient = remember {
            OkHttpClient.Builder()
                .addInterceptor(Interceptor { chain ->
                    val requestBuilder = chain.request().newBuilder()
                    UserManager.getIdToken()?.let { token ->
                        requestBuilder.addHeader("Authorization", "Bearer $token")
                    }
                    val response = chain.proceed(requestBuilder.build())
                    if (response.code == 401) {
                        Log.d(
                            "MapScreen",
                            "401 Unauthorized detected by interceptor. Notifying UserManager."
                        )
                        UserManager.notifyUnauthorized()
                    }
                    response
                })
                .build()
        }

        LaunchedEffect(regionRefreshTrigger) {
            isRegionLoading = true
            withContext(Dispatchers.IO) {
                try {
                    val availableRegionsUrl = getAvailableRegionsURL()
                    Log.d("MapScreen", "Fetching available regions from: $availableRegionsUrl")
                    val request = Request.Builder().url(availableRegionsUrl).build()
                    httpClient.newCall(request).execute().use { response ->
                        if (!response.isSuccessful) {
                            throw Exception("Failed to fetch available_regions: ${response.code}")
                        }
                        val body = response.body?.string()
                        if (body != null) {
                            val parsedRegion = parseNavRegion(JSONObject(body))
                            withContext(Dispatchers.Main) {
                                rootNavRegion = parsedRegion
                                if (parsedRegion == null) {
                                    throw Exception("Failed to parse available_regions")
                                }
                                isLoadingError = null
                            }
                        } else {
                            throw Exception("Empty response body for available_regions")
                        }
                    }
                } catch (e: Exception) {
                    Log.e("MapScreen", "Failed to load available regions", e)
                    withContext(Dispatchers.Main) {
                        isLoadingError = "Failed to load regions: ${e.message}"
                    }
                } finally {
                    withContext(Dispatchers.Main) {
                        isRegionLoading = false
                    }
                }
            }
        }

        if (rootNavRegion == null) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                if (isLoadingError != null) {
                    val pullRefreshState = rememberPullToRefreshState()
                    PullToRefreshBox(
                        state = pullRefreshState,
                        isRefreshing = isRegionLoading,
                        onRefresh = { regionRefreshTrigger++ }) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(isLoadingError!!)
                            Spacer(modifier = Modifier.height(8.dp))
                            Text("Pull down to refresh")
                        }
                    }

                } else {
                    CircularProgressIndicator()
                    Text("Loading regions...")
                }
            }
        } else {
            // Persist region history
            val regionHistory = rememberSaveable(
                saver = listSaver(
                    save = { history -> history.map { it.name } },
                    restore = { names ->
                        val allRegions = flattenRegions(rootNavRegion!!)
                        val restored =
                            names.mapNotNull { name -> allRegions.find { it.name == name } }
                        if (restored.isEmpty()) mutableStateListOf(rootNavRegion!!) else mutableStateListOf(
                            *restored.toTypedArray()
                        )
                    }
                )
            ) { mutableStateListOf(rootNavRegion!!) }

            val currentBackStackEntry by navController.currentBackStackEntryAsState()
            val currentRoute = currentBackStackEntry?.destination?.route

            Scaffold(
                bottomBar = {
                    BottomNavBar(
                        navController = navController,
                        currentRoute = currentRoute ?: ""
                    )
                },
            ) { contentPadding ->
                MapScreen(
                    offlineManager,
                    currRegion,
                    onRegionHandled = { currRegion = null },
                    onSignOut,
                    httpClient,
                    Modifier.padding(contentPadding)
                )
                if (currentRoute != Destination.MAP.route) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(contentPadding)
                            .background(Color.DarkGray)
                            .clickable(
                                interactionSource = null, indication = null, onClick = {})
                    )
                }
                NavHost(
                    navController = navController, startDestination = startDestination.route
                ) {
                    composable(Destination.MAP.route) {}
                    composable(Destination.OFFLINE_REGIONS.route) {
                        SavedRegionsScreen(
                            offlineManager.value,
                            modifier = Modifier.padding(contentPadding),
                            onRegionClicked = { region ->
                                currRegion = getBoundsFromOfflineRegion(region)
                                navController.navigate(Destination.MAP.route)
                            },
                        )
                    }
                    composable(Destination.REGION_NAVIGATOR.route) {
                        RegionNavigationList(
                            currentRegion = regionHistory.last(),
                            regionHistory = regionHistory,
                            modifier = Modifier.padding(contentPadding),
                            onRegionClick = { region ->
                                if (region.subRegions.isEmpty()) {
                                    currRegion = region.bounds
                                    navController.navigate(Destination.MAP.route)
                                } else {
                                    regionHistory.add(region)
                                }
                            },
                            onOpenInMap = { region ->
                                currRegion = region.bounds
                                navController.navigate(Destination.MAP.route)
                            },
                            onBackClick = {
                                if (regionHistory.size > 1) {
                                    regionHistory.removeLastOrNull()
                                }
                            }
                        )
                    }
                    composable(Destination.SETTINGS.route) {
                        SettingsScreen(
                            onSignOut = onSignOut,
                            modifier = Modifier.padding(contentPadding)
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@SuppressLint("MissingPermission")
@Composable
fun MapScreen(
    offlineManager: MutableState<OfflineRegionManager?>,
    currentRegion: LatLngBounds?,
    onRegionHandled: () -> Unit,
    onSignOut: () -> Unit,
    httpClient: OkHttpClient,
    modifier: Modifier = Modifier
) {
    val thisContext = LocalContext.current
    var availableMapStyles by remember { mutableStateOf<List<MapStyle>?>(null) }
    var isLoadingTiles by remember { mutableStateOf(true) }
    var refreshTrigger by remember { mutableIntStateOf(0) }

    DisposableEffect(onSignOut) {
        UserManager.addUnauthorizedListener(onSignOut)
        onDispose {
            UserManager.removeUnauthorizedListener(onSignOut)
        }
    }

    // fetch the available tiles json from server
    LaunchedEffect(refreshTrigger) {
        withContext(Dispatchers.IO) {
            try {
                val availableTilesUrl = getAvailableTilesURL()
                Log.d("MapScreen", "Fetching available tiles from: $availableTilesUrl")

                val request = Request.Builder().url(availableTilesUrl).build()
                httpClient.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        throw Exception("Failed to fetch available_tiles: ${response.code}")
                    }
                    val body = response.body?.string()
                    if (body != null) {
                        val rootObject = JSONObject(body)
                        val stylesObject = rootObject.getJSONObject("styles")
                        val mapStyles = mutableListOf<MapStyle>()
                        val styleKeys = stylesObject.keys()

                        while (styleKeys.hasNext()) {
                            val styleId = styleKeys.next()
                            val styleObject = stylesObject.getJSONObject(styleId)

                            if (styleObject.optBoolean("enabled", false)) {
                                val styleLabel = styleObject.getString("label")
                                val layers = mutableListOf<MapLayer>()

                                if (styleObject.has("additional_layers")) {
                                    val layersObject =
                                        styleObject.getJSONObject("additional_layers")
                                    val layerKeys = layersObject.keys()

                                    while (layerKeys.hasNext()) {
                                        val layerId = layerKeys.next()
                                        val layerObject = layersObject.getJSONObject(layerId)

                                        if (layerObject.optBoolean("enabled", false)) {
                                            val layerLabel = layerObject.getString("label")
                                            val defaultOpacity =
                                                layerObject.optDouble("default_opacity", 0.6)
                                                    .toFloat()
                                            val defaultEnabled =
                                                layerObject.optBoolean("default_enabled", false)
                                            layers.add(
                                                MapLayer(
                                                    id = layerId,
                                                    label = layerLabel,
                                                    defaultOpacity = defaultOpacity,
                                                    defaultEnabled = defaultEnabled
                                                )
                                            )
                                        }
                                    }
                                }
                                mapStyles.add(
                                    MapStyle(
                                        id = styleId,
                                        label = styleLabel,
                                        layers = layers
                                    )
                                )
                            }
                        }

                        withContext(Dispatchers.Main) {
                            availableMapStyles = mapStyles
                        }
                    } else {
                        throw Exception("Empty response body for available_tiles")
                    }
                }
            } catch (e: Exception) {
                Log.e("MapScreen", "Failed to load available map layers", e)
                withContext(Dispatchers.Main) {
                    availableMapStyles = null
                }
            } finally {
                withContext(Dispatchers.Main) {
                    isLoadingTiles = false
                }
            }
        }
    }

    if (isLoadingTiles && availableMapStyles == null) {
        Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
    } else if (availableMapStyles == null) {
        val pullRefreshState = rememberPullToRefreshState()
        PullToRefreshBox(
            state = pullRefreshState,
            isRefreshing = isLoadingTiles,
            onRefresh = { refreshTrigger++ },
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text("Error loading map configuration.")
                Spacer(modifier = Modifier.height(8.dp))
                Text("Pull down to refresh")
            }
        }
    } else {
        var styleBuilder by remember {
            mutableStateOf(
                Style.Builder().fromUri("asset://defaultstyle.json")
            )
        }

        var currentMapStyle by remember { mutableStateOf<MapStyle?>(null) }
        var layerSettings by rememberSaveable { mutableStateOf(LayerSettings(emptyList())) }

        LaunchedEffect(availableMapStyles) {
            if (availableMapStyles?.isNotEmpty() == true && currentMapStyle == null) {
                currentMapStyle = availableMapStyles!!.first()
            }
        }

        LaunchedEffect(currentMapStyle) {
            currentMapStyle?.let { style ->
                val newStyleUri = getStyleURL(style.id)
                if (styleBuilder.uri != newStyleUri) {
                    styleBuilder = Style.Builder().fromUri(newStyleUri)
                }
            }
        }

        val mapView: MapView = rememberMapViewWithLifecycle()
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

        LaunchedEffect(currentRegion) {
            currentRegion?.let {
                setMapToRegion(mapView, it)
                onRegionHandled()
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
                        setNextCameraMode(
                            cameraModeCustom, cameraMode, cameraPosition, userLocation.value
                        )

                        mapView.getMapAsync { map ->
                            Log.d("MapScreen", "Checking Location Cmp Activated")
                            if (map.style == null) return@getMapAsync

                            map.getStyle { style ->
                                val locationComponent = map.locationComponent
                                if (!locationComponent.isLocationComponentActivated) {
                                    val options =
                                        LocationComponentActivationOptions.builder(
                                            thisContext,
                                            style
                                        )
                                            .build()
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
                }
            })

            Log.i("MapScreen", "Location permission allowed")
        }, onFailed = { Log.w("MapScreen", "Location permission denied") })

        val downloadRegionSelection = remember { mutableStateOf(RememberRegionSelection()) }

        val activityState = rememberSaveable { mutableStateOf(MapActivityState.DEFAULT) }
        val layersSheetState = rememberModalBottomSheetState()
        var showLayersSheet by rememberSaveable { mutableStateOf(false) }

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
                httpClient = httpClient,
                onStyleLoaded = {
                    if (currentRegion == null && cameraPosition.value == defaultCameraPosition) {
                        val offlineManTmp = OfflineRegionManager(thisContext)
                        offlineManTmp.initOfflineRegions(onLoaded = { offlineRegions ->
                            offlineManager.value = offlineManTmp
                            if (offlineRegions.isEmpty()) {
                                return@initOfflineRegions
                            }
                            val region = offlineRegions[0]
                            val bounds = getBoundsFromOfflineRegion(region)
                            setMapToRegion(mapView, bounds)
                        })
                    }

                    var styleToUse = currentMapStyle
                    if (styleToUse == null && availableMapStyles?.isNotEmpty() == true) {
                        styleToUse = availableMapStyles!!.first()
                        currentMapStyle = styleToUse
                    }

                    val currentStyleUri = styleToUse?.let { getStyleURL(it.id) }
                    if (currentStyleUri != null && styleBuilder.uri != currentStyleUri) {
                        styleBuilder = Style.Builder().fromUri(currentStyleUri)
                    }

                    val newLayers = styleToUse?.layers ?: emptyList()
                    val newLayerSettings = LayerSettings(newLayers.map { layer ->
                        LayerProps(
                            layer = layer,
                            enabled = layer.defaultEnabled,
                            opacity = layer.defaultOpacity
                        )
                    })
                    layerSettings = newLayerSettings

                    applyLayerSettings(newLayerSettings, mapView)

                    mapView.getMapAsync { map ->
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

                        mapView.addOnDidFinishLoadingStyleListener {}
                    }
                }) {

                if (activityState.value == MapActivityState.CREATE_REGION) {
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
                        layerSettings.layers.map { it.layer },
                        onSave = { layers ->
                            val savedDownloadRegion = RegionSelection(downloadRegionSelection.value)
                            val layerURLs = layers.map { Pair(it.id, getStyleURL(it.id)) }
                            val finalLayers =
                                listOf(Pair(MAP_LAYER_NAME_BASE, styleBuilder.uri)) + layerURLs
                            offlineManager.value?.createOfflineRegion(
                                savedDownloadRegion,
                                finalLayers,
                                thisContext
                            )
                        }, onDismiss = { activityState.value = MapActivityState.DEFAULT })
                }
            }
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(16.dp)
            ) {
                when (activityState.value) {
                    MapActivityState.DEFAULT -> ExpandableMainFAB(activityState)
                    MapActivityState.CREATE_REGION -> RegionSelectionFAB(
                        activityState, downloadRegionSelection
                    )
                }
            }
            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(16.dp)
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(6.dp) // space between FABs
                ) {
                    LayerSelectButton(
                        onClick = { showLayersSheet = true })
                    UserLocationButton(
                        cameraModeCustom = cameraModeCustom.value, onClick = {
                            if (!locationEnabled || !checkLocationPermissions(thisContext)) {
                                permissionLauncher.launch(locationPermissions)
                                return@UserLocationButton
                            }

                            setNextCameraMode(
                                cameraModeCustom, cameraMode, cameraPosition, userLocation.value
                            )
                        })
                }
            }
            Box(
                modifier = Modifier
                    .padding(8.dp)
                    .align(Alignment.TopCenter)
                    .background(
                        color = Color.Black.copy(alpha = 0.5f), shape = RoundedCornerShape(4.dp)
                    ), contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "%.5f, %.5f, %.2f".format(
                        cameraPositionDebug.target!!.latitude,
                        cameraPositionDebug.target!!.longitude,
                        cameraPositionDebug.zoom!!
                    ), color = Color.White, fontSize = 12.sp, modifier = Modifier.padding(4.dp)
                )
            }

            if (showLayersSheet) {
                var tmpSettings by remember { mutableStateOf(layerSettings.copy()) }
                LayerSelection(
                    sheetState = layersSheetState,
                    onDismiss = {
                        showLayersSheet = false
                        applyLayerSettings(tmpSettings, mapView)
                        layerSettings = tmpSettings
                    },
                    items = tmpSettings.layers.map { layer ->
                        LayerSelectItem(layer = layer.layer) {
                            var isExpanded by remember { mutableStateOf(false) }
                            var enabled by remember { mutableStateOf(layer.enabled) }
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
                                    Text(layer.layer.label)
                                    Spacer(Modifier.weight(1f))
                                    Checkbox(checked = enabled, onCheckedChange = {
                                        layer.enabled = it
                                        enabled = it
                                    })
                                }
                                if (isExpanded) {
                                    var opacity by remember { mutableFloatStateOf(layer.opacity) }
                                    Column {
                                        Text("Opacity")
                                        Slider(
                                            value = opacity,
                                            onValueChange = {
                                                layer.opacity = it
                                                opacity = it
                                            },
                                            valueRange = 0.0f..1.0f,
                                            steps = 20
                                        )
                                    }
                                }
                            }
                        }
                    },
                    baseMaps = availableMapStyles ?: emptyList(),
                    selectedBaseMap = currentMapStyle,
                    onBaseMapSelected = { newStyle ->
                        currentMapStyle = newStyle
                    })
            }
        }
        // --- Original MapScreen content ends here ---
    }
}

data class LayerSelectItem(
    val layer: MapLayer, val content: @Composable () -> Unit
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LayerSelection(
    items: List<LayerSelectItem>,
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
            items(baseMaps) { style ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onBaseMapSelected(style) },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(
                        selected = (style.id == selectedBaseMap?.id),
                        onClick = { onBaseMapSelected(style) })
                    Text(text = style.label, modifier = Modifier.padding(start = 8.dp))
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SavedRegionsScreen(
    offlineManager: OfflineRegionManager?,
    modifier: Modifier = Modifier,
    onRegionClicked: (OfflineRegionLayerGroup) -> Unit
) {

    Scaffold(
        modifier = modifier, topBar = {
            TopAppBar(
                title = { Text("Saved Regions") })
        }) { padding ->
        Box(
            modifier = Modifier
                .padding(padding)
                .background(Color.DarkGray)
                .clickable(
                    interactionSource = null, indication = null, onClick = {})
        ) {
            if (offlineManager == null || offlineManager.regions.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center
                ) {
                    Text("No offline regions found")
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    items(offlineManager.regions) { regionGroup ->
                        OfflineRegionGroupItem(
                            regionGroup,
                            onClick = { onRegionClicked(regionGroup) },
                            onRegionDeleted = {
                                offlineManager.deleteOfflineRegionGroup(regionGroup)
                            },
                            onLayerDeleted = { layer ->
                                offlineManager.deleteOfflineRegionLayer(layer, regionGroup)
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun OfflineRegionGroupItem(
    region: OfflineRegionLayerGroup,
    onClick: () -> Unit,
    onRegionDeleted: () -> Unit,
    onLayerDeleted: (OfflineRegion) -> Unit
) {
    var expandedMainMenu by remember { mutableStateOf(false) }
    var expandedLayers by remember { mutableStateOf(false) }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() },
        elevation = CardDefaults.cardElevation(4.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp, bottom = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Row(
                    modifier = Modifier
                        .fillMaxWidth(),
                    horizontalArrangement = Arrangement.Start,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = { expandedLayers = !expandedLayers }) {
                        Icon(
                            imageVector = if (expandedLayers) Icons.Default.KeyboardArrowDown else Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = "Expand/Collapse",
                            modifier = Modifier.size(24.dp)
                        )
                    }
                    Text(region.name, style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.weight(1f))
                    Box {
                        IconButton(onClick = { expandedMainMenu = !expandedMainMenu }) {
                            Icon(Icons.Default.MoreVert, contentDescription = "More options")
                        }
                        DropdownMenu(
                            expanded = expandedMainMenu,
                            onDismissRequest = { expandedMainMenu = false }) {
                            DropdownMenuItem(text = { Text("Delete") }, onClick = {
                                expandedMainMenu = false
                                onRegionDeleted()
                            })
                        }
                    }
                }
                if (expandedLayers) {
//                    Spacer(Modifier.height(4.dp))
//                    Text(
//                        "Zoom: ${region.layers[0].definition.minZoom.toInt()} - ${region.layers[0].definition.maxZoom.toInt()}",
//                        style = MaterialTheme.typography.bodySmall
//                    )

                    Column(Modifier.padding(start = 16.dp)) {
                        Text("Layers")
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 300.dp)
                                .padding(start = 16.dp),
//                        verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            items(region.layers) { layer ->
                                val metaDataJson = JSONObject(String(layer.metadata))
                                val layerName = metaDataJson.optString("layer", "Unnamed layer")
                                if (layerName == MAP_LAYER_NAME_BASE) return@items
                                var expandedLayerMenu by remember { mutableStateOf(false) }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
//                                Spacer(Modifier.width(24.dp))
                                    Text(layerName, style = MaterialTheme.typography.titleMedium)
                                    Box {
                                        IconButton(onClick = {
                                            expandedLayerMenu = !expandedLayerMenu
                                        }) {
                                            Icon(
                                                Icons.Default.MoreVert,
                                                contentDescription = "More options"
                                            )
                                        }
                                        DropdownMenu(
                                            expanded = expandedLayerMenu,
                                            onDismissRequest = { expandedLayerMenu = false }) {
                                            DropdownMenuItem(text = { Text("Delete") }, onClick = {
                                                expandedLayerMenu = false
                                                onLayerDeleted(layer)
                                            })
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ExpandableMainFAB(activityState: MutableState<MapActivityState>) {
    val expanded = remember { mutableStateOf(false) }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.BottomEnd) {
        Column(
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (expanded.value) {
                FloatingActionButton(
                    onClick = { activityState.value = MapActivityState.CREATE_REGION },
                    containerColor = Color.DarkGray,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        painter = painterResource(id = R.drawable.icondownload),
                        contentDescription = "Create download region",
                        modifier = Modifier.requiredSize(24.dp)
                    )
                }
            }

            // Main FAB
            FloatingActionButton(
                onClick = { expanded.value = !expanded.value },
                containerColor = if (!expanded.value) Color.Gray else MaterialTheme.colorScheme.primary,
                contentColor = Color.Black,
            ) {
                Icon(
                    imageVector = if (expanded.value) Icons.Default.Close else Icons.Default.Add,
                    contentDescription = "Main FAB"
                )
            }
        }
    }
}

@Composable
fun UserLocationButton(
    cameraModeCustom: CameraModeCustom, onClick: () -> Unit, modifier: Modifier = Modifier
) {
    val containerColor =
        if (cameraModeCustom == CameraModeCustom.NONE) Color.Gray else MaterialTheme.colorScheme.primary
    val image =
        if (cameraModeCustom == CameraModeCustom.TRACKING_COMPASS) painterResource(id = R.drawable.iconlocationlocked) else painterResource(
            id = R.drawable.iconlocation
        )
    SmallFloatingActionButton(
        onClick = onClick,
        modifier = modifier,
        containerColor = containerColor,
        contentColor = Color.White,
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
    availableLayersForDownload: List<MapLayer>,
    onSave: (List<MapLayer>) -> Unit,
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
            availableLayersForDownload,
            onSave = { name, minZoom, maxZoom, layers ->
                region.value.name = name
                region.value.minZoom.value = minZoom
                region.value.maxZoom.value = maxZoom
                onSave(layers)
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
    availableLayersForDownload: List<MapLayer>,
    onSave: (String, Double, Double, List<MapLayer>) -> Unit,
    onBack: () -> Unit = {},
    onDismiss: () -> Unit,
) {
    var name by remember { mutableStateOf("") }
    var zoom by remember { mutableStateOf(startZoom.toFloat()..16f) }

    var layersSelected by remember {
        mutableStateOf(
            availableLayersForDownload.map { layer -> LayerEnabled(layer, false) }
        )
    }

    var tileCount by remember {
        mutableIntStateOf(
            calculateTileCount(
                verticesToBounds(region.vertices.value),
                zoom.start.toInt(),
                zoom.endInclusive.toInt(),
                layersSelected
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
                        items(layersSelected) { layer ->
                            var enabled by remember { mutableStateOf(layer.enabled) }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth(),
                                horizontalArrangement = Arrangement.Start,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(layer.layer.label)
                                Spacer(Modifier.weight(1f))
                                Checkbox(
                                    checked = enabled, onCheckedChange = {
                                        layer.enabled = it
                                        enabled = it
                                        tileCount = calculateTileCount(
                                            verticesToBounds(region.vertices.value),
                                            zoom.start.toInt(),
                                            zoom.endInclusive.toInt(),
                                            layersSelected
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
                        value = zoom,
                        onValueChange = { range ->
                            zoom = range
                        },
                        onValueChangeFinished = {
                            tileCount = calculateTileCount(
                                verticesToBounds(region.vertices.value),
                                zoom.start.toInt(),
                                zoom.endInclusive.toInt(),
                                layersSelected
                            )
                        },
                        valueRange = 0f..16f,
                        steps = 16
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
                            val finalLayers = layersSelected.filter { it.enabled }.map { it.layer }
                            onSave(
                                name,
                                zoom.start.toDouble(),
                                zoom.endInclusive.toDouble(),
                                finalLayers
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
    REGION_NAVIGATOR(
        "region_nav",
        "Search",
        R.drawable.iconsearchlist,
        "Region Navigator"
    ),
    MAP("map", "Map", R.drawable.iconmap, "Map"),
    OFFLINE_REGIONS(
        "offline_regions",
        "Saved",
        R.drawable.iconsavefolder,
        "Offline Regions"
    ),
    SETTINGS(
        "settings",
        "Settings",
        R.drawable.iconsettings, // Placeholder icon
        "Settings"
    ),
}

@Composable
fun BottomNavBar(
    navController: NavController,
    currentRoute: String,
    modifier: Modifier = Modifier
) {
    NavigationBar(windowInsets = NavigationBarDefaults.windowInsets) {
        Destination.entries.forEachIndexed { index, destination ->
            NavigationBarItem(
                selected = currentRoute == destination.route,
                onClick = {
                    navController.navigate(
                        destination.route,
                        NavOptions.Builder().setLaunchSingleTop(true).setRestoreState(true).build()
                    )
                },
                icon = {
                    Icon(
                        painter = painterResource(id = destination.icon),
                        contentDescription = destination.contentDescription,
                        modifier = Modifier.requiredSize(24.dp)
                    )
                },
                label = { Text(destination.label) })
        }
    }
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
        map.easeCamera(
            CameraUpdateFactory.newLatLngBounds(
                bounds,
                64 // Padding in pixels
            ),
            1000,
        )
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

fun applyLayerSettings(
    settings: LayerSettings, mapView: MapView
) {
    mapView.getMapAsync { map ->
        map.getStyle { style ->
            for (layer in settings.layers.reversed()) {
                val currSource = style.getSource(layer.layer.id)
                if (layer.enabled && currSource == null) {
                    style.addSource(
                        RasterSource(
                            layer.layer.id, getSourceURL(layer.layer.id)
                        )
                    )

                    val currLayer = RasterLayer(layer.layer.id, layer.layer.id)
                    currLayer.setProperties(
                        PropertyFactory.rasterOpacity(layer.opacity)
                    )
                    style.addLayerAbove(currLayer, MAP_SOURCE_RASTER_LAYER_ABOVE)
                } else if (currSource != null) {
                    if (!layer.enabled) {
                        style.removeLayer(layer.layer.id)
                        style.removeSource(layer.layer.id)
                    } else {
                        val currLayer = style.getLayer(layer.layer.id)
                        currLayer!!.setProperties(
                            PropertyFactory.rasterOpacity(layer.opacity)
                        )
                    }
                }
            }
        }
    }
}

// Helper function to flatten the region hierarchy for save/restore
fun flattenRegions(region: NavRegion): List<NavRegion> {
    return listOf(region) + region.subRegions.flatMap { flattenRegions(it) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RegionNavigationList(
    currentRegion: NavRegion,
    regionHistory: MutableList<NavRegion>,
    modifier: Modifier = Modifier,
    onRegionClick: (NavRegion) -> Unit = {},
    onOpenInMap: (NavRegion) -> Unit = {},
    onBackClick: () -> Unit = {}
) {
    BackHandler(enabled = regionHistory.size > 1) {
        onBackClick()
    }

    Scaffold(
        modifier = modifier, topBar = {
            TopAppBar(
                title = { Text(currentRegion.name) },
                navigationIcon = {
                    if (regionHistory.size > 1) { // Show back button only if not at root
                        IconButton(onClick = onBackClick) {
                            Icon(Icons.Default.ArrowBackIosNew, contentDescription = "Back")
                        }
                    }
                })
        }) { padding ->
        Box(
            modifier = Modifier
                .padding(padding)
                .background(Color.DarkGray)
                .clickable(
                    interactionSource = null, indication = null, onClick = {})
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                items(currentRegion.subRegions) { region ->
                    NavRegionItem(
                        region,
                        onClick = onRegionClick,
                        onOpenIn = onOpenInMap
                    )
                }
            }
        }
    }
}

@Composable
fun NavRegionItem(
    region: NavRegion, onClick: (NavRegion) -> Unit, onOpenIn: (NavRegion) -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick(region) },
        elevation = CardDefaults.cardElevation(4.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier.padding(16.dp)
            ) {
                Text(region.name, style = MaterialTheme.typography.titleMedium)
            }
            Spacer(modifier = Modifier.weight(1f))
            if (region.subRegions.isNotEmpty()) {
                IconButton(onClick = { onOpenIn(region) }) {
                    Icon(
                        painter = painterResource(id = R.drawable.iconopenin),
                        contentDescription = "Open in map",
                        modifier = Modifier.requiredSize(24.dp)
                    )
                }
            }
        }
    }
}