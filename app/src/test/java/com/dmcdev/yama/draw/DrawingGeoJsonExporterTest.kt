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
        assertEquals(DrawingFeatureType.POI.name, properties.getString("mode"))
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
        val shapeParams = feature.getJSONObject("properties").getJSONObject("shapeParams")

        assertEquals("Polygon", geometry.getString("type"))
        assertEquals(120.0, shapeParams.getDouble("halfWidthMeters"), 0.0)
        assertEquals(60.0, shapeParams.getDouble("halfHeightMeters"), 0.0)
        assertEquals(18.0, shapeParams.getDouble("rotationDegrees"), 0.0)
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
        val shapeParams = feature.getJSONObject("properties").getJSONObject("shapeParams")

        assertEquals("Polygon", geometry.getString("type"))
        assertEquals(180.0, shapeParams.getDouble("radiusXMeters"), 0.0)
        assertEquals(90.0, shapeParams.getDouble("radiusYMeters"), 0.0)
        assertEquals(32.0, shapeParams.getDouble("rotationDegrees"), 0.0)
    }

    @Test
    fun buildGeoJson_selectedDrawingScopeExportsExactlyOneFeature() {
        val geoJson = DrawingGeoJsonExporter.buildGeoJson(
            drawings = listOf(lineDrawing(), polygonDrawingWithInfo()),
            metadata = metadata(),
            scope = ExportScope.SelectedDrawing,
            selectedDrawingId = "2",
        )

        val featureCollection = JSONObject(geoJson)
        val feature = featureCollection
            .getJSONArray("features")
            .getJSONObject(0)
        val properties = feature.getJSONObject("properties")

        assertEquals(1, featureCollection.getJSONArray("features").length())
        assertEquals("2", feature.getString("id"))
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
    fun buildGeoJson_includesColorMeasurementsAndTopLevelCanvasMetadata() {
        val geoJson = DrawingGeoJsonExporter.buildGeoJson(
            drawings = listOf(lineDrawingWithInfo()),
            metadata = metadata(),
            scope = ExportScope.EntireCanvas,
        )

        val featureCollection = JSONObject(geoJson)
        val properties = singleFeature(geoJson).getJSONObject("properties")
        val measurements = properties.getJSONObject("measurements")

        assertEquals("#FF3B30", properties.getString("colorHex"))
        assertEquals("Fence line", properties.getString("name"))
        assertEquals("Follow creek edge", properties.getString("notes"))
        assertTrue(measurements.has("lineDistanceMeters"))
        assertFalse(properties.has("colorLabel"))
        assertFalse(properties.has("canvasId"))
        assertFalse(properties.has("canvasName"))
        assertFalse(properties.has("regionId"))
        assertEquals("region-42", featureCollection.getJSONObject("metadata").getString("regionId"))
        assertEquals(
            "Survey notes",
            featureCollection.getJSONObject("metadata").getString("canvasName")
        )
        assertEquals("canvas-7", featureCollection.getJSONObject("metadata").getString("canvasId"))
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
            selectedDrawingId = "1",
        )

        val features = JSONObject(geoJson).getJSONArray("features")

        assertEquals(1, features.length())
        assertEquals("1", features.getJSONObject(0).getString("id"))
    }

    @Test
    fun buildGeoJson_omitsBlankDrawingMetadataProperties() {
        val geoJson = DrawingGeoJsonExporter.buildGeoJson(
            drawings = listOf(lineDrawing()),
            metadata = metadata(),
            scope = ExportScope.EntireCanvas,
        )

        val feature = singleFeature(geoJson)
        val properties = feature.getJSONObject("properties")

        assertEquals("1", feature.getString("id"))
        assertFalse(properties.has("name"))
        assertFalse(properties.has("notes"))
    }

    @Test
    fun buildGeoJsonExportFileName_usesRegionCanvasDateAndSelectedDrawingSuffix() {
        val fileName = buildGeoJsonExportFileName(
            regionId = "region 42",
            canvasName = "Survey notes",
            selectedDrawingId = "12",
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
