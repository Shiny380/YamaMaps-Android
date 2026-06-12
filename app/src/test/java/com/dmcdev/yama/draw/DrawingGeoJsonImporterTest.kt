package com.dmcdev.yama.draw

import androidx.compose.ui.graphics.Color
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.fail
import org.junit.Test

class DrawingGeoJsonImporterTest {
    @Test
    fun parseGeoJson_importsExportedLineAsLine() {
        val payload = DrawingGeoJsonImporter.parseGeoJson(
            geoJson = DrawingGeoJsonExporter.buildGeoJson(
                drawings = listOf(lineDrawingWithInfo()),
                metadata = metadata(),
                scope = ExportScope.EntireCanvas,
            ),
            fileDisplayName = "fallback.geojson",
        )

        val drawing = payload.drawings.single()

        assertEquals("1", drawing.id)
        assertEquals(DrawingFeatureType.LINE, drawing.featureType)
        assertEquals(lineDrawingWithInfo().points, drawing.points)
        assertEquals(lineDrawingWithInfo().info, drawing.info)
    }

    @Test
    fun parseGeoJson_importsExportedPoiAsPoi() {
        val payload = DrawingGeoJsonImporter.parseGeoJson(
            geoJson = DrawingGeoJsonExporter.buildGeoJson(
                drawings = listOf(poiDrawingWithInfo()),
                metadata = metadata(),
                scope = ExportScope.EntireCanvas,
            ),
            fileDisplayName = "fallback.geojson",
        )

        val drawing = payload.drawings.single()

        assertEquals(DrawingFeatureType.POI, drawing.featureType)
        assertEquals(poiDrawingWithInfo().geometry, drawing.geometry)
        assertEquals(poiDrawingWithInfo().color, drawing.color)
        assertEquals(poiDrawingWithInfo().info, drawing.info)
    }

    @Test
    fun parseGeoJson_importsExportedPolygonAsPolygon() {
        val payload = DrawingGeoJsonImporter.parseGeoJson(
            geoJson = DrawingGeoJsonExporter.buildGeoJson(
                drawings = listOf(polygonDrawingWithInfo()),
                metadata = metadata(),
                scope = ExportScope.EntireCanvas,
            ),
            fileDisplayName = "fallback.geojson",
        )

        val drawing = payload.drawings.single()

        assertEquals(DrawingFeatureType.POLYGON, drawing.featureType)
        assertEquals(polygonDrawingWithInfo().points, drawing.points)
        assertEquals(polygonDrawingWithInfo().info, drawing.info)
    }

    @Test
    fun parseGeoJson_importsRectanglePolygonWithRectangleMetadata() {
        val payload = DrawingGeoJsonImporter.parseGeoJson(
            geoJson = DrawingGeoJsonExporter.buildGeoJson(
                drawings = listOf(rectangleDrawingWithInfo()),
                metadata = metadata(),
                scope = ExportScope.EntireCanvas,
            ),
            fileDisplayName = "fallback.geojson",
        )

        val drawing = payload.drawings.single()
        val geometry = drawing.geometry as RectangleGeometry

        assertEquals(DrawingFeatureType.RECTANGLE, drawing.featureType)
        assertEquals(rectangleDrawingWithInfo().geometry, geometry)
        assertEquals(rectangleDrawingWithInfo().info, drawing.info)
    }

    @Test
    fun parseGeoJson_importsEllipsePolygonWithEllipseMetadata() {
        val payload = DrawingGeoJsonImporter.parseGeoJson(
            geoJson = DrawingGeoJsonExporter.buildGeoJson(
                drawings = listOf(ellipseDrawingWithInfo()),
                metadata = metadata(),
                scope = ExportScope.EntireCanvas,
            ),
            fileDisplayName = "fallback.geojson",
        )

        val drawing = payload.drawings.single()
        val geometry = drawing.geometry as EllipseGeometry

        assertEquals(DrawingFeatureType.ELLIPSE, drawing.featureType)
        assertEquals(ellipseDrawingWithInfo().geometry, geometry)
        assertEquals(ellipseDrawingWithInfo().info, drawing.info)
    }

    @Test
    fun parseGeoJson_convertsLongitudeLatitudeCoordinatesToGeoPoints() {
        val payload = DrawingGeoJsonImporter.parseGeoJson(
            geoJson = """
                {
                  "type": "FeatureCollection",
                  "metadata": {
                    "regionId": "file-region"
                  },
                  "features": [
                    {
                      "type": "Feature",
                      "id": "feature-id",
                      "geometry": {
                        "type": "LineString",
                        "coordinates": [[144.9876, -37.1234], [145.0876, -37.2234]]
                      },
                      "properties": {}
                    }
                  ]
                }
            """.trimIndent(),
            fileDisplayName = "coords.geojson",
        )

        assertEquals(
            listOf(
                GeoPoint(latitude = -37.1234, longitude = 144.9876),
                GeoPoint(latitude = -37.2234, longitude = 145.0876),
            ),
            payload.drawings.single().points,
        )
    }

    @Test
    fun parseGeoJson_skipsUnsupportedGeometryTypesWithoutFailing() {
        val featureCollection = featureCollection(
            features = JSONArray().apply {
                put(
                    JSONObject().apply {
                        put("type", "Feature")
                        put("id", "feature-id")
                        put(
                            "geometry",
                            JSONObject().apply {
                                put("type", "Point")
                                put("coordinates", JSONArray().put(145.0).put(-37.0))
                            },
                        )
                        put("properties", JSONObject())
                    },
                )
                put(exportedLineFeature())
            },
        )

        val payload = DrawingGeoJsonImporter.parseGeoJson(
            geoJson = featureCollection.toString(),
            fileDisplayName = "mixed.geojson",
        )

        assertEquals(1, payload.drawings.size)
        assertEquals(1, payload.skippedFeatureCount)
    }

    @Test
    fun parseGeoJson_skipsPointWithoutPoiModeWithoutFailing() {
        val featureCollection = featureCollection(
            features = JSONArray().apply {
                put(
                    JSONObject().apply {
                        put("type", "Feature")
                        put("id", "feature-id")
                        put(
                            "geometry",
                            JSONObject().apply {
                                put("type", "Point")
                                put("coordinates", JSONArray().put(145.0).put(-37.0))
                            },
                        )
                        put("properties", JSONObject())
                    },
                )
                put(exportedLineFeature())
            },
        )

        val payload = DrawingGeoJsonImporter.parseGeoJson(
            geoJson = featureCollection.toString(),
            fileDisplayName = "mixed.geojson",
        )

        assertEquals(1, payload.drawings.size)
        assertEquals(1, payload.skippedFeatureCount)
    }

    @Test
    fun parseGeoJson_skipsMalformedFeaturesAndCountsThem() {
        val featureCollection = featureCollection(
            features = JSONArray().apply {
                put(
                    JSONObject().apply {
                        put("type", "Feature")
                        put("id", "feature-id")
                        put(
                            "geometry",
                            JSONObject().apply {
                                put("type", "LineString")
                                put(
                                    "coordinates",
                                    JSONArray().put(
                                        JSONArray().put("bad").put(-37.0),
                                    ),
                                )
                            },
                        )
                        put("properties", JSONObject())
                    },
                )
                put(exportedLineFeature())
            },
        )

        val payload = DrawingGeoJsonImporter.parseGeoJson(
            geoJson = featureCollection.toString(),
            fileDisplayName = "malformed.geojson",
        )

        assertEquals(1, payload.drawings.size)
        assertEquals(1, payload.skippedFeatureCount)
    }

    @Test
    fun parseGeoJson_skipsHandAndEraserToolModesInLineStrings() {
        val featureCollection = featureCollection(
            features = JSONArray().apply {
                put(lineStringFeature(id = "hand-tool", mode = DrawingToolMode.HAND.name))
                put(lineStringFeature(id = "eraser-tool", mode = DrawingToolMode.ERASER.name))
                put(exportedLineFeature())
            },
        )

        val payload = DrawingGeoJsonImporter.parseGeoJson(
            geoJson = featureCollection.toString(),
            fileDisplayName = "tool-modes.geojson",
        )

        assertEquals(1, payload.drawings.size)
        assertEquals(DrawingFeatureType.LINE, payload.drawings.single().featureType)
        assertEquals(2, payload.skippedFeatureCount)
    }

    @Test
    fun parseGeoJson_importsCustomColorHexAndLabel() {
        val payload = DrawingGeoJsonImporter.parseGeoJson(
            geoJson = """
                {
                  "type": "FeatureCollection",
                  "metadata": {
                    "regionId": "file-region"
                  },
                  "features": [
                    {
                      "type": "Feature",
                      "id": "feature-id",
                      "geometry": {
                        "type": "LineString",
                        "coordinates": [[145.0, -37.0], [145.1, -37.1]]
                      },
                      "properties": {
                        "mode": "LINE",
                        "colorHex": "#AA00CC"
                      }
                    }
                  ]
                }
            """.trimIndent(),
            fileDisplayName = "custom-color.geojson",
        )

        val color = payload.drawings.single().color

        assertEquals("#AA00CC", color.displayName)
        assertEquals("#AA00CC", color.hex)
        assertEquals(Color(0xFFAA00CC), color.swatchColor)
    }

    @Test
    fun parseGeoJson_readsDrawingNameAndNotesFromFeatureProperties() {
        val payload = DrawingGeoJsonImporter.parseGeoJson(
            geoJson = """
                {
                  "type": "FeatureCollection",
                  "metadata": {
                    "regionId": "file-region"
                  },
                  "features": [
                    {
                      "type": "Feature",
                      "id": "feature-id",
                      "geometry": {
                        "type": "LineString",
                        "coordinates": [[145.0, -37.0], [145.1, -37.1]]
                      },
                      "properties": {
                        "mode": "LINE",
                        "name": "Ridgeline",
                        "notes": "Loose rock near summit"
                      }
                    }
                  ]
                }
            """.trimIndent(),
            fileDisplayName = "drawing-info.geojson",
        )

        assertEquals(
            CanvasInfo(title = "Ridgeline", notes = "Loose rock near summit"),
            payload.drawings.single().info,
        )
    }

    @Test
    fun parseGeoJson_defaultsMissingDrawingMetadataToEmpty() {
        val payload = DrawingGeoJsonImporter.parseGeoJson(
            geoJson = """
                {
                  "type": "FeatureCollection",
                  "metadata": {
                    "regionId": "file-region"
                  },
                  "features": [
                    {
                      "type": "Feature",
                      "id": "feature-id",
                      "geometry": {
                        "type": "LineString",
                        "coordinates": [[145.0, -37.0], [145.1, -37.1]]
                      },
                      "properties": {
                        "mode": "LINE"
                      }
                    }
                  ]
                }
            """.trimIndent(),
            fileDisplayName = "drawing-info-empty.geojson",
        )

        assertEquals(CanvasInfo(), payload.drawings.single().info)
    }

    @Test
    fun parseGeoJson_normalizesBlankDrawingNotesToEmpty() {
        val payload = DrawingGeoJsonImporter.parseGeoJson(
            geoJson = """
                {
                  "type": "FeatureCollection",
                  "metadata": {
                    "regionId": "file-region"
                  },
                  "features": [
                    {
                      "type": "Feature",
                      "id": "feature-id",
                      "geometry": {
                        "type": "LineString",
                        "coordinates": [[145.0, -37.0], [145.1, -37.1]]
                      },
                      "properties": {
                        "mode": "LINE",
                        "name": "Ridgeline",
                        "notes": "   "
                      }
                    }
                  ]
                }
            """.trimIndent(),
            fileDisplayName = "drawing-info-blank-notes.geojson",
        )

        assertEquals(
            CanvasInfo(title = "Ridgeline", notes = ""),
            payload.drawings.single().info,
        )
    }

    @Test
    fun parseGeoJson_failsWhenMetadataRegionIdIsMissing() {
        assertImportFailure(
            geoJson = """
                {
                  "type": "FeatureCollection",
                  "features": [
                    {
                      "type": "Feature",
                      "id": "feature-id",
                      "geometry": {
                        "type": "LineString",
                        "coordinates": [[145.0, -37.0], [145.1, -37.1]]
                      },
                      "properties": {
                        "regionId": "legacy-feature-region"
                      }
                    }
                  ]
                }
            """.trimIndent(),
            expectedMessage = "GeoJSON import requires metadata.regionId.",
        )
    }

    @Test
    fun parseGeoJson_failsWhenMetadataRegionIdIsBlank() {
        assertImportFailure(
            geoJson = """
                {
                  "type": "FeatureCollection",
                  "metadata": {
                    "regionId": "   "
                  },
                  "features": [
                    {
                      "type": "Feature",
                      "id": "feature-id",
                      "geometry": {
                        "type": "LineString",
                        "coordinates": [[145.0, -37.0], [145.1, -37.1]]
                      },
                      "properties": {}
                    }
                  ]
                }
            """.trimIndent(),
            expectedMessage = "GeoJSON import requires metadata.regionId.",
        )
    }

    @Test
    fun parseGeoJson_ignoresFeatureLevelRegionIdWhenMetadataRegionIdExists() {
        val payload = DrawingGeoJsonImporter.parseGeoJson(
            geoJson = featureCollection(
                metadata = JSONObject()
                    .put("regionId", "collection-region")
                    .put("canvasName", "Field notes"),
                features = JSONArray().apply {
                    put(
                        exportedLineFeature().apply {
                            getJSONObject("properties").put("regionId", "feature-region")
                        },
                    )
                },
            ).toString(),
            fileDisplayName = "ignored-feature-region.geojson",
        )

        assertEquals("collection-region", payload.regionId)
        assertFalse(payload.regionId == "feature-region")
    }

    @Test
    fun parseGeoJson_failsWhenOnlyUnsupportedFeaturesExist() {
        assertImportFailure(
            geoJson = """
                {
                  "type": "FeatureCollection",
                  "metadata": {
                    "regionId": "file-region"
                  },
                  "features": [
                    {
                      "type": "Feature",
                      "id": "feature-id",
                      "geometry": {
                        "type": "Point",
                        "coordinates": [145.0, -37.0]
                      },
                      "properties": {}
                    }
                  ]
                }
            """.trimIndent(),
            expectedMessage = "No supported GeoJSON drawings were found.",
        )
    }

    @Test
    fun parseGeoJson_prefersTopLevelCanvasNameOverFileName() {
        val payload = DrawingGeoJsonImporter.parseGeoJson(
            geoJson = DrawingGeoJsonExporter.buildGeoJson(
                drawings = listOf(lineDrawing()),
                metadata = metadata().copy(canvasName = "Named in metadata"),
                scope = ExportScope.EntireCanvas,
            ),
            fileDisplayName = "fallback-name.geojson",
        )

        assertEquals("Named in metadata", payload.canvasName)
    }

    @Test
    fun parseGeoJson_usesFileNameWhenCanvasNameMissing() {
        val payload = DrawingGeoJsonImporter.parseGeoJson(
            geoJson = DrawingGeoJsonExporter.buildGeoJson(
                drawings = listOf(lineDrawing()),
                metadata = metadata().copy(canvasName = null),
                scope = ExportScope.EntireCanvas,
            ),
            fileDisplayName = "Field Notes.geojson",
        )

        assertEquals("Field Notes", payload.canvasName)
    }

    @Test
    fun parseGeoJson_readsTopLevelNotesAndDefaultsMissingNotesToEmpty() {
        val withNotes = DrawingGeoJsonImporter.parseGeoJson(
            geoJson = DrawingGeoJsonExporter.buildGeoJson(
                drawings = listOf(lineDrawing()),
                metadata = metadata().copy(canvasNotes = "creek near fence"),
                scope = ExportScope.EntireCanvas,
            ),
            fileDisplayName = "with-notes.geojson",
        )
        val withoutNotes = DrawingGeoJsonImporter.parseGeoJson(
            geoJson = DrawingGeoJsonExporter.buildGeoJson(
                drawings = listOf(lineDrawing()),
                metadata = metadata().copy(canvasNotes = null),
                scope = ExportScope.EntireCanvas,
            ),
            fileDisplayName = "without-notes.geojson",
        )

        assertEquals("creek near fence", withNotes.canvasNotes)
        assertEquals("", withoutNotes.canvasNotes)
    }

    @Test
    fun parseGeoJson_exposesImportedCanvasInfoWithTitleAndNotes() {
        val payload = DrawingGeoJsonImporter.parseGeoJson(
            geoJson = DrawingGeoJsonExporter.buildGeoJson(
                drawings = listOf(lineDrawing()),
                metadata = metadata().copy(
                    canvasName = "Imported survey",
                    canvasNotes = "north gate and creek",
                ),
                scope = ExportScope.EntireCanvas,
            ),
            fileDisplayName = "imported.geojson",
        )

        assertEquals(CanvasInfo("Imported survey", "north gate and creek"), payload.info)
    }

    @Test
    fun parseGeoJson_usesTopLevelRegionIdForRouting() {
        val payload = DrawingGeoJsonImporter.parseGeoJson(
            geoJson = DrawingGeoJsonExporter.buildGeoJson(
                drawings = listOf(lineDrawing()),
                metadata = metadata().copy(regionId = "file-region"),
                scope = ExportScope.EntireCanvas,
            ),
            fileDisplayName = "fallback.geojson",
        )

        assertEquals("file-region", payload.regionId)
    }

    private fun exportedLineFeature(): JSONObject = JSONObject(
        DrawingGeoJsonExporter.buildGeoJson(
            drawings = listOf(lineDrawing()),
            metadata = metadata(),
            scope = ExportScope.EntireCanvas,
        ),
    ).getJSONArray("features").getJSONObject(0)

    private fun lineStringFeature(
        id: String,
        mode: String? = null,
    ): JSONObject = JSONObject().apply {
        put("type", "Feature")
        put("id", id)
        put(
            "geometry",
            JSONObject().apply {
                put("type", "LineString")
                put("coordinates",
                    JSONArray().put(JSONArray().put(145.0).put(-37.0))
                        .put(JSONArray().put(145.1).put(-37.1))
                )
            },
        )
        put(
            "properties",
            JSONObject().apply {
                mode?.let { put("mode", it) }
            },
        )
    }

    private fun featureCollection(
        metadata: JSONObject = JSONObject().put("regionId", "region-42"),
        features: JSONArray,
    ): JSONObject = JSONObject().apply {
        put("type", "FeatureCollection")
        put("metadata", metadata)
        put("features", features)
    }

    private fun assertImportFailure(
        geoJson: String,
        expectedMessage: String,
    ) {
        try {
            DrawingGeoJsonImporter.parseGeoJson(
                geoJson = geoJson,
                fileDisplayName = "invalid.geojson",
            )
            fail("Expected GeoJsonImportException")
        } catch (error: GeoJsonImportException) {
            assertEquals(expectedMessage, error.message)
        }
    }

    private fun metadata() = ExportableCanvasMetadata(
        regionId = "region-42",
        canvasName = "Survey notes",
        canvasId = "canvas-7",
        exportedAt = "2026-04-22T12:00:00Z",
    )

    private fun lineDrawing() = MapDrawing(
        id = "1",
        featureType = DrawingFeatureType.LINE,
        geometry = PointListGeometry(
            points = listOf(
                GeoPoint(latitude = -37.1234, longitude = 144.9876),
                GeoPoint(latitude = -37.2234, longitude = 145.0876),
            ),
        ),
        color = DrawingColor.Red,
    )

    private fun lineDrawingWithInfo() = lineDrawing().withInfo(
        title = "Fence line",
        notes = "Follow creek edge",
    )

    private fun poiDrawing() = MapDrawing(
        id = "5",
        featureType = DrawingFeatureType.POI,
        geometry = SinglePointGeometry(
            point = GeoPoint(latitude = -37.6543, longitude = 145.4321),
        ),
        color = DrawingColor.Green,
    )

    private fun poiDrawingWithInfo() = poiDrawing().withInfo(
        title = "Water tank",
        notes = "South corner access",
    )

    private fun polygonDrawing() = MapDrawing(
        id = "2",
        featureType = DrawingFeatureType.POLYGON,
        geometry = PointListGeometry(
            points = listOf(
                GeoPoint(latitude = -37.0, longitude = 145.0),
                GeoPoint(latitude = -37.1, longitude = 145.2),
                GeoPoint(latitude = -37.2, longitude = 145.1),
            ),
        ),
        color = DrawingColor.Green,
    )

    private fun polygonDrawingWithInfo() = polygonDrawing().withInfo(
        title = "Lookout loop",
        notes = "Steep drop on east side",
    )

    private fun rectangleDrawing() = MapDrawing(
        id = "3",
        featureType = DrawingFeatureType.RECTANGLE,
        geometry = RectangleGeometry(
            center = GeoPoint(latitude = -37.8, longitude = 145.3),
            halfWidthMeters = 120.0,
            halfHeightMeters = 60.0,
            rotationDegrees = 18.0,
        ),
        color = DrawingColor.Blue,
    )

    private fun rectangleDrawingWithInfo() = rectangleDrawing().withInfo(
        title = "Camp area",
        notes = "Flat ground near creek",
    )

    private fun ellipseDrawing() = MapDrawing(
        id = "4",
        featureType = DrawingFeatureType.ELLIPSE,
        geometry = EllipseGeometry(
            center = GeoPoint(latitude = -37.9, longitude = 145.4),
            radiusXMeters = 180.0,
            radiusYMeters = 90.0,
            rotationDegrees = 32.0,
        ),
        color = DrawingColor.Yellow,
    )

    private fun ellipseDrawingWithInfo() = ellipseDrawing().withInfo(
        title = "Oval clearing",
        notes = "Good landing zone",
    )
}
