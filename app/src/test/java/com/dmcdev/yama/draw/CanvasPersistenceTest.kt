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
}
