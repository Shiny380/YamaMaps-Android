package com.dmcdev.yama.announcements

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.dmcdev.yama.auth.SupabaseAuthRepository
import kotlinx.coroutines.CancellationException

internal const val ANNOUNCEMENT_HISTORY_PAGE_SIZE = 20

/** Keyset pagination uses the last *fetched* ID, not an offset or a read receipt. */
internal fun historyNextBeforeId(page: List<Announcement>, limit: Int): Int? =
    page.lastOrNull()?.id?.takeIf { page.size == limit }

internal fun cachedAnnouncementHistory(
    cache: AnnouncementCache,
): List<Announcement> = cache.items
    .asSequence()
    .filter { it.id <= cache.acknowledgedThrough && it.contentFormat == "markdown" }
    .distinctBy { it.id }
    .sortedByDescending(Announcement::id)
    .toList()

internal fun mergeAnnouncementHistory(
    existing: List<Announcement>,
    fetched: List<Announcement>,
): List<Announcement> = (existing + fetched)
    .associateBy(Announcement::id)
    .values.sortedByDescending(Announcement::id)

/**
 * Settings history is read-only: no acknowledgement calls, no change to the
 * read cursor. Cached pages can be opened without connectivity.
 */
internal class AnnouncementHistoryController(
    context: Context,
    private val userId: String,
    private val remoteFactory: () -> AnnouncementRemote = {
        check(SupabaseAuthRepository.currentUser()?.id == userId) {
            "Authenticated account does not match announcement history."
        }
        SupabaseAnnouncementRemote(userId)
    },
) {
    private val store = AnnouncementLocalStore(context.applicationContext)
    private var started = false
    private var upperBound = 0
    private var nextBeforeId: Int? = null

    var announcements by mutableStateOf<List<Announcement>>(emptyList())
        private set
    var isLoading by mutableStateOf(false)
        private set
    var hasMore by mutableStateOf(false)
        private set
    var errorMessage by mutableStateOf<String?>(null)
        private set

    suspend fun start() {
        if (started) return
        started = true
        try {
            val cached = store.read(userId)
            upperBound = cached.acknowledgedThrough
            announcements = cachedAnnouncementHistory(cached)
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            // An unreadable cache must not be overwritten with empty state.
            started = false
            errorMessage = "Unable to load saved announcements."
            return
        }
        loadFirstPage()
    }

    suspend fun retry() {
        if (isLoading) return
        if (!started) {
            start()
        } else if (nextBeforeId == null) {
            loadFirstPage()
        } else {
            loadNextPage()
        }
    }

    suspend fun loadNextPage() {
        if (!hasMore || isLoading || errorMessage != null) return
        fetchPage(reset = false)
    }

    private suspend fun loadFirstPage() {
        fetchPage(reset = true)
    }

    private suspend fun fetchPage(reset: Boolean) {
        if (isLoading) return
        isLoading = true
        errorMessage = null
        try {
            val remote = remoteFactory()
            if (reset) {
                // Local acknowledgements may still be queued while offline.
                val serverCursor = remote.serverCursor()
                // Reconcile the server-confirmed cursor so these history pages
                // remain visible offline on subsequent visits. This sends no ack.
                val state = store.update(userId) { it.confirmServerCursor(serverCursor) }
                upperBound = maxOf(upperBound, state.acknowledgedThrough)
                announcements = mergeAnnouncementHistory(
                    announcements,
                    cachedAnnouncementHistory(state),
                )
            }
            if (upperBound <= 0) {
                nextBeforeId = null
                hasMore = false
                return
            }
            val page = remote.fetchHistory(
                throughId = upperBound,
                beforeId = if (reset) null else nextBeforeId,
                limit = ANNOUNCEMENT_HISTORY_PAGE_SIZE,
            )
            val next = historyNextBeforeId(page, ANNOUNCEMENT_HISTORY_PAGE_SIZE)
            // Preserve cached history while fetching newer or missing pages.
            announcements = mergeAnnouncementHistory(announcements, page)
            // Add history bodies to the existing per-user offline cache.
            store.update(userId) { state -> state.appendFetched(page) }
            nextBeforeId = next
            hasMore = next != null
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            // Preserve the cached/previous pages. A manual retry is available.
            errorMessage = "Unable to load announcements. Check your connection and retry."
        } finally {
            isLoading = false
        }
    }
}
