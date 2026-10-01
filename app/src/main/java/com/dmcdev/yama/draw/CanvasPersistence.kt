package com.dmcdev.yama.draw

import android.content.Context
import android.util.Log
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.dmcdev.yama.draw.cloud.GeoJsonDocumentMemberUser
import com.dmcdev.yama.draw.cloud.GeoJsonDocumentPermission
import com.google.gson.Gson
import com.google.gson.GsonBuilder
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import java.security.MessageDigest
import java.util.UUID

private const val CANVAS_DATASTORE_NAME = "saved_canvases_v3"
private const val LOG_TAG = "CanvasRepository"
private const val CANVAS_KEY_PREFIX = "saved_canvas_"

private val Context.canvasDataStore by preferencesDataStore(name = CANVAS_DATASTORE_NAME)

data class SavedCanvas(
    val id: String,
    val userId: String,
    val regionId: String,
    val info: CanvasInfo,
    val createdAtEpochMs: Long,
    val updatedAtEpochMs: Long,
    val drawings: List<MapDrawing>,
    val cloud: SavedCanvasCloudState = SavedCanvasCloudState(),
    val publish: SavedCanvasPublishState = SavedCanvasPublishState(),
) {
    val name: String
        get() = info.title.orEmpty()

    val notes: String
        get() = info.notes

    val syncEnabled: Boolean
        get() = cloud.syncEnabled

    val cloudVersion: Int?
        get() = cloud.cloudVersion
}

private data class StoredCanvasRecord(
    val id: String,
    val userId: String,
    val regionId: String,
    val name: String? = null,
    val notes: String? = null,
    val info: CanvasInfo? = null,
    val createdAtEpochMs: Long,
    val updatedAtEpochMs: Long,
    val drawings: List<MapDrawing>,
    val cloud: StoredCanvasCloudState? = null,
    val publish: StoredCanvasPublishState? = null,
) {
    fun toSavedCanvas(): SavedCanvas = SavedCanvas(
        id = id,
        userId = userId,
        regionId = regionId,
        info = info ?: CanvasInfo(
            title = name.orEmpty(),
            notes = notes.orEmpty(),
        ),
        createdAtEpochMs = createdAtEpochMs,
        updatedAtEpochMs = updatedAtEpochMs,
        drawings = drawings.map(MapDrawing::deepCopy),
        cloud = cloud?.toSavedCanvasCloudState() ?: SavedCanvasCloudState(),
        publish = publish?.toSavedCanvasPublishState() ?: SavedCanvasPublishState(),
    )
}

private data class StoredCanvasCloudState(
    val syncEnabled: Boolean? = null,
    val cloudDocumentId: String? = null,
    val cloudVersion: Int? = null,
    val cloudSizeBytes: Long? = null,
    val ownerUserId: String? = null,
    val owner: GeoJsonDocumentMemberUser? = null,
    val permission: GeoJsonDocumentPermission? = null,
    val shareToken: String? = null,
    val directPermission: GeoJsonDocumentPermission? = null,
    val cloudSyncDirty: Boolean? = null,
    val syncStatus: SavedCanvasCloudSyncStatus? = null,
    val syncErrorCode: SavedCanvasCloudErrorCode? = null,
    val syncErrorMessage: String? = null,
    val lastSyncAttemptAtEpochMs: Long? = null,
    val lastSyncSucceededAtEpochMs: Long? = null,
    val deleteState: SavedCanvasCloudDeleteState? = null,
    val deletedAtEpochMs: Long? = null,
    val restrictions: Set<String>? = null,
) {
    fun toSavedCanvasCloudState(): SavedCanvasCloudState = SavedCanvasCloudState(
        syncEnabled = syncEnabled ?: false,
        cloudDocumentId = cloudDocumentId,
        cloudVersion = cloudVersion,
        cloudSizeBytes = cloudSizeBytes,
        ownerUserId = ownerUserId,
        owner = owner,
        permission = permission ?: GeoJsonDocumentPermission.MANAGER,
        shareToken = shareToken,
        directPermission = directPermission,
        cloudSyncDirty = cloudSyncDirty ?: false,
        syncStatus = syncStatus ?: SavedCanvasCloudSyncStatus.LOCAL_ONLY,
        syncErrorCode = syncErrorCode,
        syncErrorMessage = syncErrorMessage,
        lastSyncAttemptAtEpochMs = lastSyncAttemptAtEpochMs,
        lastSyncSucceededAtEpochMs = lastSyncSucceededAtEpochMs,
        deleteState = deleteState ?: SavedCanvasCloudDeleteState.NONE,
        deletedAtEpochMs = deletedAtEpochMs,
        restrictions = restrictions.orEmpty(),
    )
}

private data class StoredCanvasPublishState(
    val publishedDocumentId: String? = null,
    val publishedSlug: String? = null,
    val publishedTitle: String? = null,
    val publishedDescription: String? = null,
    val publishedVisibility: String? = null,
    val publishedModerationStatus: String? = null,
    val publishedSourceVersion: Int? = null,
    val publishedSizeBytes: Long? = null,
    val publishedBbox: List<Double>? = null,
    val publishedCentroid: List<Double>? = null,
    val publishedReportCount: Int? = null,
    val publishedCreatedAt: String? = null,
    val publishedUpdatedAt: String? = null,
) {
    fun toSavedCanvasPublishState(): SavedCanvasPublishState = SavedCanvasPublishState(
        publishedDocumentId = publishedDocumentId,
        publishedSlug = publishedSlug,
        publishedTitle = publishedTitle,
        publishedDescription = publishedDescription,
        publishedVisibility = publishedVisibility,
        publishedModerationStatus = publishedModerationStatus,
        publishedSourceVersion = publishedSourceVersion,
        publishedSizeBytes = publishedSizeBytes,
        publishedBbox = publishedBbox.orEmpty(),
        publishedCentroid = publishedCentroid.orEmpty(),
        publishedReportCount = publishedReportCount,
        publishedCreatedAt = publishedCreatedAt,
        publishedUpdatedAt = publishedUpdatedAt,
    )
}

internal fun encodeSavedCanvases(
    canvases: List<SavedCanvas>,
    gson: Gson = drawingCanvasGson(),
): String = gson.toJson(
    canvases.map { canvas ->
        StoredCanvasRecord(
            id = canvas.id,
            userId = canvas.userId,
            regionId = canvas.regionId,
            info = canvas.info,
            createdAtEpochMs = canvas.createdAtEpochMs,
            updatedAtEpochMs = canvas.updatedAtEpochMs,
            drawings = canvas.drawings,
            cloud = StoredCanvasCloudState(
                syncEnabled = canvas.cloud.syncEnabled,
                cloudDocumentId = canvas.cloud.cloudDocumentId,
                cloudVersion = canvas.cloud.cloudVersion,
                cloudSizeBytes = canvas.cloud.cloudSizeBytes,
                ownerUserId = canvas.cloud.ownerUserId,
                owner = canvas.cloud.owner,
                permission = canvas.cloud.permission,
                shareToken = canvas.cloud.shareToken,
                directPermission = canvas.cloud.directPermission,
                cloudSyncDirty = canvas.cloud.cloudSyncDirty,
                syncStatus = canvas.cloud.syncStatus,
                syncErrorCode = canvas.cloud.syncErrorCode,
                syncErrorMessage = canvas.cloud.syncErrorMessage,
                lastSyncAttemptAtEpochMs = canvas.cloud.lastSyncAttemptAtEpochMs,
                lastSyncSucceededAtEpochMs = canvas.cloud.lastSyncSucceededAtEpochMs,
                deleteState = canvas.cloud.deleteState,
                deletedAtEpochMs = canvas.cloud.deletedAtEpochMs,
                restrictions = canvas.cloud.restrictions,
            ),
            publish = StoredCanvasPublishState(
                publishedDocumentId = canvas.publish.publishedDocumentId,
                publishedSlug = canvas.publish.publishedSlug,
                publishedTitle = canvas.publish.publishedTitle,
                publishedDescription = canvas.publish.publishedDescription,
                publishedVisibility = canvas.publish.publishedVisibility,
                publishedModerationStatus = canvas.publish.publishedModerationStatus,
                publishedSourceVersion = canvas.publish.publishedSourceVersion,
                publishedSizeBytes = canvas.publish.publishedSizeBytes,
                publishedBbox = canvas.publish.publishedBbox,
                publishedCentroid = canvas.publish.publishedCentroid,
                publishedReportCount = canvas.publish.publishedReportCount,
                publishedCreatedAt = canvas.publish.publishedCreatedAt,
                publishedUpdatedAt = canvas.publish.publishedUpdatedAt,
            ),
        )
    },
)

internal fun decodeSavedCanvases(
    rawJson: String,
    gson: Gson = drawingCanvasGson(),
): List<SavedCanvas> {
    val type = object : TypeToken<List<StoredCanvasRecord>>() {}.type
    return gson.fromJson<List<StoredCanvasRecord>>(rawJson, type)
        ?.map(StoredCanvasRecord::toSavedCanvas)
        .orEmpty()
}

internal fun drawingCanvasGson(): Gson = GsonBuilder()
    .registerTypeAdapter(DrawingGeometry::class.java, DrawingGeometryTypeAdapter())
    .create()

internal fun loadAllSavedCanvasesFromEntries(
    entries: Map<String, String>,
    userId: String,
    gson: Gson = drawingCanvasGson(),
): List<SavedCanvas> = buildList {
    entries.forEach { (key, rawJson) ->
        if (!key.startsWith(CANVAS_KEY_PREFIX)) return@forEach
        val decoded = runCatching {
            decodeSavedCanvases(rawJson, gson = gson)
        }.getOrElse { error ->
            Log.w(LOG_TAG, "Failed to decode saved canvases; ignoring corrupted data.", error)
            emptyList()
        }
        decoded
            .filter { canvas -> canvas.userId == userId }
            .forEach(::add)
    }
}.groupBy(SavedCanvas::id)
    .values
    .mapNotNull { canvases -> canvases.maxByOrNull(SavedCanvas::updatedAtEpochMs) }
    .sortedByDescending(SavedCanvas::updatedAtEpochMs)

internal fun mergeSavedCanvas(
    canvases: List<SavedCanvas>,
    savedCanvas: SavedCanvas,
    previousCanvasId: String? = null,
): List<SavedCanvas> {
    val candidateIdsToReplace = buildSet {
        add(savedCanvas.id)
        previousCanvasId?.takeUnless(String::isBlank)?.let(::add)
    }
    return canvases
        .filterNot { it.id in candidateIdsToReplace }
        .plus(savedCanvas.deepCopy())
        .sortedByDescending(SavedCanvas::updatedAtEpochMs)
}

interface SavedCanvasStore {
    suspend fun loadAllCanvases(userId: String): List<SavedCanvas>

    suspend fun loadCanvas(
        userId: String,
        regionId: String,
        canvasId: String,
    ): SavedCanvas?

    suspend fun saveCanvas(
        canvas: SavedCanvas,
        previousCanvasId: String? = null,
    ): SavedCanvas

    suspend fun deleteCanvas(
        userId: String,
        regionId: String,
        canvasId: String,
    ) {
        throw UnsupportedOperationException("Canvas deletion is not supported by this store")
    }
}

class CanvasRepository(
    private val context: Context,
    private val gson: Gson = drawingCanvasGson(),
) : SavedCanvasStore {
    private val _changeToken = MutableStateFlow(0L)
    val changeToken: StateFlow<Long> = _changeToken.asStateFlow()

    suspend fun loadCanvases(
        userId: String,
        regionId: String,
    ): List<SavedCanvas> {
        val preferences = context.canvasDataStore.data.first()
        val serialized = preferences[canvasKey(userId, regionId)] ?: return emptyList()
        return decode(serialized)
            .filter { it.userId == userId && it.regionId == regionId }
            .sortedByDescending(SavedCanvas::updatedAtEpochMs)
    }

    override suspend fun loadAllCanvases(userId: String): List<SavedCanvas> {
        val preferences = context.canvasDataStore.data.first()
        return loadAllSavedCanvasesFromEntries(
            entries = preferences.stringEntries(),
            userId = userId,
            gson = gson,
        )
    }

    override suspend fun loadCanvas(
        userId: String,
        regionId: String,
        canvasId: String,
    ): SavedCanvas? = loadCanvases(userId, regionId)
        .firstOrNull { it.id == canvasId }

    override suspend fun saveCanvas(
        canvas: SavedCanvas,
        previousCanvasId: String?,
    ): SavedCanvas {
        writeCanvases(
            userId = canvas.userId,
            regionId = canvas.regionId,
            canvases = mergeSavedCanvas(
                canvases = loadCanvases(canvas.userId, canvas.regionId),
                savedCanvas = canvas,
                previousCanvasId = previousCanvasId,
            ),
        )
        bumpChangeToken()
        return canvas.deepCopy()
    }

    suspend fun saveCanvas(
        userId: String,
        regionId: String,
        canvasId: String?,
        name: String,
        notes: String = "",
        drawings: List<MapDrawing>,
    ): SavedCanvas {
        val currentCanvases = loadCanvases(userId, regionId)
        val now = System.currentTimeMillis()
        val existingCanvas = canvasId?.let { id ->
            currentCanvases.firstOrNull { it.id == id }
        }

        val savedCanvas = if (existingCanvas != null) {
            existingCanvas.copy(
                info = CanvasInfo(
                    title = name,
                    notes = notes,
                ),
                updatedAtEpochMs = now,
                drawings = drawings.map(MapDrawing::deepCopy),
            )
        } else {
            SavedCanvas(
                id = UUID.randomUUID().toString(),
                userId = userId,
                regionId = regionId,
                info = CanvasInfo(
                    title = name,
                    notes = notes,
                ),
                createdAtEpochMs = now,
                updatedAtEpochMs = now,
                drawings = drawings.map(MapDrawing::deepCopy),
            )
        }

        writeCanvases(
            userId = userId,
            regionId = regionId,
            canvases = mergeSavedCanvas(currentCanvases, savedCanvas),
        )
        bumpChangeToken()
        return savedCanvas
    }

    override suspend fun deleteCanvas(
        userId: String,
        regionId: String,
        canvasId: String,
    ) {
        val remainingCanvases = loadCanvases(userId, regionId)
            .filterNot { it.id == canvasId }
        writeCanvases(userId, regionId, remainingCanvases)
        bumpChangeToken()
    }

    private suspend fun writeCanvases(
        userId: String,
        regionId: String,
        canvases: List<SavedCanvas>,
    ) {
        context.canvasDataStore.edit { preferences ->
            preferences[canvasKey(userId, regionId)] =
                encodeSavedCanvases(
                    canvases.sortedByDescending(SavedCanvas::updatedAtEpochMs),
                    gson = gson,
                )
        }
    }

    private fun decode(rawJson: String): List<SavedCanvas> {
        return runCatching {
            decodeSavedCanvases(rawJson, gson = gson)
        }.getOrElse {
            Log.w(LOG_TAG, "Failed to decode saved canvases; ignoring corrupted data.", it)
            emptyList()
        }
    }

    private fun canvasKey(
        userId: String,
        regionId: String,
    ) =
        stringPreferencesKey("${CANVAS_KEY_PREFIX}${stableKeyPart(userId)}_${stableKeyPart(regionId)}")

    private fun stableKeyPart(value: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(value.toByteArray())
        return digest.joinToString(separator = "") { byte -> "%02x".format(byte) }
    }

    private fun bumpChangeToken() {
        _changeToken.value += 1L
    }
}

private fun SavedCanvas.deepCopy(): SavedCanvas = copy(
    drawings = drawings.map(MapDrawing::deepCopy),
    cloud = cloud.copy(restrictions = cloud.restrictions.toSet()),
    publish = publish.copy(
        publishedBbox = publish.publishedBbox.toList(),
        publishedCentroid = publish.publishedCentroid.toList(),
    ),
)

private fun Preferences.stringEntries(): Map<String, String> = buildMap {
    asMap().forEach { (key, value) ->
        (value as? String)?.let { put(key.name, it) }
    }
}
