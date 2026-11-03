package com.dmcdev.yama.announcements

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.dmcdev.yama.auth.SupabaseAuthRepository
import com.dmcdev.yama.auth.SupabaseClientProvider
import com.dmcdev.yama.auth.UserManager
import kotlinx.coroutines.CancellationException

/** Network-constrained retry survives app termination and connectivity loss. */
internal object AnnouncementAckScheduler {
    fun enqueue(context: Context, userId: String) {
        val request = OneTimeWorkRequestBuilder<AnnouncementAckWorker>()
            .setConstraints(
                Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
            )
            .setInputData(workDataOf(AnnouncementAckWorker.USER_ID to userId))
            .build()
        WorkManager.getInstance(context.applicationContext).enqueueUniqueWork(
            "announcement-ack-${AnnouncementLocalStore.fileKey(userId)}",
            ExistingWorkPolicy.REPLACE,
            request,
        )
    }
}

internal class AnnouncementAckWorker(
    context: Context,
    params: WorkerParameters,
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val userId = inputData.getString(USER_ID) ?: return Result.success()
        val store = AnnouncementLocalStore(applicationContext)
        return try {
            if (store.read(userId).pendingAcknowledgements.isEmpty()) return Result.success()
            UserManager.init(applicationContext)
            SupabaseClientProvider.init(applicationContext)
            // A worker may run before MainActivity restores the persisted Supabase session.
            val currentUser = SupabaseAuthRepository.currentUser()
                ?: if (SupabaseClientProvider.hasPersistedSession()) {
                    SupabaseAuthRepository.restoreSession()
                    SupabaseAuthRepository.currentUser()
                } else {
                    null
                }
            if (currentUser == null) {
                // Signed out: keep the per-user queue for the next login, without
                // retrying forever while no session exists.
                return if (SupabaseClientProvider.hasPersistedSession()) {
                    Result.retry()
                } else {
                    Result.success()
                }
            }
            // Never submit a previous account's queued acknowledgements with another account's JWT.
            if (currentUser.id != userId) return Result.success()

            val remote = SupabaseAnnouncementRemote(userId)
            val serverCursor = remote.serverCursor()
            store.update(userId) { it.confirmServerCursor(serverCursor) }
            for (id in store.read(userId).pendingAcknowledgements) {
                if (isStopped) return Result.retry()
                val confirmed = remote.acknowledge(id)
                store.update(userId) { it.confirmServerCursor(confirmed) }
            }
            Result.success()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            Result.retry()
        }
    }

    companion object {
        const val USER_ID = "userId"
    }
}
