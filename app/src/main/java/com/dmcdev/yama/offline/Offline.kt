package com.dmcdev.yama.offline


import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.dmcdev.yama.draw.GeoPoint
import com.dmcdev.yama.draw.RectangleCornerHandle
import com.dmcdev.yama.draw.RectangleGeometry
import com.dmcdev.yama.renameOfflineRegionMetadataUserLabel
import com.dmcdev.yama.utils.getStyleIdFromURL
import com.dmcdev.yama.utils.validCoordinates
import com.dmcdev.yama.utils.verticesToBounds
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import org.json.JSONArray
import org.json.JSONObject
import org.maplibre.android.MapLibre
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
import java.util.UUID
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException


// TODO: remove and avoid this approach and just copy the entire data object to update the UI
data class RememberRegionSelection(val verticesDefault: List<LatLng> = emptyList()) {
    var vertices = mutableStateOf<List<LatLng>>(emptyList())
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
    var userLabel: String
    var minZoom: Double
    var maxZoom: Double

    init {
        vertices = rememberRegionSelection.currentRectangleVertices()
        userLabel = rememberRegionSelection.userLabel
        minZoom = rememberRegionSelection.minZoom.value
        maxZoom = rememberRegionSelection.maxZoom.value
    }
}

internal fun RememberRegionSelection.currentRectangleGeometry(): RectangleGeometry? =
    vertices.value.toAxisAlignedRectangleGeometry()

internal fun RememberRegionSelection.currentRectangleVertices(): List<LatLng> =
    currentRectangleGeometry()?.toLatLngVertices().orEmpty()

internal fun RememberRegionSelection.setRectangleFromCorners(
    firstCorner: LatLng,
    secondCorner: LatLng,
) {
    val rectangle = RectangleGeometry.fromCorners(
        firstCorner = GeoPoint.fromLatLng(firstCorner),
        secondCorner = GeoPoint.fromLatLng(secondCorner),
        rotationDegrees = 0.0,
    )
    vertices.value = rectangle.toLatLngVertices()
}

internal fun RememberRegionSelection.normalizeToRectangle() {
    vertices.value = currentRectangleVertices()
}

internal fun RememberRegionSelection.updateRectangleCorner(
    corner: RectangleCornerHandle,
    newCorner: LatLng,
) {
    val rectangle = currentRectangleGeometry() ?: return
    val updatedRectangle = rectangle.moveCorner(
        corner = corner,
        newPoint = GeoPoint.fromLatLng(newCorner),
    )
    vertices.value = updatedRectangle.toLatLngVertices()
}

internal fun RememberRegionSelection.setVerticesAsRectangle(vertices: List<LatLng>) {
    val rectangle = vertices.toAxisAlignedRectangleGeometry()
    this.vertices.value = rectangle?.toLatLngVertices().orEmpty()
}

internal fun List<LatLng>.toAxisAlignedRectangleGeometry(): RectangleGeometry? {
    if (size < 2) return null
    return RectangleGeometry.fromRenderPoints(map(GeoPoint::fromLatLng))
}

internal fun RectangleGeometry.toLatLngVertices(): List<LatLng> =
    renderPoints().map(GeoPoint::toLatLng)

data class OfflineRegionItem(
    val id: String,
    val userLabel: String,
    val bounds: LatLngBounds,
    val offlineRegion: OfflineRegion,
    val sourceRegionId: String? = null,
    val isDefaultRegion: Boolean = false,
    val isHidden: Boolean = false,
    val downloadPercent: Int? = null,
)

class OfflineRegionManager(context: Context) {

    private val TAG = "OfflineRegMan"
    private val appContext = context.applicationContext

    init {
        // OfflineManager depends on MapLibre singleton initialization.
        MapLibre.getInstance(appContext)
    }

    private val offlineManager: OfflineManager by lazy {
        OfflineManager.getInstance(appContext)
    }
    private val mainHandler = Handler(Looper.getMainLooper())
    private val regionsLock = Any()
    private val _allRegions = MutableStateFlow<List<OfflineRegionItem>>(emptyList())
    private val _regions = MutableStateFlow<List<OfflineRegionItem>>(emptyList())
    val regions: StateFlow<List<OfflineRegionItem>> = _regions.asStateFlow()

    private fun defaultRegionIdFor(sourceRegionId: String): String =
        "region-default-$sourceRegionId"

    private fun mutateRegions(transform: (List<OfflineRegionItem>) -> List<OfflineRegionItem>) {
        synchronized(regionsLock) {
            val updated = transform(_allRegions.value)
            _allRegions.value = updated
            _regions.value = updated.filterNot { it.isHidden }
        }
    }

    private fun calculateProgressPercent(status: OfflineRegionStatus): Int {
        if (status.requiredResourceCount <= 0) return 0
        return ((100L * status.completedResourceCount) / status.requiredResourceCount).toInt()
            .coerceIn(0, 100)
    }

    private fun updateRegionProgress(downloadId: String, percent: Int?) {
        val updateBlock = {
            mutateRegions { currentRegions ->
                currentRegions.map { region ->
                    if (region.id == downloadId) region.copy(downloadPercent = percent) else region
                }
            }
        }
        if (Looper.myLooper() == Looper.getMainLooper()) {
            updateBlock()
        } else {
            mainHandler.post { updateBlock() }
        }
    }

    private fun updateRegionUserLabel(downloadId: String, userLabel: String) {
        val updateBlock = {
            mutateRegions { currentRegions ->
                currentRegions.map { region ->
                    if (region.id == downloadId) region.copy(userLabel = userLabel) else region
                }
            }
        }
        if (Looper.myLooper() == Looper.getMainLooper()) {
            updateBlock()
        } else {
            mainHandler.post { updateBlock() }
        }
    }

    private fun refreshRegionProgress(
        offlineRegion: OfflineRegion,
        downloadId: String
    ) {
        offlineRegion.getStatus(object : OfflineRegion.OfflineRegionStatusCallback {
            override fun onStatus(status: OfflineRegionStatus?) {
                val progress = status?.let(::calculateProgressPercent) ?: return
                Log.d(TAG, "Initial progress for $downloadId: $progress%")
                updateRegionProgress(downloadId, progress.takeUnless { it >= 100 })
            }

            override fun onError(error: String?) {
                Log.e(TAG, "Failed to fetch status for $downloadId: $error")
            }
        })
    }

    private fun attachProgressObserver(
        offlineRegion: OfflineRegion,
        downloadId: String,
        userLabel: String
    ) {
        offlineRegion.setObserver(object : OfflineRegion.OfflineRegionObserver {
            override fun onStatusChanged(status: OfflineRegionStatus) {
                val progress = calculateProgressPercent(status)
                Log.d(TAG, "Progress for $downloadId: $progress%")
                updateRegionProgress(downloadId, progress.takeUnless { it >= 100 })

                if (status.isComplete) {
                    Log.d(TAG, "Region ${offlineRegion.id} $userLabel download complete!")
                }
            }

            override fun onError(error: OfflineRegionError) {
                Log.e(TAG, "Region error for $downloadId: ${error.message}")
            }

            override fun mapboxTileCountLimitExceeded(limit: Long) {
                Log.w(TAG, "Tile count limit exceeded for $downloadId: $limit")
            }
        })

    }

    fun initOfflineRegions() {
        offlineManager.clearAmbientCache(null)
        if (_allRegions.value.isNotEmpty()) {
            Log.w(TAG, "unnecessary call to initOfflineRegions")
            return
        }
        offlineManager.listOfflineRegions(object : OfflineManager.ListOfflineRegionsCallback {
            override fun onList(offlineRegions: Array<OfflineRegion>?) {
                val mlRegions = offlineRegions?.toList().orEmpty()
                for (reg in mlRegions) {
                    val json = try {
                        JSONObject(String(reg.metadata))
                    } catch (_: Exception) {
                        Log.e(TAG, "Unable to parse metadata for region ${reg.id}")
                        continue
                    }
                    val downloadId = try {
                        json.optString("region_id").ifBlank { reg.id.toString() }
                    } catch (_: Exception) {
                        reg.id.toString()
                    }
                    val userLabel = try {
                        json.optString("user_label", "Unnamed Region")
                    } catch (_: Exception) {
                        "Unnamed Region"
                    }
                    val sourceRegionId = json.optString("source_region_id")
                        .takeUnless { it.isBlank() || it == "null" }
                    val isDefaultRegion = json.optBoolean("is_default_region", false)
                    val isHidden = json.optBoolean("is_hidden", false)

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

                    mutateRegions {
                        it + OfflineRegionItem(
                            id = downloadId,
                            userLabel = userLabel,
                            bounds = bounds,
                            offlineRegion = reg,
                            sourceRegionId = sourceRegionId,
                            isDefaultRegion = isDefaultRegion,
                            isHidden = isHidden,
                            downloadPercent = null,
                        )
                    }
                    attachProgressObserver(
                        offlineRegion = reg,
                        downloadId = downloadId,
                        userLabel = userLabel
                    )
                    refreshRegionProgress(
                        offlineRegion = reg,
                        downloadId = downloadId
                    )
                    reg.setDownloadState(OfflineRegion.STATE_ACTIVE)
                }
            }

            override fun onError(error: String) {
                Log.e(TAG, "Failed to list offline regions: $error")
            }
        })
    }

    fun createOfflineRegion(
        region: RegionSelection,
        regionId: String,
        sourceRegionName: String,
        styleUri: String,
        onlineStyleUri: String,
        sourceRegionBounds: LatLngBounds,
        defaultRegionMinZoom: Double,
        styleId: String? = getStyleIdFromURL(styleUri),
        context: Context,
        selectedSourceIds: List<String> = emptyList(),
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
        ensureDefaultRegionExists(
            sourceRegionId = regionId,
            sourceRegionName = sourceRegionName,
            sourceRegionBounds = sourceRegionBounds,
            onlineStyleUri = onlineStyleUri,
            defaultRegionMinZoom = defaultRegionMinZoom,
            context = context,
            onError = onError,
            onComplete = {
                val downloadId = UUID.randomUUID().toString()
                Log.d(
                    TAG,
                    "Creating offline region: ${region.userLabel}, $downloadId, ${region.minZoom}, ${region.maxZoom}, $bounds"
                )
                Log.d(
                    TAG,
                    "Selected tilesets for offline region ${region.userLabel}: $selectedSourceIds"
                )
                Log.d(TAG, "Style URI for offline region ${region.userLabel}: $styleUri")

                createOfflineRegionInternal(
                    downloadId = downloadId,
                    userLabel = region.userLabel,
                    sourceRegionId = regionId,
                    sourceRegionName = sourceRegionName,
                    styleUri = styleUri,
                    styleId = styleId,
                    bounds = bounds,
                    minZoom = region.minZoom,
                    maxZoom = region.maxZoom,
                    context = context,
                    selectedSourceIds = selectedSourceIds,
                    isDefaultRegion = false,
                    isHidden = false,
                    onError = onError,
                )
            }
        )
    }

    fun deleteOfflineRegion(region: OfflineRegionItem) {
        deleteOfflineRegionInternal(region, allowCascade = true)
    }

    suspend fun renameOfflineRegion(region: OfflineRegionItem, requestedName: String) {
        val trimmedName = requestedName.trim()
        if (trimmedName.isEmpty()) return

        val metadataJson = runCatching {
            String(region.offlineRegion.metadata, Charsets.UTF_8)
        }.getOrElse { exception ->
            throw IllegalStateException(
                "Failed to read offline region metadata for ${region.id}",
                exception,
            )
        }
        val updatedMetadataJson = renameOfflineRegionMetadataUserLabel(
            metadataJson = metadataJson,
            userLabel = trimmedName,
        )
            ?: throw IllegalStateException("Failed to rewrite offline region metadata for ${region.id}")

        suspendCancellableCoroutine<Unit> { continuation ->
            region.offlineRegion.updateMetadata(
                updatedMetadataJson.toByteArray(Charsets.UTF_8),
                object : OfflineRegion.OfflineRegionUpdateMetadataCallback {
                    override fun onUpdate(metadata: ByteArray) {
                        updateRegionUserLabel(region.id, trimmedName)
                        if (continuation.isActive) {
                            continuation.resume(Unit)
                        }
                    }

                    override fun onError(error: String) {
                        if (continuation.isActive) {
                            continuation.resumeWithException(
                                IllegalStateException(
                                    "Failed to rename offline region ${region.id}: $error",
                                ),
                            )
                        }
                    }
                },
            )
        }
    }

    private fun createOfflineRegionInternal(
        downloadId: String,
        userLabel: String,
        sourceRegionId: String?,
        sourceRegionName: String?,
        styleUri: String,
        styleId: String?,
        bounds: LatLngBounds,
        minZoom: Double,
        maxZoom: Double,
        context: Context,
        selectedSourceIds: List<String>,
        isDefaultRegion: Boolean,
        isHidden: Boolean,
        onError: (String) -> Unit,
        onCreated: () -> Unit = {},
    ) {
        val metadataObj = JSONObject().apply {
            put("region_id", downloadId)
            put("source_region_id", sourceRegionId ?: JSONObject.NULL)
            put("source_region_name", sourceRegionName ?: JSONObject.NULL)
            put("user_label", userLabel)
            put("url", styleUri)
            put("style_id", styleId ?: JSONObject.NULL)
            put("selected_source_ids", JSONArray(selectedSourceIds))
            put("is_default_region", isDefaultRegion)
            put("is_hidden", isHidden)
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
            minZoom,
            maxZoom,
            context.resources.displayMetrics.density
        )

        offlineManager.createOfflineRegion(
            definition, metadata, object : OfflineManager.CreateOfflineRegionCallback {
                override fun onCreate(offlineRegion: OfflineRegion) {
                    mutateRegions {
                        it + OfflineRegionItem(
                            id = downloadId,
                            userLabel = userLabel,
                            bounds = bounds,
                            offlineRegion = offlineRegion,
                            sourceRegionId = sourceRegionId,
                            isDefaultRegion = isDefaultRegion,
                            isHidden = isHidden,
                            downloadPercent = null,
                        )
                    }
                    attachProgressObserver(
                        offlineRegion = offlineRegion,
                        downloadId = downloadId,
                        userLabel = userLabel
                    )
                    refreshRegionProgress(
                        offlineRegion = offlineRegion,
                        downloadId = downloadId
                    )
                    offlineRegion.setDownloadState(OfflineRegion.STATE_ACTIVE)
                    onCreated()
                }

                override fun onError(error: String) {
                    Log.e(TAG, "Failed to create offline region: $error")
                    onError(error)
                }
            })
    }

    private fun ensureDefaultRegionExists(
        sourceRegionId: String,
        sourceRegionName: String,
        sourceRegionBounds: LatLngBounds,
        onlineStyleUri: String,
        defaultRegionMinZoom: Double,
        context: Context,
        onError: (String) -> Unit,
        onComplete: () -> Unit,
    ) {
        val existingDefault = _allRegions.value.any {
            it.sourceRegionId == sourceRegionId && it.isDefaultRegion
        }
        if (existingDefault) {
            onComplete()
            return
        }
        val normalizedDefaultMinZoom = defaultRegionMinZoom.coerceAtLeast(0.0)

        val defaultDownloadId = defaultRegionIdFor(sourceRegionId)
        Log.d(
            TAG,
            "Creating default hidden region for source=$sourceRegionId style=$onlineStyleUri id=$defaultDownloadId zoom=$normalizedDefaultMinZoom"
        )
        createOfflineRegionInternal(
            downloadId = defaultDownloadId,
            userLabel = defaultDownloadId,
            sourceRegionId = sourceRegionId,
            sourceRegionName = sourceRegionName,
            styleUri = onlineStyleUri,
            styleId = getStyleIdFromURL(onlineStyleUri),
            bounds = sourceRegionBounds,
            minZoom = normalizedDefaultMinZoom,
            maxZoom = normalizedDefaultMinZoom,
            context = context,
            selectedSourceIds = emptyList(),
            isDefaultRegion = true,
            isHidden = true,
            onError = onError,
            onCreated = onComplete,
        )
    }

    private fun deleteOfflineRegionInternal(region: OfflineRegionItem, allowCascade: Boolean) {
        region.offlineRegion.delete(object : OfflineRegion.OfflineRegionDeleteCallback {
            override fun onDelete() {
                Log.i(TAG, "Region ${region.userLabel} deleted")
                mutateRegions { currentRegions ->
                    currentRegions.filterNot { it.id == region.id }
                }
                if (!allowCascade) return

                val sourceRegionId = region.sourceRegionId ?: return
                if (region.isDefaultRegion) return

                val hasUserRegionsRemaining = _allRegions.value.any {
                    it.sourceRegionId == sourceRegionId && !it.isDefaultRegion
                }
                if (hasUserRegionsRemaining) return

                val defaultRegion = _allRegions.value.firstOrNull {
                    it.sourceRegionId == sourceRegionId && it.isDefaultRegion
                } ?: return
                Log.i(
                    TAG,
                    "Deleting orphaned default region ${defaultRegion.userLabel} for source=$sourceRegionId"
                )
                deleteOfflineRegionInternal(defaultRegion, allowCascade = false)
            }

            override fun onError(error: String) {
                Log.e(TAG, "Region ${region.userLabel} delete $error")
            }
        })
    }
}

fun getStylePathFromUrl(urlString: String): String {
    val url = URL(urlString)
    return url.path.substring(1)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SavedRegionsScreen(
    regions: List<OfflineRegionItem>,
    modifier: Modifier = Modifier,
    onRegionClicked: (OfflineRegionItem) -> Unit,
    onRegionRenameRequested: (OfflineRegionItem) -> Unit,
    pendingRegionRename: OfflineRegionItem? = null,
    renameRegionName: String = "",
    onRenameRegionNameChange: (String) -> Unit = {},
    onDismissRegionRename: () -> Unit = {},
    onConfirmRegionRename: () -> Unit = {},
    onRegionDeleted: (OfflineRegionItem) -> Unit,
    showTopBar: Boolean = true,
) {
    val content: @Composable (Modifier) -> Unit = { contentModifier ->
        Box(
            modifier = contentModifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.surface)
                .clickable(
                    interactionSource = null, indication = null, onClick = {})
        ) {
            if (regions.isEmpty()) {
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
                    items(regions) { region ->
                        OfflineRegionItemCard(
                            region,
                            onClick = { onRegionClicked(region) },
                            onRegionRenameRequested = { onRegionRenameRequested(region) },
                            onRegionDeleted = { onRegionDeleted(region) },
                        )
                    }
                }
            }
        }
    }
    if (showTopBar) {
        Scaffold(
            modifier = modifier,
            topBar = {
                TopAppBar(
                    title = { Text("Downloaded Regions") })
            },
        ) { padding ->
            content(Modifier.padding(padding))
        }
    } else {
        content(modifier)
    }

    pendingRegionRename?.let {
        OfflineRegionRenameDialog(
            regionName = renameRegionName,
            onRegionNameChange = onRenameRegionNameChange,
            onDismiss = onDismissRegionRename,
            onConfirm = onConfirmRegionRename,
        )
    }
}

@Composable
fun OfflineRegionItemCard(
    region: OfflineRegionItem,
    onClick: () -> Unit,
    onRegionRenameRequested: () -> Unit,
    onRegionDeleted: () -> Unit,
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() },
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, top = 8.dp, end = 4.dp, bottom = 8.dp),
            horizontalArrangement = Arrangement.Start,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier.weight(0.4f),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = region.userLabel,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Box(
                modifier = Modifier.weight(1f),
                contentAlignment = Alignment.CenterEnd
            ) {
                region.downloadPercent?.let { downloadPercent ->
                    Text(
                        text = "$downloadPercent%",
                        modifier = Modifier.fillMaxWidth(),
                        style = MaterialTheme.typography.bodyMedium,
                        textAlign = TextAlign.End
                    )
                }
            }
            Spacer(Modifier.width(8.dp))
            var expandedMenu by remember { mutableStateOf(false) }
            Box {
                IconButton(onClick = { expandedMenu = !expandedMenu }) {
                    Icon(Icons.Default.MoreVert, contentDescription = "More options")
                }
                DropdownMenu(
                    expanded = expandedMenu,
                    onDismissRequest = { expandedMenu = false },
                ) {
                    DropdownMenuItem(
                        text = { Text("Rename") },
                        leadingIcon = {
                            Icon(Icons.Default.Edit, contentDescription = null)
                        },
                        onClick = {
                            expandedMenu = false
                            onRegionRenameRequested()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("Delete") },
                        leadingIcon = {
                            Icon(Icons.Default.Delete, contentDescription = null)
                        },
                        onClick = {
                            expandedMenu = false
                            onRegionDeleted()
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun OfflineRegionRenameDialog(
    regionName: String,
    onRegionNameChange: (String) -> Unit,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    val trimmedRegionName = regionName.trim()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Rename saved region") },
        text = {
            OutlinedTextField(
                value = regionName,
                onValueChange = onRegionNameChange,
                singleLine = true,
                label = { Text("Region name") },
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Sentences,
                ),
            )
        },
        confirmButton = {
            TextButton(
                onClick = onConfirm,
                enabled = trimmedRegionName.isNotEmpty(),
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        },
    )
}
