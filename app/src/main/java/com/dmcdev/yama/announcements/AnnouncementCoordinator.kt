package com.dmcdev.yama.announcements

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.dmcdev.yama.BuildConfig
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Instant

/** Root-level popup controller; independent of map navigation and screen state. */
internal class AnnouncementCoordinator(
    context: Context,
    private val userId: String,
    private val remoteFactory: () -> AnnouncementRemote = { SupabaseAnnouncementRemote() },
) {
    private val appContext = context.applicationContext
    private val store = AnnouncementLocalStore(appContext)
    private val refreshMutex = Mutex()
    private var cached = AnnouncementCache()
    private var loaded = false
    private var dismissed = false

    var current by mutableStateOf<Announcement?>(null)
        private set
    var hasNext by mutableStateOf(false)
        private set
    var isAcknowledging by mutableStateOf(false)
        private set
    var errorMessage by mutableStateOf<String?>(null)
        private set

    suspend fun loadCached() {
        if (loaded) return
        cached = store.read(userId)
        loaded = true
        publish()
        if (cached.pendingAcknowledgements.isNotEmpty()) {
            runCatching { AnnouncementAckScheduler.enqueue(appContext, userId) }
        }
    }

    suspend fun refresh() = refreshMutex.withLock {
        loadCached()
        // A transient network failure is not a reason to discard the on-disk queue.
        try {
            val remote = remoteFactory()
            val serverCursor = remote.serverCursor()
            val local = store.read(userId)
            var nextCursor = maxOf(serverCursor, local.acknowledgedThrough)
            val fetched = mutableListOf<Announcement>()
            while (true) {
                val page = remote.fetchAfter(nextCursor)
                if (page.isEmpty()) break
                fetched += page
                nextCursor = page.last().id
                val blocked = page.any {
                    !it.isExpired(Instant.now()) &&
                        ((it.minAndroidVersionCode ?: 0) > BuildConfig.VERSION_CODE ||
                            it.contentFormat != "markdown")
                }
                if (page.size < 20 || blocked) break
            }
            cached = store.update(userId) { state ->
                state.confirmServerCursor(serverCursor).appendFetched(fetched)
            }
            publish()
        } catch (_: Exception) {
            // Use cached announcements offline. The next healthy session can refresh.
        }
        if (store.read(userId).pendingAcknowledgements.isNotEmpty()) {
            runCatching { AnnouncementAckScheduler.enqueue(appContext, userId) }
        }
    }

    suspend fun acknowledgeCurrent() {
        if (isAcknowledging) return
        val item = current ?: return
        isAcknowledging = true
        errorMessage = null
        try {
            // Local durable write is the commit point, not the remote RPC.
            cached = store.update(userId) { it.recordAcknowledgement(item.id) }
            publish()
            // WorkManager scheduling is best-effort; a persisted acknowledgement must
            // never be rolled back or presented again because scheduling failed.
            runCatching { AnnouncementAckScheduler.enqueue(appContext, userId) }
        } catch (_: Exception) {
            errorMessage = "Unable to save this announcement as read. Please try again."
        } finally {
            isAcknowledging = false
        }
    }

    fun dismiss() {
        if (isAcknowledging) return
        dismissed = true
        current = null
        errorMessage = null
    }

    private fun publish() {
        if (dismissed) return
        val queue = pendingMarkdownAnnouncements(cached, BuildConfig.VERSION_CODE)
        val currentId = current?.id
        current = queue.firstOrNull { it.id == currentId } ?: queue.firstOrNull()
        hasNext = current?.let { active -> queue.any { it.id > active.id } } == true
    }
}
