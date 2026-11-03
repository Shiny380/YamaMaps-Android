package com.dmcdev.yama.announcements

import android.content.Context
import android.util.AtomicFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileNotFoundException
import java.security.MessageDigest

/**
 * Durable, per-account cache. AtomicFile prevents a crash between local acknowledgement
 * and remote synchronisation from losing the user's acknowledgement.
 */
internal class AnnouncementLocalStore(context: Context) {
    private val directory = File(context.applicationContext.filesDir, "announcement_state")

    suspend fun read(userId: String): AnnouncementCache = withContext(Dispatchers.IO) {
        fileMutex.withLock { readFile(userId) }
    }

    suspend fun update(
        userId: String,
        transform: (AnnouncementCache) -> AnnouncementCache,
    ): AnnouncementCache = withContext(Dispatchers.IO) {
        fileMutex.withLock {
            val updated = transform(readFile(userId))
            writeFile(userId, updated)
            updated
        }
    }

    private fun stateFile(userId: String): AtomicFile {
        require(userId.isNotBlank())
        return AtomicFile(File(directory, "${fileKey(userId)}.json"))
    }

    private fun readFile(userId: String): AnnouncementCache {
        val file = stateFile(userId)
        val raw = try {
            file.openRead().bufferedReader(Charsets.UTF_8).use { it.readText() }
        } catch (_: FileNotFoundException) {
            return AnnouncementCache()
        }
        val json = JSONObject(raw)
        val items = json.optJSONArray("items") ?: JSONArray()
        val pending = json.optJSONArray("pendingAcknowledgements") ?: JSONArray()
        return AnnouncementCache(
            acknowledgedThrough = json.optInt("acknowledgedThrough", 0),
            pendingAcknowledgements = (0 until pending.length()).map { pending.getInt(it) }
                .distinct().sorted(),
            items = (0 until items.length()).map { items.getJSONObject(it).toAnnouncement() },
        )
    }

    private fun writeFile(userId: String, state: AnnouncementCache) {
        check(directory.isDirectory || directory.mkdirs()) { "Unable to create announcement cache" }
        val json = JSONObject().apply {
            put("acknowledgedThrough", state.acknowledgedThrough)
            put("pendingAcknowledgements", JSONArray(state.pendingAcknowledgements))
            put("items", JSONArray().apply {
                state.items.forEach { put(it.toJson()) }
            })
        }
        val file = stateFile(userId)
        val stream = file.startWrite()
        try {
            stream.write(json.toString().toByteArray(Charsets.UTF_8))
            file.finishWrite(stream)
        } catch (error: Throwable) {
            file.failWrite(stream)
            throw error
        }
    }

    companion object {
        // Shared by UI and background workers in the same application process.
        private val fileMutex = Mutex()

        internal fun fileKey(userId: String): String =
            MessageDigest.getInstance("SHA-256").digest(userId.toByteArray(Charsets.UTF_8))
                .joinToString("") { "%02x".format(it) }
    }
}

private fun JSONObject.toAnnouncement() = Announcement(
    id = getInt("id"),
    title = getString("title"),
    summary = getString("summary"),
    contentFormat = getString("contentFormat"),
    bodyMarkdown = if (isNull("bodyMarkdown")) null else getString("bodyMarkdown"),
    expiresAt = if (isNull("expiresAt")) null else getString("expiresAt"),
    minAndroidVersionCode = if (isNull("minAndroidVersionCode")) null else getInt("minAndroidVersionCode"),
    publishedAt = if (isNull("publishedAt")) null else getString("publishedAt"),
)

private fun Announcement.toJson() = JSONObject().apply {
    put("id", id)
    put("title", title)
    put("summary", summary)
    put("contentFormat", contentFormat)
    put("bodyMarkdown", bodyMarkdown)
    put("expiresAt", expiresAt)
    put("minAndroidVersionCode", minAndroidVersionCode)
    put("publishedAt", publishedAt)
}
