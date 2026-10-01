package com.dmcdev.yama.draw

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CanvasPersistenceTest {
    @Test
    fun decodeSavedCanvases_readsLegacyEntriesWithoutNotes() {
        val decoded = decodeSavedCanvases(
            rawJson = """
                [
                  {
                    "id": "canvas-1",
                    "userId": "user-1",
                    "regionId": "region-1",
                    "name": "Legacy canvas",
                    "createdAtEpochMs": 10,
                    "updatedAtEpochMs": 20,
                    "drawings": []
                  }
                ]
            """.trimIndent(),
        )

        val canvas = decoded.single()
        assertEquals("Legacy canvas", canvas.name)
        assertEquals("", canvas.notes)
        assertEquals(CanvasInfo(title = "Legacy canvas", notes = ""), canvas.info)
        assertFalse(canvas.syncEnabled)
        assertFalse(canvas.cloud.hasCloudLinkage)
        assertFalse(canvas.publish.isPublished)
    }

    @Test
    fun encodeSavedCanvases_roundTripsNotesThroughInfoPayload() {
        val encoded = encodeSavedCanvases(
            canvases = listOf(
                SavedCanvas(
                    id = "canvas-2",
                    userId = "user-1",
                    regionId = "region-9",
                    info = CanvasInfo(
                        title = "Survey A",
                        notes = "ridge line and creek",
                    ),
                    createdAtEpochMs = 100,
                    updatedAtEpochMs = 200,
                    drawings = emptyList(),
                ),
            ),
        )

        val decoded = decodeSavedCanvases(encoded).single()

        assertEquals("Survey A", decoded.name)
        assertEquals("ridge line and creek", decoded.notes)
        assertTrue(encoded.contains("\"info\""))
    }

    @Test
    fun slugOnlyPublishState_countsAsPublished() {
        val state = SavedCanvasPublishState(
            publishedSlug = "ridge-survey-a1",
        )

        assertTrue(state.isPublished)
    }

    @Test
    fun encodeSavedCanvases_roundTripsCloudAndPublishState() {
        val encoded = encodeSavedCanvases(
            canvases = listOf(
                SavedCanvas(
                    id = "document-9",
                    userId = "user-1",
                    regionId = "region-9",
                    info = CanvasInfo(title = "Cloud doc"),
                    createdAtEpochMs = 100,
                    updatedAtEpochMs = 250,
                    drawings = emptyList(),
                    cloud = SavedCanvasCloudState(
                        syncEnabled = false,
                        cloudDocumentId = null,
                        cloudVersion = 7,
                        cloudSizeBytes = 8192,
                        ownerUserId = "owner-1",
                        owner = com.dmcdev.yama.draw.cloud.GeoJsonDocumentMemberUser(
                            userId = "owner-1",
                            username = "dan",
                            displayName = "Daniel",
                            avatarPath = "owner-1/avatar.webp",
                        ),
                        shareToken = "share-token",
                        directPermission = com.dmcdev.yama.draw.cloud.GeoJsonDocumentPermission.VIEWER,
                        cloudSyncDirty = true,
                        syncStatus = SavedCanvasCloudSyncStatus.ERROR,
                        syncErrorCode = SavedCanvasCloudErrorCode.TOO_LARGE,
                        syncErrorMessage = "document too large",
                        lastSyncAttemptAtEpochMs = 210,
                        lastSyncSucceededAtEpochMs = 150,
                        deleteState = SavedCanvasCloudDeleteState.SOFT_DELETED_PUBLISHED,
                        deletedAtEpochMs = 220,
                        restrictions = setOf("copy", "future-capability"),
                    ),
                    publish = SavedCanvasPublishState(
                        publishedDocumentId = "published-9",
                        publishedSlug = "cloud-doc-a1",
                        publishedTitle = "Cloud doc",
                        publishedDescription = "Shared publicly",
                        publishedVisibility = "public",
                        publishedModerationStatus = "active",
                        publishedSourceVersion = 7,
                        publishedSizeBytes = 2048,
                        publishedBbox = listOf(1.0, 2.0, 3.0, 4.0),
                        publishedCentroid = listOf(2.5, 3.5),
                        publishedReportCount = 0,
                        publishedCreatedAt = "2026-06-15T00:00:00Z",
                        publishedUpdatedAt = "2026-06-15T01:00:00Z",
                    ),
                ),
            ),
        )

        val decoded = decodeSavedCanvases(encoded).single()

        assertEquals(false, decoded.syncEnabled)
        assertEquals(7, decoded.cloudVersion)
        assertEquals(8192L, decoded.cloud.cloudSizeBytes)
        assertEquals("owner-1", decoded.cloud.ownerUserId)
        assertEquals("dan", decoded.cloud.owner?.username)
        assertEquals("Daniel", decoded.cloud.owner?.displayName)
        assertEquals("owner-1/avatar.webp", decoded.cloud.owner?.avatarPath)
        assertEquals("share-token", decoded.cloud.shareToken)
        assertEquals(
            com.dmcdev.yama.draw.cloud.GeoJsonDocumentPermission.VIEWER,
            decoded.cloud.directPermission,
        )
        assertTrue(decoded.cloud.cloudSyncDirty)
        assertEquals(setOf("copy", "future-capability"), decoded.cloud.restrictions)
        assertEquals(SavedCanvasCloudSyncStatus.ERROR, decoded.cloud.syncStatus)
        assertEquals(
            SavedCanvasCloudDeleteState.SOFT_DELETED_PUBLISHED,
            decoded.cloud.deleteState,
        )
        assertEquals("published-9", decoded.publish.publishedDocumentId)
        assertEquals("cloud-doc-a1", decoded.publish.publishedSlug)
        assertEquals(listOf(1.0, 2.0, 3.0, 4.0), decoded.publish.publishedBbox)
        assertTrue(decoded.publish.isPublished)
        assertTrue(encoded.contains("\"cloud\""))
        assertTrue(encoded.contains("\"publish\""))
    }

    @Test
    fun decodeSavedCanvases_readsLegacyCloudStateWithoutShareToken() {
        val decoded = decodeSavedCanvases(
            """
            [
              {
                "id": "doc-legacy",
                "userId": "user-1",
                "regionId": "region-1",
                "info": {"title": "Legacy"},
                "createdAtEpochMs": 10,
                "updatedAtEpochMs": 20,
                "drawings": [],
                "cloud": {
                  "syncEnabled": true,
                  "cloudDocumentId": "doc-legacy",
                  "cloudVersion": 2,
                  "permission": "EDITOR"
                }
              }
            ]
            """.trimIndent(),
        ).single()

        assertNull(decoded.cloud.shareToken)
        assertNull(decoded.cloud.directPermission)
    }

    @Test
    fun decodeSavedCanvases_readsDrawingsWithoutInfo() {
        val encoded = encodeSavedCanvases(
            canvases = listOf(
                SavedCanvas(
                    id = "canvas-3",
                    userId = "user-1",
                    regionId = "region-1",
                    info = CanvasInfo(title = "Drawing canvas"),
                    createdAtEpochMs = 10,
                    updatedAtEpochMs = 20,
                    drawings = listOf(
                        MapDrawing(
                            id = "4",
                            featureType = DrawingFeatureType.LINE,
                            geometry = PointListGeometry(
                                points = listOf(
                                    GeoPoint(latitude = -35.0, longitude = 149.0),
                                    GeoPoint(latitude = -35.001, longitude = 149.001),
                                ),
                            ),
                        ),
                    ),
                ),
            ),
        )

        val decoded = decodeSavedCanvases(encoded)

        assertEquals(CanvasInfo(), decoded.single().drawings.single().info)
    }

    @Test
    fun encodeSavedCanvases_roundTripsPerDrawingInfo() {
        val encoded = encodeSavedCanvases(
            canvases = listOf(
                SavedCanvas(
                    id = "canvas-4",
                    userId = "user-1",
                    regionId = "region-9",
                    info = CanvasInfo(title = "Survey B"),
                    createdAtEpochMs = 100,
                    updatedAtEpochMs = 200,
                    drawings = listOf(
                        MapDrawing(
                            id = "8",
                            featureType = DrawingFeatureType.POI,
                            geometry = SinglePointGeometry(
                                GeoPoint(latitude = -35.0, longitude = 149.0),
                            ),
                            info = CanvasInfo(
                                title = "Lookout",
                                notes = "Windy spot",
                            ),
                        ),
                    ),
                ),
            ),
        )

        val drawing = decodeSavedCanvases(encoded).single().drawings.single()

        assertEquals("Lookout", drawing.name)
        assertEquals("Windy spot", drawing.notes)
        assertTrue(encoded.contains("\"Lookout\""))
    }

    @Test
    fun loadAllSavedCanvasesFromEntries_filtersDedupesAndSortsAcrossRegions() {
        val canvases = loadAllSavedCanvasesFromEntries(
            entries = mapOf(
                "saved_canvas_region_a" to encodeSavedCanvases(
                    listOf(
                        SavedCanvas(
                            id = "shared",
                            userId = "user-1",
                            regionId = "region-a",
                            info = CanvasInfo(title = "Older shared"),
                            createdAtEpochMs = 10,
                            updatedAtEpochMs = 100,
                            drawings = emptyList(),
                        ),
                        SavedCanvas(
                            id = "ignore-other-user",
                            userId = "user-2",
                            regionId = "region-a",
                            info = CanvasInfo(title = "Other user"),
                            createdAtEpochMs = 10,
                            updatedAtEpochMs = 500,
                            drawings = emptyList(),
                        ),
                    ),
                ),
                "saved_canvas_region_b" to encodeSavedCanvases(
                    listOf(
                        SavedCanvas(
                            id = "shared",
                            userId = "user-1",
                            regionId = "region-b",
                            info = CanvasInfo(title = "Newer shared"),
                            createdAtEpochMs = 10,
                            updatedAtEpochMs = 300,
                            drawings = emptyList(),
                        ),
                        SavedCanvas(
                            id = "canvas-2",
                            userId = "user-1",
                            regionId = "region-c",
                            info = CanvasInfo(title = "Newest unique"),
                            createdAtEpochMs = 10,
                            updatedAtEpochMs = 400,
                            drawings = emptyList(),
                        ),
                    ),
                ),
                "not_a_canvas_key" to encodeSavedCanvases(
                    listOf(
                        SavedCanvas(
                            id = "ignored",
                            userId = "user-1",
                            regionId = "region-z",
                            info = CanvasInfo(title = "Ignored key"),
                            createdAtEpochMs = 10,
                            updatedAtEpochMs = 999,
                            drawings = emptyList(),
                        ),
                    ),
                ),
            ),
            userId = "user-1",
        )

        assertEquals(listOf("canvas-2", "shared"), canvases.map(SavedCanvas::id))
        assertEquals("region-b", canvases.last().regionId)
        assertEquals(listOf(400L, 300L), canvases.map(SavedCanvas::updatedAtEpochMs))
    }

    @Test
    fun mergeSavedCanvas_replacesPreviousCanvasIdWithoutDuplicate() {
        val merged = mergeSavedCanvas(
            canvases = listOf(
                SavedCanvas(
                    id = "local-1",
                    userId = "user-1",
                    regionId = "region-1",
                    info = CanvasInfo(title = "Local"),
                    createdAtEpochMs = 100,
                    updatedAtEpochMs = 150,
                    drawings = emptyList(),
                ),
                SavedCanvas(
                    id = "unrelated",
                    userId = "user-1",
                    regionId = "region-1",
                    info = CanvasInfo(title = "Other"),
                    createdAtEpochMs = 100,
                    updatedAtEpochMs = 140,
                    drawings = emptyList(),
                ),
            ),
            savedCanvas = SavedCanvas(
                id = "server-1",
                userId = "user-1",
                regionId = "region-1",
                info = CanvasInfo(title = "Cloud"),
                createdAtEpochMs = 100,
                updatedAtEpochMs = 200,
                drawings = emptyList(),
                cloud = SavedCanvasCloudState(
                    syncEnabled = true,
                    cloudDocumentId = "server-1",
                    cloudVersion = 0,
                    syncStatus = SavedCanvasCloudSyncStatus.CLEAN,
                ),
            ),
            previousCanvasId = "local-1",
        )

        assertEquals(listOf("server-1", "unrelated"), merged.map(SavedCanvas::id))
        assertEquals("server-1", merged.first().cloud.cloudDocumentId)
    }
}
