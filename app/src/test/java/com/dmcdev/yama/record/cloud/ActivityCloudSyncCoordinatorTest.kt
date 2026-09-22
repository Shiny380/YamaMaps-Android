package com.dmcdev.yama.record.cloud

import com.dmcdev.yama.record.RecordedRoute
import com.dmcdev.yama.record.RecordedTrackPoint
import com.dmcdev.yama.record.RecordingRegionMetadata
import com.dmcdev.yama.record.RouteGpxRepository
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Files

class ActivityCloudSyncCoordinatorTest {
    @Test
    fun enableThenRetry_postsSameUuidAndExactBytes() = runBlocking {
        val root = Files.createTempDirectory("activity-sync").toFile()
        val repository = RouteGpxRepository(root)
        val recording = repository.saveRoute("user", sampleRoute(), "ridge")
        val saved = repository.listSavedRecordings("user", "region").single()
        val api = FakeActivityApi()
        val coordinator = ActivityCloudSyncCoordinator(
            routeRepository = repository,
            stateStore = ActivityCloudStateStore(root),
            cloudApi = api,
            entitlementApi = ProEntitlement,
            summaryStore = ActivityCloudSummaryStore(root),
        )

        val first = coordinator.enableSync("user", saved)
        val second = coordinator.retrySync("user", saved)

        assertEquals(ActivityCloudSyncStatus.SYNCED, first.status)
        assertEquals(first.activityId, second.activityId)
        assertEquals(1, api.creates.size)
        assertEquals(recording.readBytes().toList(), api.creates.single().second.toList())
    }

    @Test
    fun changedGpx_replacesExistingActivity() = runBlocking {
        val root = Files.createTempDirectory("activity-sync-replace").toFile()
        val repository = RouteGpxRepository(root)
        repository.saveRoute("user", sampleRoute(), "ridge")
        val saved = repository.listSavedRecordings("user", "region").single()
        val api = FakeActivityApi()
        val coordinator = ActivityCloudSyncCoordinator(
            repository,
            ActivityCloudStateStore(root),
            api,
            ProEntitlement,
            ActivityCloudSummaryStore(root),
        )

        coordinator.enableSync("user", saved)
        saved.backingFile.appendText("\n<!-- local edit -->")
        coordinator.retrySync("user", saved)

        assertEquals(1, api.replaces.size)
    }

    @Test
    fun reconcileRemoteSummaries_marksMissingCloudActivityForReenable() = runBlocking {
        val root = Files.createTempDirectory("activity-remote-missing").toFile()
        val repository = RouteGpxRepository(root)
        repository.saveRoute("user", sampleRoute(), "ridge")
        val saved = repository.listSavedRecordings("user", "region").single()
        val store = ActivityCloudStateStore(root)
        val api = FakeActivityApi()
        val coordinator = ActivityCloudSyncCoordinator(
            repository, store, api, ProEntitlement, ActivityCloudSummaryStore(root),
        )
        coordinator.enableSync("user", saved)

        coordinator.reconcileRemoteSummaries("user")

        val state = requireNotNull(store.find("user", saved))
        assertEquals(ActivityCloudSyncStatus.REMOTE_MISSING, state.status)
        assertNull(state.serverVersion)
        assertNull(state.syncedContentHash)

        coordinator.enableSync("user", saved)

        assertEquals(2, api.creates.size)
        assertEquals(ActivityCloudSyncStatus.SYNCED, store.find("user", saved)?.status)
    }

    @Test
    fun reconcileRemoteSummaries_restoresReappearedCloudActivity() = runBlocking {
        val root = Files.createTempDirectory("activity-remote-reappeared").toFile()
        val repository = RouteGpxRepository(root)
        repository.saveRoute("user", sampleRoute(), "ridge")
        val saved = repository.listSavedRecordings("user", "region").single()
        val store = ActivityCloudStateStore(root)
        val api = FakeActivityApi()
        val coordinator = ActivityCloudSyncCoordinator(
            repository, store, api, ProEntitlement, ActivityCloudSummaryStore(root),
        )
        val initiallySynced = coordinator.enableSync("user", saved)

        coordinator.reconcileRemoteSummaries("user")
        assertEquals(ActivityCloudSyncStatus.REMOTE_MISSING, store.find("user", saved)?.status)

        api.listResponse = ActivityCloudListResponse(
            listOf(
                ActivityCloudSummary(
                    activityId = initiallySynced.activityId,
                    name = saved.name,
                    version = 0,
                    sizeBytes = saved.backingFile.length(),
                    createdAt = "",
                    updatedAt = "",
                ),
            ),
        )
        coordinator.reconcileRemoteSummaries("user")

        val restored = requireNotNull(store.find("user", saved))
        assertEquals(ActivityCloudSyncStatus.SYNCED, restored.status)
        assertEquals(0, restored.serverVersion)
        assertEquals(restored.contentHash, restored.syncedContentHash)
        assertEquals(emptyList<ActivityCloudSummary>(), coordinator.cloudOnlySummaries("user"))
    }

    @Test
    fun deleteOffline_removesLocalFileAndKeepsRemoteTombstone() = runBlocking {
        val root = Files.createTempDirectory("activity-sync-delete").toFile()
        val repository = RouteGpxRepository(root)
        repository.saveRoute("user", sampleRoute(), "ridge")
        val saved = repository.listSavedRecordings("user", "region").single()
        val api =
            FakeActivityApi(deleteFailure = ActivityCloudException.NetworkFailure(java.io.IOException()))
        val store = ActivityCloudStateStore(root)
        val summaries = ActivityCloudSummaryStore(root)
        val coordinator = ActivityCloudSyncCoordinator(
            repository,
            store,
            api,
            ProEntitlement,
            summaries,
        )
        val synced = coordinator.enableSync("user", saved)
        summaries.save("user", listOf(summary(synced.activityId)))

        assertTrue(coordinator.deleteActivity("user", saved))
        assertFalse(saved.backingFile.exists())
        assertEquals(ActivityCloudSyncStatus.DELETING, store.find("user", saved)?.status)
        assertEquals(synced.activityId, store.find("user", saved)?.activityId)
        assertEquals(
            listOf(synced.activityId),
            summaries.load("user").map(ActivityCloudSummary::activityId)
        )
    }

    @Test
    fun deleteActivity_removesCachedSummaryAfterCloudDelete() = runBlocking {
        val root = Files.createTempDirectory("activity-delete-summary").toFile()
        val repository = RouteGpxRepository(root)
        repository.saveRoute("user", sampleRoute(), "ridge")
        val saved = repository.listSavedRecordings("user", "region").single()
        val summaries = ActivityCloudSummaryStore(root)
        val coordinator = ActivityCloudSyncCoordinator(
            repository, ActivityCloudStateStore(root), FakeActivityApi(), ProEntitlement, summaries,
        )
        val synced = coordinator.enableSync("user", saved)
        summaries.save("user", listOf(summary(synced.activityId)))

        assertTrue(coordinator.deleteActivity("user", saved))

        assertTrue(summaries.load("user").isEmpty())
        assertTrue(coordinator.cloudOnlySummaries("user").isEmpty())
    }

    @Test
    fun deleteActivity_notFoundRemovesCachedSummary() = runBlocking {
        val root = Files.createTempDirectory("activity-delete-summary-missing").toFile()
        val repository = RouteGpxRepository(root)
        repository.saveRoute("user", sampleRoute(), "ridge")
        val saved = repository.listSavedRecordings("user", "region").single()
        val summaries = ActivityCloudSummaryStore(root)
        val coordinator = ActivityCloudSyncCoordinator(
            repository,
            ActivityCloudStateStore(root),
            FakeActivityApi(deleteFailure = ActivityCloudException.NotFound()),
            ProEntitlement,
            summaries,
        )
        val synced = coordinator.enableSync("user", saved)
        summaries.save("user", listOf(summary(synced.activityId)))

        assertTrue(coordinator.deleteActivity("user", saved))

        assertTrue(summaries.load("user").isEmpty())
    }

    @Test
    fun deleteActivity_withoutCloudDelete_removesLocalFileAndKeepsCloudCopy() = runBlocking {
        val root = Files.createTempDirectory("activity-local-delete").toFile()
        val repository = RouteGpxRepository(root)
        repository.saveRoute("user", sampleRoute(), "ridge")
        val saved = repository.listSavedRecordings("user", "region").single()
        val api = FakeActivityApi()
        val store = ActivityCloudStateStore(root)
        val coordinator = ActivityCloudSyncCoordinator(
            repository, store, api, ProEntitlement, ActivityCloudSummaryStore(root),
        )
        coordinator.enableSync("user", saved)

        assertTrue(coordinator.deleteActivity("user", saved, deleteCloudCopy = false))
        assertFalse(saved.backingFile.exists())
        assertNull(store.find("user", saved))
        assertTrue(api.deletedActivityIds.isEmpty())
    }

    @Test
    fun disableSync_deletesCloudCopyAndRemovesSyncState() = runBlocking {
        val root = Files.createTempDirectory("activity-disable-sync").toFile()
        val repository = RouteGpxRepository(root)
        repository.saveRoute("user", sampleRoute(), "ridge")
        val saved = repository.listSavedRecordings("user", "region").single()
        val api = FakeActivityApi()
        val store = ActivityCloudStateStore(root)
        val summaries = ActivityCloudSummaryStore(root)
        val coordinator = ActivityCloudSyncCoordinator(
            repository,
            store,
            api,
            ProEntitlement,
            summaries,
        )
        val synced = coordinator.enableSync("user", saved)
        summaries.save("user", listOf(summary(synced.activityId)))

        coordinator.disableSync("user", saved)

        assertTrue(api.deletedActivityIds.contains(synced.activityId))
        assertNull(store.find("user", saved))
        assertTrue(summaries.load("user").isEmpty())
        assertTrue(saved.backingFile.exists())
    }

    @Test
    fun disableSync_removesStateWhenCloudCopyIsAlreadyMissing() = runBlocking {
        val root = Files.createTempDirectory("activity-disable-missing").toFile()
        val repository = RouteGpxRepository(root)
        repository.saveRoute("user", sampleRoute(), "ridge")
        val saved = repository.listSavedRecordings("user", "region").single()
        val store = ActivityCloudStateStore(root)
        val coordinator = ActivityCloudSyncCoordinator(
            repository,
            store,
            FakeActivityApi(deleteFailure = ActivityCloudException.NotFound()),
            ProEntitlement,
            ActivityCloudSummaryStore(root),
        )
        coordinator.enableSync("user", saved)

        coordinator.disableSync("user", saved)

        assertNull(store.find("user", saved))
        assertTrue(saved.backingFile.exists())
    }

    @Test
    fun disableSync_failureKeepsSyncState() = runBlocking {
        val root = Files.createTempDirectory("activity-disable-failure").toFile()
        val repository = RouteGpxRepository(root)
        repository.saveRoute("user", sampleRoute(), "ridge")
        val saved = repository.listSavedRecordings("user", "region").single()
        val store = ActivityCloudStateStore(root)
        val coordinator = ActivityCloudSyncCoordinator(
            repository,
            store,
            FakeActivityApi(deleteFailure = ActivityCloudException.NetworkFailure(java.io.IOException())),
            ProEntitlement,
            ActivityCloudSummaryStore(root),
        )
        val synced = coordinator.enableSync("user", saved)

        val failure = runCatching { coordinator.disableSync("user", saved) }.exceptionOrNull()

        assertTrue(failure is ActivityCloudException.NetworkFailure)
        assertEquals(synced, store.find("user", saved))
    }

    @Test
    fun restore_preservesDownloadedGpxBytes() = runBlocking {
        val root = Files.createTempDirectory("activity-cloud-restore").toFile()
        val repository = RouteGpxRepository(root)
        val source = repository.saveRoute("source", sampleRoute(), "ridge").readBytes()
        val api = FakeActivityApi(downloadBytes = source)
        val coordinator = ActivityCloudSyncCoordinator(
            repository,
            ActivityCloudStateStore(root),
            api,
            ProEntitlement,
            ActivityCloudSummaryStore(root),
        )

        val restored = coordinator.restoreCloudActivity(
            userId = "user",
            summary = ActivityCloudSummary(
                "remote",
                "Ridge",
                1,
                source.size.toLong(),
                createdAt = "",
                updatedAt = ""
            ),
            availableRegionsRoot = null,
        )

        assertEquals(source.toList(), restored.recording.backingFile.readBytes().toList())
    }

    @Test
    fun loadCloudOnlyActivity_parsesWithoutPersisting() = runBlocking {
        val root = Files.createTempDirectory("activity-cloud-open").toFile()
        val repository = RouteGpxRepository(root)
        val source = repository.saveRoute("source", sampleRoute(), "ridge").readBytes()
        val stateStore = ActivityCloudStateStore(root)
        val coordinator = ActivityCloudSyncCoordinator(
            repository,
            stateStore,
            FakeActivityApi(downloadBytes = source),
            ProEntitlement,
            ActivityCloudSummaryStore(root),
        )

        val activity = coordinator.loadCloudOnlyActivity(summary("remote"), null)

        assertEquals("remote", activity.cloudActivityId)
        assertEquals("Ridge", activity.route.name)
        assertTrue(repository.listAllSavedRecordingsForUser("user").isEmpty())
        assertTrue(stateStore.all("user").isEmpty())
    }

    @Test
    fun forceSyncAfterEdit_replacesExistingCloudActivity() = runBlocking {
        val root = Files.createTempDirectory("activity-cloud-force-sync").toFile()
        val repository = RouteGpxRepository(root)
        val source = repository.saveRoute("source", sampleRoute(), "ridge").readBytes()
        val api = FakeActivityApi(downloadBytes = source)
        val store = ActivityCloudStateStore(root)
        val coordinator = ActivityCloudSyncCoordinator(
            repository,
            store,
            api,
            ProEntitlement,
            ActivityCloudSummaryStore(root),
        )

        val restored = coordinator.restoreCloudActivity("user", summary("remote"), null)
        val updated = repository.updateSavedRecordingInfo(
            "user",
            restored.recording,
            "Ridge 2",
            "edited notes",
        )

        val state = coordinator.updateAfterLocalEdit(
            "user",
            previousRecording = restored.recording,
            updatedRecording = updated,
            forceSync = true,
        )

        assertEquals(ActivityCloudSyncStatus.SYNCED, state?.status)
        assertEquals("remote", state?.activityId)
        assertEquals(listOf("remote"), api.replaces.map { it.first })
        assertTrue(api.creates.isEmpty())
    }

    @Test
    fun nonForceSyncAfterEdit_staysWaitingWhenAutoSyncDisabled() = runBlocking {
        val root = Files.createTempDirectory("activity-cloud-waiting").toFile()
        val repository = RouteGpxRepository(root)
        val source = repository.saveRoute("source", sampleRoute(), "ridge").readBytes()
        val api = FakeActivityApi(downloadBytes = source)
        val store = ActivityCloudStateStore(root)
        val coordinator = ActivityCloudSyncCoordinator(
            repository,
            store,
            api,
            ProEntitlement,
            ActivityCloudSummaryStore(root),
        )

        val restored = coordinator.restoreCloudActivity("user", summary("remote"), null)
        val updated = repository.updateSavedRecordingInfo(
            "user",
            restored.recording,
            "Ridge 2",
            "edited notes",
        )

        val state = coordinator.updateAfterLocalEdit(
            "user",
            previousRecording = restored.recording,
            updatedRecording = updated,
        )

        assertEquals(ActivityCloudSyncStatus.WAITING, state?.status)
        assertEquals("remote", state?.activityId)
        assertTrue(api.replaces.isEmpty())
        assertTrue(api.creates.isEmpty())
    }

    @Test
    fun updateCloudOnlyActivityAndSync_persistsAndReplaces() = runBlocking {
        val root = Files.createTempDirectory("activity-cloud-apply").toFile()
        val repository = RouteGpxRepository(root)
        val source = repository.saveRoute("source", sampleRoute(), "ridge").readBytes()
        val api = FakeActivityApi(downloadBytes = source)
        val coordinator = ActivityCloudSyncCoordinator(
            repository,
            ActivityCloudStateStore(root),
            api,
            ProEntitlement,
            ActivityCloudSummaryStore(root),
        )

        val transient = coordinator.loadCloudOnlyActivity(summary("remote"), null)
        assertTrue(repository.listAllSavedRecordingsForUser("user").isEmpty())

        val saved = coordinator.updateCloudOnlyActivityAndSync(
            userId = "user",
            summary = summary("remote"),
            route = transient.route,
            requestedName = "Ridge 2",
            requestedNotes = "edited notes",
        )

        assertEquals("Ridge 2", saved.name)
        assertTrue(api.creates.isEmpty())
        assertEquals(listOf("remote"), api.replaces.map { it.first })
        assertNotNull(
            repository.listSavedRecordings("user", "region").firstOrNull { it.id == saved.id },
        )
    }

    @Test
    fun updateCloudOnlyActivityAndSync_keepsSameNamedLocalRecording() = runBlocking {
        val root = Files.createTempDirectory("activity-cloud-name-collision").toFile()
        val repository = RouteGpxRepository(root)
        val source = repository.saveRoute("source", sampleRoute(), "ridge").readBytes()
        val existingFile = repository.saveRoute(
            "user",
            sampleRoute().copy(notes = "local"),
            "ridge",
        )
        val existingBytes = existingFile.readBytes()
        val api = FakeActivityApi(downloadBytes = source)
        val coordinator = ActivityCloudSyncCoordinator(
            repository,
            ActivityCloudStateStore(root),
            api,
            ProEntitlement,
            ActivityCloudSummaryStore(root),
        )

        val transient = coordinator.loadCloudOnlyActivity(summary("remote"), null)
        val saved = coordinator.updateCloudOnlyActivityAndSync(
            userId = "user",
            summary = summary("remote"),
            route = transient.route,
            requestedName = "Ridge",
            requestedNotes = "cloud edit",
        )

        assertEquals(existingBytes.toList(), existingFile.readBytes().toList())
        assertTrue(saved.backingFile.absolutePath != existingFile.absolutePath)
        assertEquals(2, repository.listSavedRecordings("user", "region").size)
        assertEquals(listOf("remote"), api.replaces.map { it.first })
    }

    @Test
    fun pendingDelete_retriesWithoutProEntitlement() = runBlocking {
        val root = Files.createTempDirectory("activity-delete-retry").toFile()
        val repository = RouteGpxRepository(root)
        repository.saveRoute("user", sampleRoute(), "ridge")
        val saved = repository.listSavedRecordings("user", "region").single()
        val store = ActivityCloudStateStore(root)
        val offline =
            FakeActivityApi(deleteFailure = ActivityCloudException.NetworkFailure(java.io.IOException()))
        val coordinator = ActivityCloudSyncCoordinator(
            repository,
            store,
            offline,
            ProEntitlement,
            ActivityCloudSummaryStore(root),
            nowProvider = { 100L },
        )
        val synced = coordinator.enableSync("user", saved)
        coordinator.deleteActivity("user", saved)
        val online = ActivityCloudSyncCoordinator(
            repository,
            store,
            FakeActivityApi(),
            object : ActivityEntitlementDataSource {
                override suspend fun hasActivePro() = false
            },
            ActivityCloudSummaryStore(root),
            nowProvider = { 5_100L },
        )

        online.refreshOnForeground("user")

        assertTrue(store.all("user").none { it.activityId == synced.activityId })
    }

    @Test
    fun proPausedDelete_resumesAfterEntitlementRecovery() = runBlocking {
        val root = Files.createTempDirectory("activity-delete-pro").toFile()
        val repository = RouteGpxRepository(root)
        repository.saveRoute("user", sampleRoute(), "ridge")
        val saved = repository.listSavedRecordings("user", "region").single()
        val store = ActivityCloudStateStore(root)
        val synced = ActivityCloudSyncCoordinator(
            repository, store, FakeActivityApi(), ProEntitlement, ActivityCloudSummaryStore(root),
        ).enableSync("user", saved)
        ActivityCloudSyncCoordinator(
            repository,
            store,
            FakeActivityApi(deleteFailure = ActivityCloudException.ProRequired()),
            ProEntitlement,
            ActivityCloudSummaryStore(root),
        ).deleteActivity("user", saved)

        ActivityCloudSyncCoordinator(
            repository, store, FakeActivityApi(), ProEntitlement, ActivityCloudSummaryStore(root),
        ).refreshOnForeground("user")

        assertTrue(store.all("user").none { it.activityId == synced.activityId })
    }

    @Test
    fun entitlementNetworkFailure_persistsRetryInsteadOfEscaping() = runBlocking {
        val root = Files.createTempDirectory("activity-entitlement-retry").toFile()
        val repository = RouteGpxRepository(root)
        repository.saveRoute("user", sampleRoute(), "ridge")
        val saved = repository.listSavedRecordings("user", "region").single()
        val state = ActivityCloudSyncCoordinator(
            repository,
            ActivityCloudStateStore(root),
            FakeActivityApi(),
            object : ActivityEntitlementDataSource {
                override suspend fun hasActivePro(): Boolean =
                    throw ActivityCloudException.NetworkFailure(java.io.IOException())
            },
            ActivityCloudSummaryStore(root),
            nowProvider = { 100L },
        ).enableSync("user", saved)

        assertEquals(ActivityCloudSyncStatus.FAILED, state.status)
        assertEquals(1, state.retryCount)
        assertEquals(5_100L, state.nextRetryAtEpochMs)
    }

    @Test
    fun networkFailure_persistsBoundedRetrySchedule() = runBlocking {
        val root = Files.createTempDirectory("activity-sync-retry").toFile()
        val repository = RouteGpxRepository(root)
        repository.saveRoute("user", sampleRoute(), "ridge")
        val saved = repository.listSavedRecordings("user", "region").single()
        val store = ActivityCloudStateStore(root)
        val coordinator = ActivityCloudSyncCoordinator(
            repository,
            store,
            FakeActivityApi(createFailure = ActivityCloudException.NetworkFailure(java.io.IOException())),
            ProEntitlement,
            ActivityCloudSummaryStore(root),
            automaticSyncEnabled = { true },
            nowProvider = { 100L },
        )

        val state = coordinator.enableSync("user", saved)

        assertEquals(ActivityCloudSyncStatus.FAILED, state.status)
        assertEquals(1, state.retryCount)
        assertEquals(5_100L, state.nextRetryAtEpochMs)
    }

    @Test
    fun proDenied_keepsActivityQueuedAndDoesNotUpload() = runBlocking {
        val root = Files.createTempDirectory("activity-sync-pro").toFile()
        val repository = RouteGpxRepository(root)
        repository.saveRoute("user", sampleRoute(), "ridge")
        val saved = repository.listSavedRecordings("user", "region").single()
        val api = FakeActivityApi()
        val coordinator = ActivityCloudSyncCoordinator(
            repository,
            ActivityCloudStateStore(root),
            api,
            object : ActivityEntitlementDataSource {
                override suspend fun hasActivePro() = false
            },
            ActivityCloudSummaryStore(root),
        )

        val state = coordinator.enableSync("user", saved)

        assertEquals(ActivityCloudSyncStatus.PAUSED_PRO, state.status)
        assertTrue(api.creates.isEmpty())
    }

    private fun summary(activityId: String) = ActivityCloudSummary(
        activityId = activityId,
        name = "Ridge",
        version = 1,
        sizeBytes = 1,
        createdAt = "created",
        updatedAt = "updated",
    )

    private fun sampleRoute() = RecordedRoute(
        name = "Ridge",
        exportedAtEpochMillis = 1_700_000_000_000L,
        recordedDurationMillis = null,
        regionMetadata = RecordingRegionMetadata("region", "Region", "region", "test"),
        points = listOf(RecordedTrackPoint(-36.0, 148.0, 1_700_000_000_000L)),
    )

    private object ProEntitlement : ActivityEntitlementDataSource {
        override suspend fun hasActivePro() = true
    }

    private class FakeActivityApi(
        private val deleteFailure: Exception? = null,
        private val createFailure: Exception? = null,
        private val downloadBytes: ByteArray = ByteArray(0),
        var listResponse: ActivityCloudListResponse = ActivityCloudListResponse(emptyList()),
    ) : ActivityCloudDataSource {
        val creates = mutableListOf<Pair<String, ByteArray>>()
        val replaces = mutableListOf<Pair<String, ByteArray>>()
        val deletedActivityIds = mutableListOf<String>()
        override suspend fun create(
            activityId: String,
            gpxBytes: ByteArray
        ): ActivityCloudUpsertResponse {
            createFailure?.let { throw it }
            creates += activityId to gpxBytes
            return ActivityCloudUpsertResponse(activityId, 0, true)
        }

        override suspend fun replace(
            activityId: String,
            gpxBytes: ByteArray
        ): ActivityCloudUpsertResponse {
            replaces += activityId to gpxBytes
            return ActivityCloudUpsertResponse(activityId, 1, false)
        }

        override suspend fun delete(activityId: String) {
            deleteFailure?.let { throw it }
            deletedActivityIds += activityId
        }

        override suspend fun list() = listResponse
        override suspend fun downloadGpx(activityId: String) = downloadBytes
    }
}
