@file:Suppress("SameParameterValue")

package com.dmcdev.yama.draw.cloud

import com.dmcdev.yama.cloud.CloudOnlyPlanOrigin
import com.dmcdev.yama.draw.CanvasInfo
import com.dmcdev.yama.draw.CloudOnlySaveDestination
import com.dmcdev.yama.draw.DrawingCanvasSessionState
import com.dmcdev.yama.draw.DrawingGeoJsonImporter
import com.dmcdev.yama.draw.SavedCanvas
import com.dmcdev.yama.draw.SavedCanvasCloudDeleteState
import com.dmcdev.yama.draw.SavedCanvasCloudState
import com.dmcdev.yama.draw.SavedCanvasCloudSyncStatus
import com.dmcdev.yama.draw.SavedCanvasPublishState
import com.dmcdev.yama.draw.SavedCanvasStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Files

class GeoJsonSyncCoordinatorTest {
    @Test
    fun retrySync_firstCreateReplacesLocalIdAndSessionReferences() = runBlocking {
        val store = FakeSavedCanvasStore()
        val session = DrawingCanvasSessionState().apply {
            currentCanvasSourceId = "local-1"
            wipCanvasesByRegion["region-1"] = snapshotCurrentDraft(sourceCanvasId = "local-1")
        }
        store.saveCanvas(
            sampleCanvas(
                id = "local-1",
                cloud = SavedCanvasCloudState(
                    syncEnabled = true,
                    cloudSyncDirty = true,
                    syncStatus = SavedCanvasCloudSyncStatus.DIRTY,
                ),
            ),
        )
        val api = FakeGeoJsonPrivateCloudDataSource(
            createResponse = GeoJsonPrivateDocumentUpsertResponse(
                documentId = "server-1",
                version = 0,
                created = true,
            ),
        )
        val coordinator = GeoJsonSyncCoordinator(
            canvasRepository = store,
            cloudApi = api,
            drawingCanvasSession = session,
            backgroundScope = CoroutineScope(Dispatchers.Unconfined),
        )

        val updated = coordinator.retrySync("user-1", "region-1", "local-1")

        assertEquals("server-1", updated?.id)
        assertNull(store.loadCanvas("user-1", "region-1", "local-1"))
        val saved = store.loadCanvas("user-1", "region-1", "server-1")
        assertNotNull(saved)
        assertEquals("server-1", saved?.cloud?.cloudDocumentId)
        assertEquals(0, saved?.cloud?.cloudVersion)
        assertFalse(saved?.cloud?.cloudSyncDirty ?: true)
        assertEquals(SavedCanvasCloudSyncStatus.CLEAN, saved?.cloud?.syncStatus)
        assertEquals("server-1", session.currentCanvasSourceId)
        assertEquals("server-1", session.wipCanvasesByRegion["region-1"]?.sourceCanvasId)
    }

    @Test
    fun retrySync_cachesUploadedPlanForCloudOnlyListAfterLocalDelete() = runBlocking {
        val store = FakeSavedCanvasStore()
        store.saveCanvas(
            sampleCanvas(
                id = "local-1",
                cloud = SavedCanvasCloudState(
                    syncEnabled = true,
                    cloudSyncDirty = true,
                    syncStatus = SavedCanvasCloudSyncStatus.DIRTY,
                ),
            ),
        )
        val summaryStore = GeoJsonCloudSummaryStore(
            Files.createTempDirectory("uploaded-cloud-plan").toFile()
        )
        val coordinator = GeoJsonSyncCoordinator(
            canvasRepository = store,
            cloudApi = FakeGeoJsonPrivateCloudDataSource(
                createResponse = GeoJsonPrivateDocumentUpsertResponse(
                    documentId = "server-1",
                    version = 2,
                    created = true,
                ),
            ),
            drawingCanvasSession = DrawingCanvasSessionState(),
            summaryStore = summaryStore,
            backgroundScope = CoroutineScope(Dispatchers.Unconfined),
        )

        coordinator.retrySync("user-1", "region-1", "local-1")
        store.deleteCanvas("server-1")

        val cloudOnly = coordinator.cloudOnlySummaries("user-1").single()
        assertEquals("server-1", cloudOnly.documentId)
        assertEquals("local-1", cloudOnly.name)
        assertEquals(2, cloudOnly.version)
    }

    @Test
    fun disableSync_removesDeletedPlanFromCloudOnlySummaryCache() = runBlocking {
        val store = FakeSavedCanvasStore()
        store.saveCanvas(
            sampleCanvas(
                id = "server-1",
                cloud = SavedCanvasCloudState(
                    syncEnabled = true,
                    cloudDocumentId = "server-1",
                    cloudVersion = 2,
                    syncStatus = SavedCanvasCloudSyncStatus.CLEAN,
                ),
            ),
        )
        val summaryStore = GeoJsonCloudSummaryStore(
            Files.createTempDirectory("deleted-cloud-plan").toFile()
        )
        summaryStore.upsert(
            "user-1",
            GeoJsonPrivateDocumentListItem(
                documentId = "server-1",
                name = "Plan",
                version = 2,
                sizeBytes = 100,
            ),
        )
        val api = FakeGeoJsonPrivateCloudDataSource()
        val coordinator = GeoJsonSyncCoordinator(
            canvasRepository = store,
            cloudApi = api,
            drawingCanvasSession = DrawingCanvasSessionState(),
            summaryStore = summaryStore,
            backgroundScope = CoroutineScope(Dispatchers.Unconfined),
        )

        coordinator.disableSync("user-1", "region-1", "server-1")

        assertEquals(listOf("server-1"), api.deletedDocumentIds)
        assertTrue(coordinator.cloudOnlySummaries("user-1").isEmpty())
    }

    @Test
    fun enableSync_returnsTerminalCloudStateInsteadOfPendingState() = runBlocking {
        val store = FakeSavedCanvasStore()
        store.saveCanvas(
            sampleCanvas(
                id = "local-1",
                cloud = SavedCanvasCloudState(),
            ),
        )
        val coordinator = GeoJsonSyncCoordinator(
            canvasRepository = store,
            cloudApi = FakeGeoJsonPrivateCloudDataSource(
                createResponse = GeoJsonPrivateDocumentUpsertResponse(
                    documentId = "server-1",
                    version = 0,
                    created = true,
                ),
            ),
            drawingCanvasSession = DrawingCanvasSessionState(),
            backgroundScope = CoroutineScope(Dispatchers.Unconfined),
        )

        val updated = coordinator.enableSync("user-1", "region-1", "local-1")

        assertEquals("server-1", updated?.id)
        assertEquals(SavedCanvasCloudSyncStatus.CLEAN, updated?.cloud?.syncStatus)
        assertFalse(updated?.cloud?.cloudSyncDirty ?: true)
    }

    @Test
    fun reconcileLibraryCanvases_cachesRemoteDocsWithoutDownloadingAndKeepsMissingDocsLocalOnly() =
        runBlocking {
            val store = FakeSavedCanvasStore()
            store.saveCanvas(
                sampleCanvas(
                    id = "doc-missing",
                    cloud = SavedCanvasCloudState(
                        syncEnabled = true,
                        cloudDocumentId = "doc-missing",
                        cloudVersion = 3,
                        syncStatus = SavedCanvasCloudSyncStatus.CLEAN,
                    ),
                ),
            )
            val api = FakeGeoJsonPrivateCloudDataSource(
                listResponse = GeoJsonPrivateDocumentListResponse(
                    documents = listOf(
                        GeoJsonPrivateDocumentListItem(
                            documentId = "doc-remote",
                            name = "Remote ridge",
                            version = 4,
                            sizeBytes = 4096,
                            publishedSlug = "remote-ridge-a1",
                        ),
                    ),
                ),
                downloads = mutableMapOf(
                    "doc-remote" to sampleGeoJson(
                        regionId = "region-9",
                        canvasName = "Remote ridge",
                        featureId = "poi-9",
                    ),
                ),
            )
            val coordinator = GeoJsonSyncCoordinator(
                canvasRepository = store,
                cloudApi = api,
                drawingCanvasSession = DrawingCanvasSessionState(),
                summaryStore = GeoJsonCloudSummaryStore(
                    Files.createTempDirectory("cloud-plans").toFile()
                ),
                backgroundScope = CoroutineScope(Dispatchers.Unconfined),
            )

            val result = coordinator.reconcileLibraryCanvases("user-1")

            assertEquals(1, result.remoteMissingCount)
            val missing = store.loadCanvas("user-1", "region-1", "doc-missing")
            assertEquals(SavedCanvasCloudDeleteState.REMOTE_MISSING, missing?.cloud?.deleteState)
            assertEquals(SavedCanvasCloudSyncStatus.LOCAL_ONLY, missing?.cloud?.syncStatus)
            assertFalse(missing?.cloud?.syncEnabled ?: true)
            assertNull(store.loadCanvas("user-1", "region-9", "doc-remote"))
            val summary = coordinator.cloudOnlySummaries("user-1").single()
            assertEquals("doc-remote", summary.documentId)

            val restored = coordinator.restoreCloudOnlyPlan("user-1", summary)

            assertEquals("doc-remote", restored.id)
            assertEquals(SavedCanvasCloudSyncStatus.CLEAN, restored.cloud.syncStatus)
            assertEquals(4, restored.cloud.cloudVersion)
            assertTrue(coordinator.cloudOnlySummaries("user-1").isEmpty())
            assertEquals(4096L, restored.cloud.cloudSizeBytes)
            assertEquals("remote-ridge-a1", restored.publish.publishedSlug)
            assertTrue(restored.publish.isPublished)
        }

    @Test
    fun reconcileLibraryCanvases_syncsPublishedSlugFromRemoteList() = runBlocking {
        val store = FakeSavedCanvasStore()
        store.saveCanvas(
            sampleCanvas(
                id = "doc-published",
                cloud = SavedCanvasCloudState(
                    syncEnabled = true,
                    cloudDocumentId = "doc-published",
                    cloudVersion = 3,
                    syncStatus = SavedCanvasCloudSyncStatus.CLEAN,
                ),
                publish = com.dmcdev.yama.draw.SavedCanvasPublishState(
                    publishedDocumentId = "pub-1",
                    publishedSlug = "old-slug",
                    publishedTitle = "Published ridge",
                ),
            ),
        )
        store.saveCanvas(
            sampleCanvas(
                id = "doc-unpublished",
                cloud = SavedCanvasCloudState(
                    syncEnabled = true,
                    cloudDocumentId = "doc-unpublished",
                    cloudVersion = 2,
                    syncStatus = SavedCanvasCloudSyncStatus.CLEAN,
                ),
                publish = com.dmcdev.yama.draw.SavedCanvasPublishState(
                    publishedDocumentId = "pub-2",
                    publishedSlug = "stale-slug",
                ),
            ),
        )
        val api = FakeGeoJsonPrivateCloudDataSource(
            listResponse = GeoJsonPrivateDocumentListResponse(
                documents = listOf(
                    GeoJsonPrivateDocumentListItem(
                        documentId = "doc-published",
                        name = "Published ridge",
                        version = 3,
                        sizeBytes = 2048,
                        publishedSlug = "fresh-slug",
                    ),
                    GeoJsonPrivateDocumentListItem(
                        documentId = "doc-unpublished",
                        name = "Unpublished ridge",
                        version = 2,
                        sizeBytes = 1024,
                        publishedSlug = null,
                    ),
                ),
            ),
        )
        val coordinator = GeoJsonSyncCoordinator(
            canvasRepository = store,
            cloudApi = api,
            drawingCanvasSession = DrawingCanvasSessionState(),
            backgroundScope = CoroutineScope(Dispatchers.Unconfined),
        )

        coordinator.reconcileLibraryCanvases("user-1")

        val published = store.loadCanvas("user-1", "region-1", "doc-published")
        assertEquals("fresh-slug", published?.publish?.publishedSlug)
        assertEquals("pub-1", published?.publish?.publishedDocumentId)
        assertTrue(published?.publish?.isPublished ?: false)

        val unpublished = store.loadCanvas("user-1", "region-1", "doc-unpublished")
        assertNull(unpublished?.publish?.publishedSlug)
        assertNull(unpublished?.publish?.publishedDocumentId)
        assertFalse(unpublished?.publish?.isPublished ?: true)
    }

    @Test
    fun reconcileLibraryCanvases_marksOutOfDateAndConflictStates() = runBlocking {
        val store = FakeSavedCanvasStore()
        store.saveCanvas(
            sampleCanvas(
                id = "doc-clean",
                cloud = SavedCanvasCloudState(
                    syncEnabled = true,
                    cloudDocumentId = "doc-clean",
                    cloudVersion = 1,
                    cloudSyncDirty = false,
                    syncStatus = SavedCanvasCloudSyncStatus.CLEAN,
                ),
            ),
        )
        store.saveCanvas(
            sampleCanvas(
                id = "doc-dirty",
                cloud = SavedCanvasCloudState(
                    syncEnabled = true,
                    cloudDocumentId = "doc-dirty",
                    cloudVersion = 1,
                    cloudSyncDirty = true,
                    syncStatus = SavedCanvasCloudSyncStatus.DIRTY,
                ),
            ),
        )
        val api = FakeGeoJsonPrivateCloudDataSource(
            listResponse = GeoJsonPrivateDocumentListResponse(
                documents = listOf(
                    GeoJsonPrivateDocumentListItem(
                        documentId = "doc-clean",
                        name = "Clean",
                        version = 2,
                        sizeBytes = 2048,
                    ),
                    GeoJsonPrivateDocumentListItem(
                        documentId = "doc-dirty",
                        name = "Dirty",
                        version = 2,
                        sizeBytes = 3072,
                    ),
                ),
            ),
        )
        val coordinator = GeoJsonSyncCoordinator(
            canvasRepository = store,
            cloudApi = api,
            drawingCanvasSession = DrawingCanvasSessionState(),
            backgroundScope = CoroutineScope(Dispatchers.Unconfined),
        )

        val result = coordinator.reconcileLibraryCanvases("user-1")

        assertEquals(1, result.outOfDateCount)
        assertEquals(1, result.conflictCount)
        assertEquals(
            SavedCanvasCloudSyncStatus.OUT_OF_DATE,
            store.loadCanvas("user-1", "region-1", "doc-clean")?.cloud?.syncStatus,
        )
        assertEquals(1, store.loadCanvas("user-1", "region-1", "doc-clean")?.cloud?.cloudVersion)
        assertEquals(
            2048L,
            store.loadCanvas("user-1", "region-1", "doc-clean")?.cloud?.cloudSizeBytes
        )
        assertEquals(
            SavedCanvasCloudSyncStatus.CONFLICT,
            store.loadCanvas("user-1", "region-1", "doc-dirty")?.cloud?.syncStatus,
        )
        assertEquals(1, store.loadCanvas("user-1", "region-1", "doc-dirty")?.cloud?.cloudVersion)
        assertEquals(
            3072L,
            store.loadCanvas("user-1", "region-1", "doc-dirty")?.cloud?.cloudSizeBytes
        )
    }

    @Test
    fun outOfDatePromptOffersOnlySync() {
        val canvas = sampleCanvas(
            id = "doc-update",
            cloud = SavedCanvasCloudState(
                syncEnabled = true,
                cloudDocumentId = "doc-update",
                cloudVersion = 1,
                cloudSyncDirty = false,
                syncStatus = SavedCanvasCloudSyncStatus.OUT_OF_DATE,
            ),
        )

        val prompt = requireNotNull(canvas.toGeoJsonSyncConflictPrompt())

        assertEquals("Update available", prompt.title)
        assertEquals(listOf("Sync"), prompt.actions.map { it.label })
        assertEquals(
            listOf(GeoJsonSyncConflictAction.SYNC_LOCAL),
            prompt.actions.map { it.action },
        )
    }

    @Test
    fun applyAvailableUpdateDownloadsRemoteAndMarksCanvasClean() = runBlocking {
        val store = FakeSavedCanvasStore()
        store.saveCanvas(
            sampleCanvas(
                id = "doc-update",
                cloud = SavedCanvasCloudState(
                    syncEnabled = true,
                    cloudDocumentId = "doc-update",
                    cloudVersion = 1,
                    cloudSyncDirty = false,
                    syncStatus = SavedCanvasCloudSyncStatus.OUT_OF_DATE,
                ),
            ),
        )
        val api = FakeGeoJsonPrivateCloudDataSource(
            listResponse = GeoJsonPrivateDocumentListResponse(
                documents = listOf(
                    GeoJsonPrivateDocumentListItem(
                        documentId = "doc-update",
                        name = "Remote",
                        version = 2,
                        sizeBytes = 2048,
                    ),
                ),
            ),
            downloads = mutableMapOf(
                "doc-update" to sampleGeoJson(
                    regionId = "region-1",
                    canvasName = "Updated remote",
                    featureId = "remote-feature",
                ),
            ),
        )
        val coordinator = GeoJsonSyncCoordinator(
            canvasRepository = store,
            cloudApi = api,
            drawingCanvasSession = DrawingCanvasSessionState(),
            backgroundScope = CoroutineScope(Dispatchers.Unconfined),
        )

        val updated = requireNotNull(
            coordinator.applyAvailableUpdate("user-1", "region-1", "doc-update"),
        )

        assertEquals("Updated remote", updated.info.title)
        assertEquals("remote-feature", updated.drawings.single().id)
        assertEquals(2, updated.cloud.cloudVersion)
        assertFalse(updated.cloud.cloudSyncDirty)
        assertEquals(SavedCanvasCloudSyncStatus.CLEAN, updated.cloud.syncStatus)
        assertEquals(listOf("doc-update" to null), api.requestedDownloadTokens)
    }

    @Test
    fun disableSync_forPublishedDocClearsPublishState() = runBlocking {
        val store = FakeSavedCanvasStore()
        store.saveCanvas(
            sampleCanvas(
                id = "doc-7",
                cloud = SavedCanvasCloudState(
                    syncEnabled = true,
                    cloudDocumentId = "doc-7",
                    cloudVersion = 5,
                    syncStatus = SavedCanvasCloudSyncStatus.CLEAN,
                ),
                publish = com.dmcdev.yama.draw.SavedCanvasPublishState(
                    publishedDocumentId = "pub-7",
                    publishedSlug = "doc-7",
                ),
            ),
        )
        val api = FakeGeoJsonPrivateCloudDataSource()
        val coordinator = GeoJsonSyncCoordinator(
            canvasRepository = store,
            cloudApi = api,
            drawingCanvasSession = DrawingCanvasSessionState(),
            backgroundScope = CoroutineScope(Dispatchers.Unconfined),
        )

        val updated = coordinator.disableSync("user-1", "region-1", "doc-7")

        assertTrue(api.deletedDocumentIds.contains("doc-7"))
        assertEquals(SavedCanvasCloudDeleteState.NONE, updated?.cloud?.deleteState)
        assertFalse(updated?.cloud?.syncEnabled ?: true)
        assertFalse(updated?.publish?.isPublished ?: true)
    }

    @Test
    fun reconcileLibraryCanvases_clearsLegacySoftDeletedPublishedState() = runBlocking {
        val store = FakeSavedCanvasStore()
        store.saveCanvas(
            sampleCanvas(
                id = "legacy-doc",
                cloud = SavedCanvasCloudState(
                    syncEnabled = false,
                    deleteState = SavedCanvasCloudDeleteState.SOFT_DELETED_PUBLISHED,
                    syncStatus = SavedCanvasCloudSyncStatus.LOCAL_ONLY,
                ),
                publish = com.dmcdev.yama.draw.SavedCanvasPublishState(
                    publishedDocumentId = "legacy-publication",
                    publishedSlug = "legacy-plan",
                ),
            ),
        )
        val coordinator = GeoJsonSyncCoordinator(
            canvasRepository = store,
            cloudApi = FakeGeoJsonPrivateCloudDataSource(),
            drawingCanvasSession = DrawingCanvasSessionState(),
            backgroundScope = CoroutineScope(Dispatchers.Unconfined),
        )

        coordinator.reconcileLibraryCanvases("user-1")

        val normalized = store.loadCanvas("user-1", "region-1", "legacy-doc")
        assertEquals(SavedCanvasCloudDeleteState.NONE, normalized?.cloud?.deleteState)
        assertFalse(normalized?.publish?.isPublished ?: true)
    }

    @Test
    fun saveCloudOnlyPlan_updatesExistingCloudDocument() = runBlocking {
        val store = FakeSavedCanvasStore()
        val api = FakeGeoJsonPrivateCloudDataSource(
            listResponse = GeoJsonPrivateDocumentListResponse(
                listOf(
                    GeoJsonPrivateDocumentListItem(
                        documentId = "remote",
                        name = "Remote",
                        version = 3,
                        sizeBytes = 100,
                        publishedSlug = "remote-plan",
                    ),
                ),
            ),
        )
        val coordinator = GeoJsonSyncCoordinator(
            canvasRepository = store,
            cloudApi = api,
            drawingCanvasSession = DrawingCanvasSessionState(),
            backgroundScope = CoroutineScope(Dispatchers.Unconfined),
        )

        val saved = coordinator.saveCanvasAndScheduleSync(
            userId = "user-1",
            regionId = "region-1",
            canvasId = "remote",
            name = "Edited remote",
            notes = "edited notes",
            drawings = emptyList(),
            cloudOnlyOrigin = CloudOnlyPlanOrigin(
                documentId = "remote",
                version = 3,
                sizeBytes = 100,
                publishedSlug = "remote-plan",
            ),
        )

        assertEquals("remote", saved.id)
        assertEquals("remote", saved.cloud.cloudDocumentId)
        assertTrue(saved.cloud.syncEnabled)
        assertEquals(1, api.updatedDocumentIds.size)
        assertTrue(api.createdPayloads.isEmpty())
        val synced = store.loadCanvas("user-1", "region-1", "remote")
        assertEquals(9, synced?.cloud?.cloudVersion)
        assertEquals(SavedCanvasCloudSyncStatus.CLEAN, synced?.cloud?.syncStatus)
        assertEquals("remote-plan", synced?.publish?.publishedSlug)
    }

    @Test
    fun createCanvasCopy_createsIndependentRawPlanWithoutCloudOrPublishState() = runBlocking {
        val store = FakeSavedCanvasStore()
        val source = sampleCanvas(
            id = "source-plan",
            cloud = SavedCanvasCloudState(
                syncEnabled = true,
                cloudDocumentId = "cloud-source",
                cloudVersion = 4,
                ownerUserId = "user-1",
                syncStatus = SavedCanvasCloudSyncStatus.CLEAN,
            ),
        ).copy(
            info = CanvasInfo(title = "Original", notes = "Keep these notes"),
            publish = SavedCanvasPublishState(
                publishedDocumentId = "published-1",
                publishedSlug = "original-plan",
                publishedTitle = "Published original",
            ),
        )
        store.saveCanvas(source)
        val session = DrawingCanvasSessionState().apply {
            currentCanvasSourceId = "source-plan"
        }
        val coordinator = GeoJsonSyncCoordinator(
            canvasRepository = store,
            cloudApi = FakeGeoJsonPrivateCloudDataSource(),
            drawingCanvasSession = session,
            backgroundScope = CoroutineScope(Dispatchers.Unconfined),
            uuidProvider = { "copy-plan" },
        )

        val copied = coordinator.createCanvasCopyAndScheduleSync(
            userId = "user-1",
            source = source,
            name = "Original - Copy",
            enableSync = false,
        )

        assertEquals("copy-plan", copied.id)
        assertEquals("Original - Copy", copied.name)
        assertEquals("Keep these notes", copied.notes)
        assertFalse(copied.cloud.syncEnabled)
        assertNull(copied.cloud.cloudDocumentId)
        assertFalse(copied.publish.isPublished)
        assertEquals(source, store.loadCanvas("user-1", "region-1", "source-plan"))
        assertNotNull(store.loadCanvas("user-1", "region-1", "copy-plan"))
        assertEquals("source-plan", session.currentCanvasSourceId)
    }

    @Test
    fun saveCloudOnlyPlan_createsUnsyncedLocalCopyWhenRequested() = runBlocking {
        val store = FakeSavedCanvasStore()
        val api = FakeGeoJsonPrivateCloudDataSource()
        val coordinator = GeoJsonSyncCoordinator(
            canvasRepository = store,
            cloudApi = api,
            drawingCanvasSession = DrawingCanvasSessionState(),
            backgroundScope = CoroutineScope(Dispatchers.Unconfined),
            uuidProvider = { "local-copy" },
        )

        val saved = coordinator.saveCanvasAndScheduleSync(
            userId = "user-1",
            regionId = "region-1",
            canvasId = "remote",
            name = "Local copy",
            drawings = emptyList(),
            cloudOnlyOrigin = CloudOnlyPlanOrigin("remote", 3, 100, null),
            cloudOnlySaveDestination = CloudOnlySaveDestination.CREATE_LOCAL_COPY,
        )

        assertEquals("local-copy", saved.id)
        assertFalse(saved.cloud.syncEnabled)
        assertNull(saved.cloud.cloudDocumentId)
        assertTrue(api.createdPayloads.isEmpty())
        assertTrue(api.updatedDocumentIds.isEmpty())
    }

    @Test
    fun saveCloudOnlyPlan_rejectsCopyWhenRestricted() = runBlocking {
        val store = FakeSavedCanvasStore()
        val api = FakeGeoJsonPrivateCloudDataSource()
        val coordinator = GeoJsonSyncCoordinator(
            canvasRepository = store,
            cloudApi = api,
            drawingCanvasSession = DrawingCanvasSessionState(),
            backgroundScope = CoroutineScope(Dispatchers.Unconfined),
            uuidProvider = { "local-copy" },
        )

        val result = runCatching {
            coordinator.saveCanvasAndScheduleSync(
                userId = "user-1",
                regionId = "region-1",
                canvasId = "remote",
                name = "Local copy",
                drawings = emptyList(),
                cloudOnlyOrigin = CloudOnlyPlanOrigin(
                    documentId = "remote",
                    version = 3,
                    sizeBytes = 100,
                    publishedSlug = null,
                    restrictions = setOf(GEOJSON_DOCUMENT_RESTRICTION_COPY),
                ),
                cloudOnlySaveDestination = CloudOnlySaveDestination.CREATE_LOCAL_COPY,
            )
        }

        assertTrue(result.exceptionOrNull() is GeoJsonCopyRestrictedException)
        assertTrue(api.createdPayloads.isEmpty())
        assertTrue(api.updatedDocumentIds.isEmpty())
    }

    @Test
    fun saveCloudOnlyPlan_createsSyncedLocalCopyWhenRequested() = runBlocking {
        val store = FakeSavedCanvasStore()
        val session = DrawingCanvasSessionState().apply {
            currentCanvasSourceId = "remote"
        }
        val api = FakeGeoJsonPrivateCloudDataSource()
        val coordinator = GeoJsonSyncCoordinator(
            canvasRepository = store,
            cloudApi = api,
            drawingCanvasSession = session,
            backgroundScope = CoroutineScope(Dispatchers.Unconfined),
            uuidProvider = { "local-copy" },
        )

        coordinator.saveCanvasAndScheduleSync(
            userId = "user-1",
            regionId = "region-1",
            canvasId = "remote",
            name = "Synced local copy",
            drawings = emptyList(),
            cloudOnlyOrigin = CloudOnlyPlanOrigin("remote", 3, 100, null),
            cloudOnlySaveDestination = CloudOnlySaveDestination.CREATE_LOCAL_COPY,
            syncLocalCopy = true,
        )

        assertTrue(api.updatedDocumentIds.isEmpty())
        assertEquals(1, api.createdPayloads.size)
        assertNotNull(store.loadCanvas("user-1", "region-1", "created-doc"))
        assertEquals("created-doc", session.currentCanvasSourceId)
    }

    @Test
    fun saveCloudOnlyPlan_usesStandardConflictHandlingWhenRemoteChanged() = runBlocking {
        val store = FakeSavedCanvasStore()
        val api = FakeGeoJsonPrivateCloudDataSource(
            listResponse = GeoJsonPrivateDocumentListResponse(
                listOf(
                    GeoJsonPrivateDocumentListItem(
                        documentId = "remote",
                        name = "Remote",
                        version = 4,
                        sizeBytes = 100,
                    ),
                ),
            ),
        )
        val coordinator = GeoJsonSyncCoordinator(
            canvasRepository = store,
            cloudApi = api,
            drawingCanvasSession = DrawingCanvasSessionState(),
            backgroundScope = CoroutineScope(Dispatchers.Unconfined),
        )

        coordinator.saveCanvasAndScheduleSync(
            userId = "user-1",
            regionId = "region-1",
            canvasId = "remote",
            name = "Edited remote",
            drawings = emptyList(),
            cloudOnlyOrigin = CloudOnlyPlanOrigin(
                documentId = "remote",
                version = 3,
                sizeBytes = 100,
                publishedSlug = null,
            ),
        )

        assertTrue(api.updatedDocumentIds.isEmpty())
        assertEquals(
            SavedCanvasCloudSyncStatus.CONFLICT,
            store.loadCanvas("user-1", "region-1", "remote")?.cloud?.syncStatus,
        )
    }

    @Test
    fun saveViewerPlan_createsSyncedCopyInsteadOfUpdatingSharedDocument() = runBlocking {
        val store = FakeSavedCanvasStore()
        store.saveCanvas(
            sampleCanvas(
                id = "shared-local",
                cloud = SavedCanvasCloudState(
                    syncEnabled = true,
                    cloudDocumentId = "shared-doc",
                    cloudVersion = 3,
                    ownerUserId = "owner-1",
                    permission = GeoJsonDocumentPermission.VIEWER,
                    syncStatus = SavedCanvasCloudSyncStatus.CLEAN,
                ),
            ),
        )
        val session = DrawingCanvasSessionState().apply {
            currentCanvasSourceId = "shared-local"
        }
        val api = FakeGeoJsonPrivateCloudDataSource()
        val coordinator = GeoJsonSyncCoordinator(
            canvasRepository = store,
            cloudApi = api,
            drawingCanvasSession = session,
            backgroundScope = CoroutineScope(Dispatchers.Unconfined),
            uuidProvider = { "viewer-copy" },
        )

        coordinator.saveCanvasAndScheduleSync(
            userId = "user-1",
            regionId = "region-1",
            canvasId = "shared-local",
            name = "Viewer copy",
            drawings = emptyList(),
            cloudOnlySaveDestination = CloudOnlySaveDestination.CREATE_LOCAL_COPY,
            syncLocalCopy = true,
        )

        assertTrue(api.updatedDocumentIds.isEmpty())
        assertEquals(1, api.createdPayloads.size)
        assertNotNull(store.loadCanvas("user-1", "region-1", "shared-local"))
        assertNotNull(store.loadCanvas("user-1", "region-1", "created-doc"))
        assertEquals("created-doc", session.currentCanvasSourceId)
    }

    @Test
    fun retrySync_mapsServerVersionConflictToConflictState() = runBlocking {
        val store = FakeSavedCanvasStore()
        store.saveCanvas(
            sampleCanvas(
                id = "shared-edit",
                cloud = SavedCanvasCloudState(
                    syncEnabled = true,
                    cloudDocumentId = "shared-edit",
                    cloudVersion = 4,
                    ownerUserId = "owner-1",
                    permission = GeoJsonDocumentPermission.EDITOR,
                    cloudSyncDirty = true,
                    syncStatus = SavedCanvasCloudSyncStatus.DIRTY,
                ),
            ),
        )
        val api = FakeGeoJsonPrivateCloudDataSource(
            listResponse = GeoJsonPrivateDocumentListResponse(
                listOf(
                    GeoJsonPrivateDocumentListItem(
                        documentId = "shared-edit",
                        ownerUserId = "owner-1",
                        name = "Shared edit",
                        version = 4,
                        permission = GeoJsonDocumentPermission.EDITOR,
                        sizeBytes = 100,
                    ),
                ),
            ),
            updateError = GeoJsonCloudException.Conflict("version conflict"),
        )
        val coordinator = GeoJsonSyncCoordinator(
            canvasRepository = store,
            cloudApi = api,
            drawingCanvasSession = DrawingCanvasSessionState(),
            backgroundScope = CoroutineScope(Dispatchers.Unconfined),
        )

        val result = coordinator.retrySync("user-1", "region-1", "shared-edit")

        assertEquals(SavedCanvasCloudSyncStatus.CONFLICT, result?.cloud?.syncStatus)
        assertEquals(
            SavedCanvasCloudSyncStatus.CONFLICT,
            store.loadCanvas("user-1", "region-1", "shared-edit")?.cloud?.syncStatus,
        )
    }

    @Test
    fun loadCloudOnlyPlan_parsesWithoutSavingOrChangingSession() = runBlocking {
        val store = FakeSavedCanvasStore()
        val session = DrawingCanvasSessionState()
        val api = FakeGeoJsonPrivateCloudDataSource(
            downloads = mutableMapOf(
                "remote" to sampleGeoJson("region-1", "Remote", "feature-1"),
            ),
        )
        val coordinator = GeoJsonSyncCoordinator(
            canvasRepository = store,
            cloudApi = api,
            drawingCanvasSession = session,
            backgroundScope = CoroutineScope(Dispatchers.Unconfined),
        )

        val plan = coordinator.loadCloudOnlyPlan(
            GeoJsonPrivateDocumentListItem(
                documentId = "remote",
                name = "Remote",
                version = 1,
                sizeBytes = 1,
                createdAt = "created",
                updatedAt = "updated",
            ),
        )

        assertEquals("region-1", plan.regionId)
        assertEquals("Remote", plan.title)
        assertEquals(1, plan.drawings.size)
        assertEquals(
            CloudOnlyPlanOrigin(
                documentId = "remote",
                version = 1,
                sizeBytes = 1,
                publishedSlug = null,
            ),
            plan.cloudOnlyOrigin,
        )
        assertTrue(store.loadAllCanvases("user-1").isEmpty())
        assertNull(session.currentCanvasSourceId)
        assertTrue(session.wipCanvasesByRegion.isEmpty())
    }

    @Test
    fun reconcile_linkOnlyPlanAbsentFromList_isValidatedAndRetained() = runBlocking {
        val store = FakeSavedCanvasStore()
        store.saveCanvas(
            sampleCanvas(
                id = "link-doc",
                cloud = SavedCanvasCloudState(
                    syncEnabled = true,
                    cloudDocumentId = "link-doc",
                    cloudVersion = 2,
                    ownerUserId = "owner-1",
                    permission = GeoJsonDocumentPermission.VIEWER,
                    shareToken = "share-token",
                    syncStatus = SavedCanvasCloudSyncStatus.CLEAN,
                ),
            ),
        )
        val api = FakeGeoJsonPrivateCloudDataSource(
            details = mutableMapOf(
                "link-doc" to privateDetail(
                    documentId = "link-doc",
                    version = 2,
                    permission = GeoJsonDocumentPermission.VIEWER,
                ),
            ),
        )
        val coordinator = GeoJsonSyncCoordinator(
            canvasRepository = store,
            cloudApi = api,
            drawingCanvasSession = DrawingCanvasSessionState(),
            backgroundScope = CoroutineScope(Dispatchers.Unconfined),
        )

        val result = coordinator.reconcileLibraryCanvases("user-1")

        assertEquals(0, result.revokedShareLinkCount)
        assertEquals("share-token", store.loadCanvas("user-1", "region-1", "link-doc")?.cloud?.shareToken)
        assertEquals(listOf("link-doc" to "share-token"), api.requestedDetailTokens)
    }

    @Test
    fun reconcile_linkValidationNetworkFailure_keepsCachedPlanAndToken() = runBlocking {
        val store = FakeSavedCanvasStore()
        store.saveCanvas(
            sampleCanvas(
                id = "link-doc",
                cloud = SavedCanvasCloudState(
                    syncEnabled = true,
                    cloudDocumentId = "link-doc",
                    cloudVersion = 2,
                    ownerUserId = "owner-1",
                    permission = GeoJsonDocumentPermission.EDITOR,
                    shareToken = "share-token",
                    syncStatus = SavedCanvasCloudSyncStatus.CLEAN,
                ),
            ),
        )
        val api = FakeGeoJsonPrivateCloudDataSource(
            detailError = GeoJsonCloudException.NetworkFailure(java.io.IOException("offline")),
        )
        val coordinator = GeoJsonSyncCoordinator(
            canvasRepository = store,
            cloudApi = api,
            drawingCanvasSession = DrawingCanvasSessionState(),
            backgroundScope = CoroutineScope(Dispatchers.Unconfined),
        )

        coordinator.reconcileLibraryCanvases("user-1")

        val retained = store.loadCanvas("user-1", "region-1", "link-doc")
        assertNotNull(retained)
        assertEquals("share-token", retained?.cloud?.shareToken)
    }

    @Test
    fun reconcile_invalidLinkWithoutDirectAccess_removesRememberedPlan() = runBlocking {
        val store = FakeSavedCanvasStore()
        store.saveCanvas(
            sampleCanvas(
                id = "link-doc",
                cloud = SavedCanvasCloudState(
                    syncEnabled = true,
                    cloudDocumentId = "link-doc",
                    cloudVersion = 2,
                    ownerUserId = "owner-1",
                    permission = GeoJsonDocumentPermission.VIEWER,
                    shareToken = "share-token",
                    syncStatus = SavedCanvasCloudSyncStatus.CLEAN,
                ),
            ),
        )
        val coordinator = GeoJsonSyncCoordinator(
            canvasRepository = store,
            cloudApi = FakeGeoJsonPrivateCloudDataSource(
                detailError = GeoJsonCloudException.NotFound("missing"),
            ),
            drawingCanvasSession = DrawingCanvasSessionState(),
            backgroundScope = CoroutineScope(Dispatchers.Unconfined),
        )

        val result = coordinator.reconcileLibraryCanvases("user-1")

        assertEquals(1, result.revokedShareLinkCount)
        assertNull(store.loadCanvas("user-1", "region-1", "link-doc"))
        assertEquals("This share link has expired or been revoked.", result.userMessage)
    }

    @Test
    fun reconcile_invalidTokenWithDirectAccess_fallsBackToDirectPermission() = runBlocking {
        val store = FakeSavedCanvasStore()
        store.saveCanvas(
            sampleCanvas(
                id = "shared-doc",
                cloud = SavedCanvasCloudState(
                    syncEnabled = true,
                    cloudDocumentId = "shared-doc",
                    cloudVersion = 4,
                    ownerUserId = "owner-1",
                    permission = GeoJsonDocumentPermission.EDITOR,
                    shareToken = "share-token",
                    directPermission = GeoJsonDocumentPermission.VIEWER,
                    syncStatus = SavedCanvasCloudSyncStatus.CLEAN,
                ),
            ),
        )
        val direct = GeoJsonPrivateDocumentListItem(
            documentId = "shared-doc",
            ownerUserId = "owner-1",
            name = "Shared",
            version = 4,
            permission = GeoJsonDocumentPermission.VIEWER,
            sizeBytes = 100,
        )
        val coordinator = GeoJsonSyncCoordinator(
            canvasRepository = store,
            cloudApi = FakeGeoJsonPrivateCloudDataSource(
                listResponse = GeoJsonPrivateDocumentListResponse(listOf(direct)),
                detailError = GeoJsonCloudException.NotFound("revoked"),
            ),
            drawingCanvasSession = DrawingCanvasSessionState(),
            backgroundScope = CoroutineScope(Dispatchers.Unconfined),
        )

        coordinator.reconcileLibraryCanvases("user-1")

        val fallback = store.loadCanvas("user-1", "region-1", "shared-doc")
        assertNotNull(fallback)
        assertNull(fallback?.cloud?.shareToken)
        assertNull(fallback?.cloud?.directPermission)
        assertEquals(GeoJsonDocumentPermission.VIEWER, fallback?.cloud?.permission)
    }

    @Test
    fun retrySync_linkEditorWritesWithTokenAndIfMatchPath() = runBlocking {
        val store = FakeSavedCanvasStore()
        store.saveCanvas(
            sampleCanvas(
                id = "link-edit",
                cloud = SavedCanvasCloudState(
                    syncEnabled = true,
                    cloudDocumentId = "link-edit",
                    cloudVersion = 3,
                    ownerUserId = "owner-1",
                    permission = GeoJsonDocumentPermission.EDITOR,
                    shareToken = "editor-token",
                    cloudSyncDirty = true,
                    syncStatus = SavedCanvasCloudSyncStatus.DIRTY,
                ),
            ),
        )
        val api = FakeGeoJsonPrivateCloudDataSource(
            details = mutableMapOf(
                "link-edit" to privateDetail(
                    documentId = "link-edit",
                    version = 3,
                    permission = GeoJsonDocumentPermission.EDITOR,
                ),
            ),
        )
        val coordinator = GeoJsonSyncCoordinator(
            canvasRepository = store,
            cloudApi = api,
            drawingCanvasSession = DrawingCanvasSessionState(),
            backgroundScope = CoroutineScope(Dispatchers.Unconfined),
        )

        coordinator.retrySync("user-1", "region-1", "link-edit")

        assertEquals(listOf("link-edit"), api.updatedDocumentIds)
        assertEquals(listOf("editor-token"), api.updateShareTokens)
    }

    @Test
    fun retrySync_linkViewerNeverUploadsAndDownloadsWithToken() = runBlocking {
        val store = FakeSavedCanvasStore()
        store.saveCanvas(
            sampleCanvas(
                id = "link-view",
                cloud = SavedCanvasCloudState(
                    syncEnabled = true,
                    cloudDocumentId = "link-view",
                    cloudVersion = 3,
                    ownerUserId = "owner-1",
                    permission = GeoJsonDocumentPermission.VIEWER,
                    shareToken = "viewer-token",
                    cloudSyncDirty = true,
                    syncStatus = SavedCanvasCloudSyncStatus.DIRTY,
                ),
            ),
        )
        val api = FakeGeoJsonPrivateCloudDataSource(
            details = mutableMapOf(
                "link-view" to privateDetail(
                    documentId = "link-view",
                    version = 3,
                    permission = GeoJsonDocumentPermission.VIEWER,
                ),
            ),
            downloads = mutableMapOf(
                "link-view" to sampleGeoJson("region-1", "Remote", "feature-1"),
            ),
        )
        val coordinator = GeoJsonSyncCoordinator(
            canvasRepository = store,
            cloudApi = api,
            drawingCanvasSession = DrawingCanvasSessionState(),
            backgroundScope = CoroutineScope(Dispatchers.Unconfined),
        )

        coordinator.retrySync("user-1", "region-1", "link-view")

        assertTrue(api.updatedDocumentIds.isEmpty())
        assertEquals(listOf("link-view" to "viewer-token"), api.requestedDownloadTokens)
    }

    @Test
    fun openShareLink_offlineReusesPreviouslyRememberedTokenBackedPlan() = runBlocking {
        val store = FakeSavedCanvasStore()
        val cached = sampleCanvas(
            id = "cached-link",
            cloud = SavedCanvasCloudState(
                syncEnabled = true,
                cloudDocumentId = "link-doc",
                cloudVersion = 2,
                ownerUserId = "owner-1",
                permission = GeoJsonDocumentPermission.VIEWER,
                shareToken = "same-token",
                syncStatus = SavedCanvasCloudSyncStatus.CLEAN,
            ),
        )
        store.saveCanvas(cached)
        val coordinator = GeoJsonSyncCoordinator(
            canvasRepository = store,
            cloudApi = FakeGeoJsonPrivateCloudDataSource(
                detailError = GeoJsonCloudException.NetworkFailure(java.io.IOException("offline")),
            ),
            drawingCanvasSession = DrawingCanvasSessionState(),
            backgroundScope = CoroutineScope(Dispatchers.Unconfined),
        )

        val opened = coordinator.openShareLink(
            userId = "user-1",
            link = PendingGeoJsonShareLink("link-doc", "same-token"),
        )

        assertEquals(cached, opened)
        assertEquals(1, store.loadAllCanvases("user-1").size)
    }

    @Test
    fun openShareLink_preservesUnsyncedLocalEditsAndMarksConflictWhenRemoteAdvanced() = runBlocking {
        val store = FakeSavedCanvasStore()
        val dirty = sampleCanvas(
            id = "local-existing",
            cloud = SavedCanvasCloudState(
                syncEnabled = true,
                cloudDocumentId = "link-doc",
                cloudVersion = 2,
                ownerUserId = "owner-1",
                permission = GeoJsonDocumentPermission.EDITOR,
                shareToken = "old-token",
                cloudSyncDirty = true,
                syncStatus = SavedCanvasCloudSyncStatus.DIRTY,
            ),
        ).copy(
            info = CanvasInfo(title = "Unsynced local"),
            drawings = sampleGeoJsonDrawings("local-feature"),
        )
        store.saveCanvas(dirty)
        val api = FakeGeoJsonPrivateCloudDataSource(
            details = mutableMapOf(
                "link-doc" to privateDetail(
                    documentId = "link-doc",
                    version = 3,
                    permission = GeoJsonDocumentPermission.EDITOR,
                    geoJson = sampleGeoJson("region-1", "Remote changed", "remote-feature"),
                ),
            ),
        )
        val coordinator = GeoJsonSyncCoordinator(
            canvasRepository = store,
            cloudApi = api,
            drawingCanvasSession = DrawingCanvasSessionState(),
            backgroundScope = CoroutineScope(Dispatchers.Unconfined),
        )

        val opened = coordinator.openShareLink(
            userId = "user-1",
            link = PendingGeoJsonShareLink("link-doc", "new-token"),
        )

        assertEquals("Unsynced local", opened.info.title)
        assertEquals("local-feature", opened.drawings.single().id)
        assertTrue(opened.cloud.cloudSyncDirty)
        assertEquals(SavedCanvasCloudSyncStatus.CONFLICT, opened.cloud.syncStatus)
        assertEquals("new-token", opened.cloud.shareToken)
    }

    @Test
    fun openShareLink_directViewerPlusEditorLinkRetainsTokenAsElevatedAccess() = runBlocking {
        val store = FakeSavedCanvasStore()
        val direct = GeoJsonPrivateDocumentListItem(
            documentId = "link-doc",
            ownerUserId = "owner-1",
            name = "Shared",
            version = 2,
            permission = GeoJsonDocumentPermission.VIEWER,
            sizeBytes = 100,
        )
        val api = FakeGeoJsonPrivateCloudDataSource(
            listResponse = GeoJsonPrivateDocumentListResponse(listOf(direct)),
            details = mutableMapOf(
                "link-doc" to privateDetail(
                    documentId = "link-doc",
                    version = 2,
                    permission = GeoJsonDocumentPermission.EDITOR,
                ),
            ),
        )
        val coordinator = GeoJsonSyncCoordinator(
            canvasRepository = store,
            cloudApi = api,
            drawingCanvasSession = DrawingCanvasSessionState(),
            backgroundScope = CoroutineScope(Dispatchers.Unconfined),
        )

        val opened = coordinator.openShareLink(
            userId = "user-1",
            link = PendingGeoJsonShareLink("link-doc", "editor-token"),
        )

        assertEquals(GeoJsonDocumentPermission.EDITOR, opened.cloud.permission)
        assertEquals(GeoJsonDocumentPermission.VIEWER, opened.cloud.directPermission)
        assertEquals("editor-token", opened.cloud.shareToken)
    }

    @Test
    fun openShareLink_directEditorWithViewerLinkDropsUnnecessaryToken() = runBlocking {
        val store = FakeSavedCanvasStore()
        val direct = GeoJsonPrivateDocumentListItem(
            documentId = "link-doc",
            ownerUserId = "owner-1",
            name = "Shared",
            version = 2,
            permission = GeoJsonDocumentPermission.EDITOR,
            sizeBytes = 100,
        )
        val api = FakeGeoJsonPrivateCloudDataSource(
            listResponse = GeoJsonPrivateDocumentListResponse(listOf(direct)),
            details = mutableMapOf(
                "link-doc" to privateDetail(
                    documentId = "link-doc",
                    version = 2,
                    permission = GeoJsonDocumentPermission.EDITOR,
                ),
            ),
        )
        val coordinator = GeoJsonSyncCoordinator(
            canvasRepository = store,
            cloudApi = api,
            drawingCanvasSession = DrawingCanvasSessionState(),
            backgroundScope = CoroutineScope(Dispatchers.Unconfined),
        )

        val opened = coordinator.openShareLink(
            userId = "user-1",
            link = PendingGeoJsonShareLink("link-doc", "viewer-token"),
        )

        assertEquals(GeoJsonDocumentPermission.EDITOR, opened.cloud.permission)
        assertNull(opened.cloud.directPermission)
        assertNull(opened.cloud.shareToken)
    }

    @Test
    fun openShareLink_reusesExistingRemoteDocumentWithoutDuplicate() = runBlocking {
        val store = FakeSavedCanvasStore()
        store.saveCanvas(
            sampleCanvas(
                id = "local-existing",
                cloud = SavedCanvasCloudState(
                    syncEnabled = true,
                    cloudDocumentId = "link-doc",
                    cloudVersion = 1,
                    ownerUserId = "owner-1",
                    permission = GeoJsonDocumentPermission.VIEWER,
                    shareToken = "old-token",
                    syncStatus = SavedCanvasCloudSyncStatus.CLEAN,
                ),
            ),
        )
        val api = FakeGeoJsonPrivateCloudDataSource(
            details = mutableMapOf(
                "link-doc" to privateDetail(
                    documentId = "link-doc",
                    version = 2,
                    permission = GeoJsonDocumentPermission.EDITOR,
                    geoJson = sampleGeoJson("region-1", "Opened", "feature-1"),
                ),
            ),
        )
        val coordinator = GeoJsonSyncCoordinator(
            canvasRepository = store,
            cloudApi = api,
            drawingCanvasSession = DrawingCanvasSessionState(),
            backgroundScope = CoroutineScope(Dispatchers.Unconfined),
        )

        val opened = coordinator.openShareLink(
            userId = "user-1",
            link = PendingGeoJsonShareLink("link-doc", "new-token"),
        )

        assertEquals("local-existing", opened.id)
        assertEquals("new-token", opened.cloud.shareToken)
        assertEquals(GeoJsonDocumentPermission.EDITOR, opened.cloud.permission)
        assertEquals("Plan Owner", opened.cloud.owner?.displayName)
        assertEquals("owner-1/avatar.webp", opened.cloud.owner?.avatarPath)
        assertEquals(1, store.loadAllCanvases("user-1").size)
    }

    private fun sampleGeoJsonDrawings(featureId: String) =
        DrawingGeoJsonImporter.parseGeoJson(
            geoJson = sampleGeoJson("region-1", "Sample", featureId),
            fileDisplayName = null,
        ).drawings

    private fun privateDetail(
        documentId: String,
        version: Int,
        permission: GeoJsonDocumentPermission,
        geoJson: String = sampleGeoJson("region-1", "Shared", "feature-1"),
    ) = GeoJsonPrivateDocumentDetail(
        documentId = documentId,
        owner = GeoJsonDocumentMemberUser(
            userId = "owner-1",
            username = "owner",
            displayName = "Plan Owner",
            avatarPath = "owner-1/avatar.webp",
        ),
        name = "Shared",
        version = version,
        permission = permission,
        sizeBytes = 100,
        createdAt = "2026-09-24T00:00:00Z",
        updatedAt = "2026-09-25T00:00:00Z",
        publishedSlug = null,
        bbox = null,
        centroid = null,
        geoJson = geoJson,
    )

    private fun sampleCanvas(
        id: String,
        cloud: SavedCanvasCloudState,
        publish: com.dmcdev.yama.draw.SavedCanvasPublishState = com.dmcdev.yama.draw.SavedCanvasPublishState(),
    ): SavedCanvas = SavedCanvas(
        id = id,
        userId = "user-1",
        regionId = "region-1",
        info = CanvasInfo(title = id, notes = "notes"),
        createdAtEpochMs = 10,
        updatedAtEpochMs = 20,
        drawings = emptyList(),
        cloud = cloud,
        publish = publish,
    )

    private fun sampleGeoJson(
        regionId: String,
        canvasName: String,
        featureId: String,
    ): String = """
        {
          "type": "FeatureCollection",
          "metadata": {
            "regionId": "$regionId",
            "canvasName": "$canvasName"
          },
          "features": [
            {
              "type": "Feature",
              "id": "$featureId",
              "geometry": {
                "type": "Point",
                "coordinates": [139.7, 35.6]
              },
              "properties": {
                "mode": "POI",
                "colorHex": "#FF0000"
              }
            }
          ]
        }
    """.trimIndent()
}

private class FakeSavedCanvasStore : SavedCanvasStore {
    private val canvases = linkedMapOf<String, SavedCanvas>()

    override suspend fun loadAllCanvases(userId: String): List<SavedCanvas> = canvases.values
        .filter { it.userId == userId }
        .sortedByDescending(SavedCanvas::updatedAtEpochMs)

    override suspend fun loadCanvas(
        userId: String,
        regionId: String,
        canvasId: String,
    ): SavedCanvas? = canvases[canvasId]
        ?.takeIf { it.userId == userId && it.regionId == regionId }

    override suspend fun saveCanvas(
        canvas: SavedCanvas,
        previousCanvasId: String?,
    ): SavedCanvas {
        previousCanvasId?.let { canvases.remove(it) }
        canvases.remove(canvas.id)
        canvases[canvas.id] = canvas
        return canvas
    }

    override suspend fun deleteCanvas(
        userId: String,
        regionId: String,
        canvasId: String,
    ) {
        canvases.remove(canvasId)
    }

    fun deleteCanvas(canvasId: String) {
        canvases.remove(canvasId)
    }
}

private class FakeGeoJsonPrivateCloudDataSource(
    var listResponse: GeoJsonPrivateDocumentListResponse = GeoJsonPrivateDocumentListResponse(
        emptyList()
    ),
    var createResponse: GeoJsonPrivateDocumentUpsertResponse = GeoJsonPrivateDocumentUpsertResponse(
        documentId = "created-doc",
        version = 0,
        created = true,
    ),
    val downloads: MutableMap<String, String> = mutableMapOf(),
    val details: MutableMap<String, GeoJsonPrivateDocumentDetail> = mutableMapOf(),
    var detailError: Exception? = null,
    var updateError: Exception? = null,
) : GeoJsonPrivateCloudDataSource {
    val deletedDocumentIds = mutableListOf<String>()
    val createdPayloads = mutableListOf<String>()
    val updatedDocumentIds = mutableListOf<String>()
    val requestedDetailTokens = mutableListOf<Pair<String, String?>>()
    val requestedDownloadTokens = mutableListOf<Pair<String, String?>>()
    val updateShareTokens = mutableListOf<String?>()

    override suspend fun listPrivateDocuments(): GeoJsonPrivateDocumentListResponse = listResponse

    override suspend fun getPrivateDocument(
        documentId: String,
        shareToken: String?,
    ): GeoJsonPrivateDocumentDetail {
        requestedDetailTokens += documentId to shareToken
        detailError?.let { throw it }
        return requireNotNull(details[documentId]) { "No detail payload for $documentId" }
    }

    override suspend fun downloadPrivateDocument(
        documentId: String,
        shareToken: String?,
    ): String {
        requestedDownloadTokens += documentId to shareToken
        return requireNotNull(downloads[documentId]) { "No download payload for $documentId" }
    }

    override suspend fun createPrivateDocument(geoJson: String): GeoJsonPrivateDocumentUpsertResponse {
        createdPayloads += geoJson
        return createResponse
    }

    override suspend fun updatePrivateDocument(
        documentId: String,
        geoJson: String,
        expectedVersion: Int?,
        shareToken: String?,
    ): GeoJsonPrivateDocumentUpsertResponse {
        updatedDocumentIds += documentId
        updateShareTokens += shareToken
        updateError?.let { throw it }
        return GeoJsonPrivateDocumentUpsertResponse(
            documentId = documentId,
            version = 9,
            created = false,
        )
    }

    override suspend fun deletePrivateDocument(documentId: String, expectedVersion: Int?) {
        deletedDocumentIds += documentId
    }
}
