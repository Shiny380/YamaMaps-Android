package com.dmcdev.yama.draw

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class DrawingGeoJsonExporterTest {
    @Test
    fun buildGeoJson_exportsLineAsLineString() {
        val geoJson = DrawingGeoJsonExporter.buildGeoJson(
            drawings = listOf(lineDrawing()),
            metadata = metadata(),
            scope = ExportScope.EntireCanvas,
        )

        val geometry = singleFeature(geoJson).getJSONObject("geometry")

        assertEquals("LineString", geometry.getString("type"))
        assertEquals(2, geometry.getJSONArray("coordinates").length())
    }

    @Test
    fun buildGeoJson_exportsPoiAsPoint() {
        val geoJson = DrawingGeoJsonExporter.buildGeoJson(
            drawings = listOf(poiDrawing()),
            metadata = metadata(),
            scope = ExportScope.EntireCanvas,
        )

        val feature = singleFeature(geoJson)
        val geometry = feature.getJSONObject("geometry")
        val properties = feature.getJSONObject("properties")

        assertEquals("Point", geometry.getString("type"))
        assertEquals(145.4321, geometry.getJSONArray("coordinates").getDouble(0), 0.0)
        assertEquals(-37.6543, geometry.getJSONArray("coordinates").getDouble(1), 0.0)
        assertEquals(DrawMode.POI.name, properties.getString("mode"))
        assertEquals("#34C759", properties.getString("colorHex"))
    }

    @Test
    fun buildGeoJson_exportsPolygonAsClosedPolygon() {
        val geoJson = DrawingGeoJsonExporter.buildGeoJson(
            drawings = listOf(polygonDrawing()),
            metadata = metadata(),
            scope = ExportScope.EntireCanvas,
        )

        val ring = polygonRing(singleFeature(geoJson))

        assertEquals(4, ring.length())
        assertJsonArraysEqual(ring.getJSONArray(0), ring.getJSONArray(ring.length() - 1))
    }

    @Test
    fun buildGeoJson_exportsRectanglePolygonWithRectangleMetadata() {
        val geoJson = DrawingGeoJsonExporter.buildGeoJson(
            drawings = listOf(rectangleDrawing()),
            metadata = metadata(),
            scope = ExportScope.EntireCanvas,
        )

        val feature = singleFeature(geoJson)
        val geometry = feature.getJSONObject("geometry")
        val properties = feature.getJSONObject("properties")

        assertEquals("Polygon", geometry.getString("type"))
        assertTrue(properties.has("center"))
        assertEquals(120.0, properties.getDouble("halfWidthMeters"), 0.0)
        assertEquals(60.0, properties.getDouble("halfHeightMeters"), 0.0)
        assertEquals(18.0, properties.getDouble("rotationDegrees"), 0.0)
    }

    @Test
    fun buildGeoJson_exportsEllipsePolygonWithEllipseMetadata() {
        val geoJson = DrawingGeoJsonExporter.buildGeoJson(
            drawings = listOf(ellipseDrawing()),
            metadata = metadata(),
            scope = ExportScope.EntireCanvas,
        )

        val feature = singleFeature(geoJson)
        val geometry = feature.getJSONObject("geometry")
        val properties = feature.getJSONObject("properties")

        assertEquals("Polygon", geometry.getString("type"))
        assertTrue(properties.has("center"))
        assertEquals(180.0, properties.getDouble("radiusXMeters"), 0.0)
        assertEquals(90.0, properties.getDouble("radiusYMeters"), 0.0)
        assertEquals(32.0, properties.getDouble("rotationDegrees"), 0.0)
    }

    @Test
    fun buildGeoJson_selectedDrawingScopeExportsExactlyOneFeature() {
        val geoJson = DrawingGeoJsonExporter.buildGeoJson(
            drawings = listOf(lineDrawing(), polygonDrawingWithInfo()),
            metadata = metadata(),
            scope = ExportScope.SelectedDrawing,
            selectedDrawingId = 2L,
        )

        val featureCollection = JSONObject(geoJson)
        val properties = featureCollection
            .getJSONArray("features")
            .getJSONObject(0)
            .getJSONObject("properties")

        assertEquals(1, featureCollection.getJSONArray("features").length())
        assertEquals(2L, properties.getLong("drawingId"))
        assertEquals("Lookout loop", properties.getString("name"))
        assertEquals("Steep drop on east side", properties.getString("notes"))
    }

    @Test
    fun buildGeoJson_entireCanvasScopeExportsAllFeatures() {
        val geoJson = DrawingGeoJsonExporter.buildGeoJson(
            drawings = listOf(lineDrawing(), polygonDrawing(), rectangleDrawing()),
            metadata = metadata(),
            scope = ExportScope.EntireCanvas,
        )

        val featureCollection = JSONObject(geoJson)

        assertEquals(3, featureCollection.getJSONArray("features").length())
        assertEquals(
            "entire_canvas",
            featureCollection.getJSONObject("metadata").getString("scope"),
        )
    }

    @Test
    fun buildGeoJson_usesLongitudeLatitudeCoordinateOrder() {
        val geoJson = DrawingGeoJsonExporter.buildGeoJson(
            drawings = listOf(lineDrawing()),
            metadata = metadata(),
            scope = ExportScope.EntireCanvas,
        )

        val firstCoordinate = singleFeature(geoJson)
            .getJSONObject("geometry")
            .getJSONArray("coordinates")
            .getJSONArray(0)

        assertEquals(144.9876, firstCoordinate.getDouble(0), 0.0)
        assertEquals(-37.1234, firstCoordinate.getDouble(1), 0.0)
    }

    @Test
    fun buildGeoJson_includesColorMeasurementsAndCanvasLinkageProperties() {
        val geoJson = DrawingGeoJsonExporter.buildGeoJson(
            drawings = listOf(lineDrawingWithInfo()),
            metadata = metadata(),
            scope = ExportScope.EntireCanvas,
        )

        val featureCollection = JSONObject(geoJson)
        val properties = singleFeature(geoJson).getJSONObject("properties")
        val measurements = properties.getJSONObject("measurements")

        assertEquals("Red", properties.getString("colorLabel"))
        assertEquals("#FF3B30", properties.getString("colorHex"))
        assertEquals("Fence line", properties.getString("name"))
        assertEquals("Follow creek edge", properties.getString("notes"))
        assertTrue(measurements.has("lineDistanceMeters"))
        assertEquals("canvas-7", properties.getString("canvasId"))
        assertEquals("Survey notes", properties.getString("canvasName"))
        assertFalse(properties.has("regionId"))
        assertEquals("region-42", featureCollection.getJSONObject("metadata").getString("regionId"))
        assertEquals(
            "creek by fence",
            featureCollection.getJSONObject("metadata").getString("notes")
        )
    }

    @Test
    fun buildGeoJson_omitsUnselectedFeaturesForSelectedScope() {
        val geoJson = DrawingGeoJsonExporter.buildGeoJson(
            drawings = listOf(lineDrawingWithInfo(), polygonDrawingWithInfo()),
            metadata = metadata(),
            scope = ExportScope.SelectedDrawing,
            selectedDrawingId = 1L,
        )

        val features = JSONObject(geoJson).getJSONArray("features")

        assertEquals(1, features.length())
        assertFalse(
            features.getJSONObject(0)
                .getJSONObject("properties")
                .getLong("drawingId") == 2L,
        )
    }

    @Test
    fun buildGeoJson_omitsBlankDrawingMetadataProperties() {
        val geoJson = DrawingGeoJsonExporter.buildGeoJson(
            drawings = listOf(lineDrawing()),
            metadata = metadata(),
            scope = ExportScope.EntireCanvas,
        )

        val properties = singleFeature(geoJson).getJSONObject("properties")

        assertFalse(properties.has("name"))
        assertFalse(properties.has("notes"))
    }

    @Test
    fun buildGeoJsonExportFileName_usesRegionCanvasDateAndSelectedDrawingSuffix() {
        val fileName = buildGeoJsonExportFileName(
            regionId = "region 42",
            canvasName = "Survey notes",
            selectedDrawingId = 12L,
            scope = ExportScope.SelectedDrawing,
            exportDate = LocalDate.of(2026, 4, 22),
        )

        assertEquals(
            "region-42_Survey-notes_drawing-12_2026-04-22.geojson",
            fileName,
        )
    }

    @Test
    fun normalizeGeoJsonFileName_appendsExtensionWhenMissing() {
        assertEquals(
            "field-export.geojson",
            normalizeGeoJsonFileName("field-export"),
        )
    }

    @Test
    fun stripGeoJsonFileExtension_removesExtensionWhenPresent() {
        assertEquals(
            "field-export",
            stripGeoJsonFileExtension(" field-export.geojson "),
        )
    }

    private fun metadata() = ExportableCanvasMetadata(
        regionId = "region-42",
        canvasName = "Survey notes",
        canvasNotes = "creek by fence",
        canvasId = "canvas-7",
        exportedAt = "2026-04-22T12:00:00Z",
    )

    private fun lineDrawing() = MapDrawing(
        id = 1L,
        mode = DrawMode.LINE,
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
        id = 5L,
        mode = DrawMode.POI,
        geometry = SinglePointGeometry(
            point = GeoPoint(latitude = -37.6543, longitude = 145.4321),
        ),
        color = DrawingColor.Green,
    )

    private fun polygonDrawing() = MapDrawing(
        id = 2L,
        mode = DrawMode.POLYGON,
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
        id = 3L,
        mode = DrawMode.RECTANGLE,
        geometry = RectangleGeometry(
            center = GeoPoint(latitude = -37.8, longitude = 145.3),
            halfWidthMeters = 120.0,
            halfHeightMeters = 60.0,
            rotationDegrees = 18.0,
        ),
        color = DrawingColor.Blue,
    )

    private fun ellipseDrawing() = MapDrawing(
        id = 4L,
        mode = DrawMode.ELLIPSE,
        geometry = EllipseGeometry(
            center = GeoPoint(latitude = -37.9, longitude = 145.4),
            radiusXMeters = 180.0,
            radiusYMeters = 90.0,
            rotationDegrees = 32.0,
        ),
        color = DrawingColor.Yellow,
    )

    private fun singleFeature(geoJson: String): JSONObject = JSONObject(geoJson)
        .getJSONArray("features")
        .getJSONObject(0)

    private fun polygonRing(feature: JSONObject): JSONArray = feature
        .getJSONObject("geometry")
        .getJSONArray("coordinates")
        .getJSONArray(0)

    private fun assertJsonArraysEqual(expected: JSONArray, actual: JSONArray) {
        assertEquals(expected.length(), actual.length())
        for (index in 0 until expected.length()) {
            assertEquals(expected.getDouble(index), actual.getDouble(index), 0.0)
        }
    }
}
