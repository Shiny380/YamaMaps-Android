package com.dmcdev.yama.draw

import android.content.Context
import android.util.Log
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.google.gson.Gson
import com.google.gson.GsonBuilder
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.flow.first
import java.security.MessageDigest
import java.util.UUID

private const val CANVAS_DATASTORE_NAME = "saved_canvases_v2"
private const val LOG_TAG = "CanvasRepository"

private val Context.canvasDataStore by preferencesDataStore(name = CANVAS_DATASTORE_NAME)

data class SavedCanvas(
    val id: String,
    val userId: String,
    val regionId: String,
    val info: CanvasInfo,
    val createdAtEpochMs: Long,
    val updatedAtEpochMs: Long,
    val drawings: List<MapDrawing>,
) {
    val name: String
        get() = info.title.orEmpty()

    val notes: String
        get() = info.notes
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

class CanvasRepository(
    private val context: Context,
    private val gson: Gson = drawingCanvasGson(),
) {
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

    suspend fun saveCanvas(
        userId: String,
        regionId: String,
        canvasId: String?,
        name: String,
        notes: String = "",
        drawings: List<MapDrawing>,
    ): SavedCanvas {
        val currentCanvases = loadCanvases(userId, regionId).toMutableList()
        val now = System.currentTimeMillis()
        val existingIndex = canvasId?.let { id ->
            currentCanvases.indexOfFirst { it.id == id }
        } ?: -1

        val savedCanvas = if (existingIndex >= 0) {
            currentCanvases[existingIndex].copy(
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

        if (existingIndex >= 0) {
            currentCanvases[existingIndex] = savedCanvas
        } else {
            currentCanvases.add(savedCanvas)
        }

        writeCanvases(userId, regionId, currentCanvases)
        return savedCanvas
    }

    suspend fun deleteCanvas(
        userId: String,
        regionId: String,
        canvasId: String,
    ) {
        val remainingCanvases = loadCanvases(userId, regionId)
            .filterNot { it.id == canvasId }
        writeCanvases(userId, regionId, remainingCanvases)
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
    ) = stringPreferencesKey("saved_canvas_${stableKeyPart(userId)}_${stableKeyPart(regionId)}")

    private fun stableKeyPart(value: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(value.toByteArray())
        return digest.joinToString(separator = "") { byte -> "%02x".format(byte) }
    }
}
