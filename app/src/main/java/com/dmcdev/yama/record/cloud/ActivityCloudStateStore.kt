package com.dmcdev.yama.record.cloud

import android.content.Context
import com.dmcdev.yama.record.SavedRouteRecording
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest
import java.util.UUID

internal enum class ActivityCloudSyncStatus {
    LOCAL_ONLY,
    WAITING,
    SYNCING,
    SYNCED,
    REMOTE_MISSING,
    DISABLED,
    PAUSED_PRO,
    FAILED,
    DELETING,
}

internal data class ActivityCloudState(
    val activityId: String,
    val filePath: String,
    val contentHash: String,
    val syncedContentHash: String? = null,
    val serverVersion: Int? = null,
    val status: ActivityCloudSyncStatus = ActivityCloudSyncStatus.LOCAL_ONLY,
    val lastError: String? = null,
    val retryCount: Int = 0,
    val nextRetryAtEpochMs: Long? = null,
)

/** Durable, user-scoped sync metadata. GPX remains source of truth for activity bytes. */
internal class ActivityCloudStateStore(private val filesDir: File) {
    constructor(context: Context) : this(context.filesDir)

    fun find(userId: String, recording: SavedRouteRecording): ActivityCloudState? =
        read(userId).firstOrNull { it.filePath == recording.backingFile.absolutePath }

    fun all(userId: String): List<ActivityCloudState> = read(userId)

    fun ensure(userId: String, recording: SavedRouteRecording): ActivityCloudState {
        val existing = find(userId, recording)
        val hash = sha256(recording.backingFile.readBytes())
        return existing?.copy(contentHash = hash) ?: ActivityCloudState(
            activityId = UUID.randomUUID().toString(),
            filePath = recording.backingFile.absolutePath,
            contentHash = hash,
        ).also { state -> replace(userId, state) }
    }

    fun registerRestored(
        userId: String,
        recording: SavedRouteRecording,
        activityId: String,
        version: Int,
    ) {
        val contentHash = sha256(recording.backingFile.readBytes())
        replace(
            userId,
            ActivityCloudState(
                activityId = activityId,
                filePath = recording.backingFile.absolutePath,
                contentHash = contentHash,
                syncedContentHash = contentHash,
                serverVersion = version,
                status = ActivityCloudSyncStatus.SYNCED,
            ),
        )
    }

    fun replace(userId: String, state: ActivityCloudState) {
        val states = read(userId).filterNot { it.activityId == state.activityId } + state
        write(userId, states)
    }

    fun remove(userId: String, activityId: String) {
        write(userId, read(userId).filterNot { it.activityId == activityId })
    }

    fun move(
        userId: String,
        oldRecording: SavedRouteRecording,
        updatedRecording: SavedRouteRecording
    ) {
        find(userId, oldRecording)?.let { state ->
            replace(userId, state.copy(filePath = updatedRecording.backingFile.absolutePath))
        }
    }

    private fun read(userId: String): List<ActivityCloudState> {
        val file = stateFile(userId)
        if (!file.exists()) return emptyList()
        return runCatching {
            val array = JSONObject(file.readText()).optJSONArray("activities") ?: JSONArray()
            buildList {
                for (index in 0 until array.length()) {
                    val item = array.getJSONObject(index)
                    add(
                        ActivityCloudState(
                            activityId = item.getString("activityId"),
                            filePath = item.getString("filePath"),
                            contentHash = item.getString("contentHash"),
                            syncedContentHash = item.optString("syncedContentHash")
                                .takeIf(String::isNotBlank),
                            serverVersion = item.takeIf { it.has("serverVersion") && !it.isNull("serverVersion") }
                                ?.getInt("serverVersion"),
                            status = runCatching {
                                ActivityCloudSyncStatus.valueOf(item.getString("status"))
                            }.getOrDefault(ActivityCloudSyncStatus.LOCAL_ONLY),
                            lastError = item.optString("lastError").takeIf(String::isNotBlank),
                            retryCount = item.optInt("retryCount", 0).coerceAtLeast(0),
                            nextRetryAtEpochMs = item.takeIf {
                                it.has("nextRetryAtEpochMs") && !it.isNull("nextRetryAtEpochMs")
                            }?.getLong("nextRetryAtEpochMs"),
                        ),
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun write(userId: String, states: List<ActivityCloudState>) {
        val output = JSONObject().put("activities", JSONArray().apply {
            states.forEach { state ->
                put(JSONObject().apply {
                    put("activityId", state.activityId)
                    put("filePath", state.filePath)
                    put("contentHash", state.contentHash)
                    put("syncedContentHash", state.syncedContentHash)
                    put("serverVersion", state.serverVersion)
                    put("status", state.status.name)
                    put("lastError", state.lastError)
                    put("retryCount", state.retryCount)
                    put("nextRetryAtEpochMs", state.nextRetryAtEpochMs)
                })
            }
        })
        val target = stateFile(userId)
        target.parentFile?.mkdirs()
        val temporary = File(target.parentFile, "${target.name}.tmp")
        temporary.writeText(output.toString())
        check(temporary.renameTo(target)) { "Failed to persist activity sync state." }
    }

    private fun stateFile(userId: String): File = File(
        File(filesDir, "activity_cloud"),
        "${sha256(userId.toByteArray())}.json",
    )

    companion object {
        fun sha256(bytes: ByteArray): String = MessageDigest.getInstance("SHA-256")
            .digest(bytes)
            .joinToString("") { "%02x".format(it) }
    }
}
