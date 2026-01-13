package com.example.mapapp

import android.content.Context
import android.util.Log
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import com.example.mapapp.utils.validCoordinates
import com.example.mapapp.utils.verticesToBounds
import org.json.JSONObject
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.offline.OfflineManager
import org.maplibre.android.offline.OfflineRegion
import org.maplibre.android.offline.OfflineRegionError
import org.maplibre.android.offline.OfflineRegionStatus
import org.maplibre.android.offline.OfflineTilePyramidRegionDefinition
import java.net.URL


// TODO: remove and avoid this approach and just copy the entire data object to update the UI
data class RememberRegionSelection(val verticesDefault: List<LatLng> = emptyList()) {
    var vertices = mutableStateOf<List<LatLng>>(emptyList())
    var center = mutableStateOf(LatLng())
    var azimuth = mutableFloatStateOf(0.0f)
    var name = ""
    var pendingAccept = mutableStateOf(false)
    var minZoom = mutableStateOf(0.0)
    var maxZoom = mutableStateOf(0.0)

    fun clear() {
        vertices.value = emptyList()
        name = ""
        pendingAccept.value = false
    }

    fun isEmpty(): Boolean = vertices.value.isEmpty()
}

data class RegionSelection(val rememberRegionSelection: RememberRegionSelection) {
    var vertices: List<LatLng>
    var center: LatLng
    var azimuth: Float
    var name: String
    var minZoom: Double
    var maxZoom: Double

    init {
        vertices = rememberRegionSelection.vertices.value
        center = rememberRegionSelection.center.value
        azimuth = rememberRegionSelection.azimuth.floatValue
        name = rememberRegionSelection.name
        minZoom = rememberRegionSelection.minZoom.value
        maxZoom = rememberRegionSelection.maxZoom.value
    }
}

data class OfflineRegionLayerGroup(val name: String, var layers: MutableList<OfflineRegion>)

class OfflineRegionManager(context: Context) {

    private val TAG = "OfflineRegMan"

    private var offlineManager: OfflineManager = OfflineManager.getInstance(context)

    var regions = mutableStateListOf<OfflineRegionLayerGroup>()

    fun initOfflineRegions(onLoaded: (List<OfflineRegionLayerGroup>) -> Unit = {}) {
        offlineManager.clearAmbientCache(null)
        if (!regions.isEmpty()) {
            Log.w(TAG, "unnecessary call to initOfflineRegions")
            return
        }
        offlineManager.listOfflineRegions(object : OfflineManager.ListOfflineRegionsCallback {
            override fun onList(offlineRegions: Array<OfflineRegion>?) {
                val mlRegions = offlineRegions?.toList().orEmpty()
                for (reg in mlRegions) {
                    val region = try {
                        val json = JSONObject(String(reg.metadata))
                        json.optString("region", "Unnamed Region")
                    } catch (_: Exception) {
                        "Unnamed Region"
                    }
                    Log.d(TAG, "EXISTING OFFLINE REGION: ${reg.id}, ${reg.metadata}")


                    val regionGroup = regions.find { reg -> reg.name == region }
                    if (regionGroup == null) {
                        regions.add(OfflineRegionLayerGroup(region, mutableStateListOf(reg)))
                    } else {
                        regionGroup.layers.add(reg)
                    }

                }
                onLoaded(regions)
            }

            override fun onError(error: String) {
                Log.e(TAG, "Failed to list offline regions: $error")
            }
        })
    }

    // First style is considered the base style for linking extra layers
    fun createOfflineRegion(
        region: RegionSelection,
        layers: List<Pair<String, String>>,
        context: Context,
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

        Log.d(
            TAG,
            "Creating offline region: ${region.name}, ${region.minZoom}, ${region.maxZoom}, $bounds"
        )

        regions.add(OfflineRegionLayerGroup(region.name, mutableStateListOf()))
        val currRegionGroup = regions.last()

        for (layer in layers) {
            val metadata = """
                {
                    "region": ${region.name}",
                    "layer": "${layer.first}",
                    "url": "${layer.second}",
                    "bounds": {
                        "latN": ${bounds.latitudeNorth},
                        "lonE": ${bounds.longitudeEast},
                        "latS": ${bounds.latitudeSouth},
                        "lonW": ${bounds.longitudeWest}
                    }
                }
            """.trimIndent().toByteArray()

            val definition = OfflineTilePyramidRegionDefinition(
                layer.second,
                bounds,
                region.minZoom,
                region.maxZoom,
                context.resources.displayMetrics.density
            )

            Log.d(
                TAG,
                "Adding region layer: ${layer.first}, ${layer.second}"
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
                                        "Region ${offlineRegion.id} ${region.name} download complete!"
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
    }

    fun deleteOfflineRegionGroup(regionGroup: OfflineRegionLayerGroup) {
        val layers = regionGroup.layers
        for (layer in layers) {
            deleteOfflineRegionLayerPriv(layer, regionGroup)
        }
        updateRemovedRegionList(regionGroup)
    }

    fun deleteOfflineRegionLayer(
        layer: OfflineRegion,
        regionGroup: OfflineRegionLayerGroup
    ) {
        deleteOfflineRegionLayerPriv(layer, regionGroup)
        if (regionGroup.layers.size == 1) {
            updateRemovedRegionList(regionGroup)
        } else {
            updateRemovedRegionLayer(layer, regionGroup)
        }
    }

    private fun deleteOfflineRegionLayerPriv(
        layer: OfflineRegion,
        regionGroup: OfflineRegionLayerGroup
    ) {
        layer.delete(object : OfflineRegion.OfflineRegionDeleteCallback {
            override fun onDelete() {
                Log.i(TAG, "Region ${regionGroup.name} layer ${layer.id} deleted")
            }

            override fun onError(error: String) {
                Log.e(TAG, "Region ${regionGroup.name} layer ${layer.id} delete $error")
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