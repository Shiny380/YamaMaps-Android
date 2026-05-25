package com.dmcdev.yama.draw

import org.junit.Assert.assertEquals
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
    fun decodeSavedCanvases_readsLegacyDrawingsWithoutInfo() {
        val decoded = decodeSavedCanvases(
            rawJson = """
                [
                  {
                    "id": "canvas-3",
                    "userId": "user-1",
                    "regionId": "region-1",
                    "info": {
                      "title": "Legacy drawing canvas",
                      "notes": ""
                    },
                    "createdAtEpochMs": 10,
                    "updatedAtEpochMs": 20,
                    "drawings": [
                      {
                        "id": 4,
                        "mode": "LINE",
                        "geometry": {
                          "type": "point_list",
                          "points": [
                            {
                              "latitude": -35.0,
                              "longitude": 149.0
                            },
                            {
                              "latitude": -35.001,
                              "longitude": 149.001
                            }
                          ]
                        },
                        "color": {
                          "label": "Red",
                          "hex": "#FF3B30"
                        },
                        "measurements": {
                          "lineDistanceMeters": 100.0
                        }
                      }
                    ]
                  }
                ]
            """.trimIndent(),
        )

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
                            id = 8L,
                            mode = DrawMode.POI,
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
}
