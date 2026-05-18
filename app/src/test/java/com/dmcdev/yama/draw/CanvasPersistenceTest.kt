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
}
