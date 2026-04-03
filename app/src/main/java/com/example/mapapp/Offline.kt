package com.example.mapapp

import android.content.Context
import android.util.Log
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.mapapp.utils.getStyleIdFromURL
import com.example.mapapp.utils.validCoordinates
import com.example.mapapp.utils.verticesToBounds
import org.json.JSONArray
import org.json.JSONObject
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.offline.OfflineManager
import org.maplibre.android.offline.OfflineRegion
import org.maplibre.android.offline.OfflineRegionError
import org.maplibre.android.offline.OfflineRegionStatus
import org.maplibre.android.offline.OfflineTilePyramidRegionDefinition
import java.net.URL
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter


// TODO: remove and avoid this approach and just copy the entire data object to update the UI
data class RememberRegionSelection(val verticesDefault: List<LatLng> = emptyList()) {
    var vertices = mutableStateOf<List<LatLng>>(emptyList())
    var center = mutableStateOf(LatLng())
    var azimuth = mutableFloatStateOf(0.0f)
    var userLabel = ""
    var pendingAccept = mutableStateOf(false)
    var minZoom = mutableStateOf(0.0)
    var maxZoom = mutableStateOf(0.0)

    fun clear() {
        vertices.value = emptyList()
        userLabel = ""
        pendingAccept.value = false
    }

    fun isEmpty(): Boolean = vertices.value.isEmpty()
}

data class RegionSelection(val rememberRegionSelection: RememberRegionSelection) {
    var vertices: List<LatLng>
    var center: LatLng
    var azimuth: Float
    var userLabel: String
    var minZoom: Double
    var maxZoom: Double

    init {
        vertices = rememberRegionSelection.vertices.value
        center = rememberRegionSelection.center.value
        azimuth = rememberRegionSelection.azimuth.floatValue
        userLabel = rememberRegionSelection.userLabel
        minZoom = rememberRegionSelection.minZoom.value
        maxZoom = rememberRegionSelection.maxZoom.value
    }
}

data class OfflineRegionLayerGroup(
    val regionId: String,
    val userLabel: String,
    val bounds: LatLngBounds,
    var layers: MutableList<OfflineRegion>
)

class OfflineRegionManager(context: Context) {

    private val TAG = "OfflineRegMan"

    private var offlineManager: OfflineManager = OfflineManager.getInstance(context)
    private var isLoadingRegions = false

    var regions = mutableStateListOf<OfflineRegionLayerGroup>()

    fun initOfflineRegions(onLoaded: (List<OfflineRegionLayerGroup>) -> Unit = {}) {
        if (!regions.isEmpty()) {
            Log.w(TAG, "unnecessary call to initOfflineRegions")
            onLoaded(regions)
            return
        }
        if (isLoadingRegions) {
            Log.d(TAG, "initOfflineRegions already in progress")
            return
        }
        isLoadingRegions = true
        offlineManager.listOfflineRegions(object : OfflineManager.ListOfflineRegionsCallback {
            override fun onList(offlineRegions: Array<OfflineRegion>?) {
                val mlRegions = offlineRegions?.toList().orEmpty()
                for (reg in mlRegions) {
                    val json = JSONObject(String(reg.metadata))
                    val regionId = try {
                        json.optString("region_id")
                    } catch (_: Exception) {
                        Log.e(TAG, "Error getting region_id")
                        continue
                    }
                    val userLabel = try {
                        json.optString("user_label", "Unnamed Region")
                    } catch (_: Exception) {
                        "Unnamed Region"
                    }

                    val boundsJson = json.optJSONObject("bounds")
                    val bounds = if (boundsJson != null) {
                        val latN = boundsJson.optDouble("latN")
                        val lonE = boundsJson.optDouble("lonE")
                        val latS = boundsJson.optDouble("latS")
                        val lonW = boundsJson.optDouble("lonW")
                        LatLngBounds.Builder().include(LatLng(latN, lonE))
                            .include(LatLng(latS, lonW)).build()
                    } else {
                        Log.e(TAG, "Error getting bounds for region $userLabel")
                        LatLngBounds.from(0.0, 0.0, 0.0, 0.0)
                    }

                    Log.d(TAG, "EXISTING OFFLINE REGION: ${reg.id}, ${reg.metadata}")

                    val regionGroup = regions.find { it.userLabel == userLabel }
                    if (regionGroup == null) {
                        regions.add(
                            OfflineRegionLayerGroup(
                                regionId, userLabel, bounds, mutableStateListOf(reg)
                            )
                        )
                    } else {
                        regionGroup.layers.add(reg)
                    }
                }
                isLoadingRegions = false
                onLoaded(regions)
            }

            override fun onError(error: String) {
                isLoadingRegions = false
                Log.e(TAG, "Failed to list offline regions: $error")
            }
        })
    }

    // First style is considered the base style for linking extra layers
    fun createOfflineRegion(
        region: RegionSelection,
        regionId: String,
        styleUri: String,
        styleId: String? = getStyleIdFromURL(styleUri),
        context: Context,
        selectedSourceIds: List<String> = emptyList(),
        onCreate: () -> Unit = {},
        onError: (String) -> Unit = {}
    ) {
        val bounds = verticesToBounds(region.vertices)

        if (!validCoordinates(
                bounds.latitudeNorth,
                bounds.longitudeEast,
                bounds.latitudeSouth,
                bounds.longitudeWest
            )
        ) {
            onError("coordinates need to be in valid range")
            return
        }

        if (region.userLabel.isEmpty()) {
            val timeString =
                LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd_HH:mm"))
            region.userLabel = "${regionId}_$timeString"
        }
        Log.d(
            TAG,
            "Creating offline region: ${region.userLabel}, ${region.minZoom}, ${region.maxZoom}, $bounds"
        )
        Log.d(TAG, "Selected tilesets for offline region ${region.userLabel}: $selectedSourceIds")
        Log.d(TAG, "Style URI for offline region ${region.userLabel}: $styleUri")

        regions.add(
            OfflineRegionLayerGroup(
                regionId, region.userLabel, bounds, mutableStateListOf()
            )
        )
        val currRegionGroup = regions.last()

        val metadataObj = JSONObject().apply {
            put("region_id", regionId)
            put("user_label", region.userLabel)
            put("url", styleUri)
            put("style_id", styleId ?: JSONObject.NULL)
            put("selected_source_ids", JSONArray(selectedSourceIds))
            put(
                "bounds",
                JSONObject().apply {
                    put("latN", bounds.latitudeNorth)
                    put("lonE", bounds.longitudeEast)
                    put("latS", bounds.latitudeSouth)
                    put("lonW", bounds.longitudeWest)
                }
            )
        }
        val metadata = metadataObj.toString().toByteArray()

        val definition = OfflineTilePyramidRegionDefinition(
            styleUri,
            bounds,
            region.minZoom,
            region.maxZoom,
            context.resources.displayMetrics.density
        )

        offlineManager.createOfflineRegion(
            definition, metadata, object : OfflineManager.CreateOfflineRegionCallback {
                override fun onCreate(offlineRegion: OfflineRegion) {
                    // Track progress
                    offlineRegion.setObserver(object : OfflineRegion.OfflineRegionObserver {

                        override fun onStatusChanged(status: OfflineRegionStatus) {
                            val progress =
                                if (status.requiredResourceCount >= 0) (100.0 * status.completedResourceCount / status.requiredResourceCount)
                                else 0.0
                            Log.d(TAG, "Progress: $progress%")

                            if (status.isComplete) {
                                Log.d(
                                    TAG,
                                    "Region ${offlineRegion.id} ${region.userLabel} download complete!"
                                )
                            }
                        }

                        override fun onError(error: OfflineRegionError) {
                            Log.e(TAG, "Region error: ${error.message}")
                        }

                        override fun mapboxTileCountLimitExceeded(limit: Long) {
                            Log.w(TAG, "Tile count limit exceeded: $limit")
                        }
                    })
                    offlineRegion.setDownloadState(OfflineRegion.STATE_ACTIVE)
                    currRegionGroup.layers.add(offlineRegion)
                }

                override fun onError(error: String) {
                    Log.e(TAG, "Failed to create offline region: $error")
                }
            })

    }

    fun deleteOfflineRegionGroup(regionGroup: OfflineRegionLayerGroup) {
        val layers = regionGroup.layers
        for (layer in layers) {
            deleteOfflineRegionLayerPriv(layer, regionGroup)
        }
        updateRemovedRegionList(regionGroup)
    }

    fun deleteOfflineRegionLayer(
        layer: OfflineRegion, regionGroup: OfflineRegionLayerGroup
    ) {
        deleteOfflineRegionLayerPriv(layer, regionGroup)
        if (regionGroup.layers.size == 1) {
            updateRemovedRegionList(regionGroup)
        } else {
            updateRemovedRegionLayer(layer, regionGroup)
        }
    }

    private fun deleteOfflineRegionLayerPriv(
        layer: OfflineRegion, regionGroup: OfflineRegionLayerGroup
    ) {
        layer.delete(object : OfflineRegion.OfflineRegionDeleteCallback {
            override fun onDelete() {
                Log.i(TAG, "Region ${regionGroup.userLabel} layer ${layer.id} deleted")
            }

            override fun onError(error: String) {
                Log.e(TAG, "Region ${regionGroup.userLabel} layer ${layer.id} delete $error")
            }
        })
    }

    fun updateRemovedRegionList(region: OfflineRegionLayerGroup) {
        regions.remove(region)
    }

    fun updateRemovedRegionLayer(layer: OfflineRegion, region: OfflineRegionLayerGroup) {
        region.layers.remove(layer)
    }
}

fun getStylePathFromUrl(urlString: String): String {
    val url = URL(urlString)
    return url.path.substring(1)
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
                            })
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
                    modifier = Modifier.fillMaxWidth(),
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
                    Text(region.userLabel, style = MaterialTheme.typography.titleMedium)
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
                                    modifier = Modifier.fillMaxWidth(),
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
