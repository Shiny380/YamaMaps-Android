package com.dmcdev.yama.draw

import com.dmcdev.yama.record.RouteGpxRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Files
import java.time.LocalDate

class DrawingGpxExporterTest {
    @Test
    fun canExportSelectedDrawingAsGpx_returnsTrueForSelectedLine() {
        assertTrue(
            DrawingGpxExporter.canExportSelectedDrawingAsGpx(
                drawings = listOf(lineDrawing()),
                scope = ExportScope.SelectedDrawing,
                selectedDrawingId = "1",
            ),
        )
    }

    @Test
    fun canExportSelectedDrawingAsGpx_returnsTrueForSelectedPolygon() {
        assertTrue(
            DrawingGpxExporter.canExportSelectedDrawingAsGpx(
                drawings = listOf(polygonDrawing()),
                scope = ExportScope.SelectedDrawing,
                selectedDrawingId = "2",
            ),
        )
    }

    @Test
    fun canExportSelectedDrawingAsGpx_returnsFalseForEntireCanvasAndUnsupportedShape() {
        assertFalse(
            DrawingGpxExporter.canExportSelectedDrawingAsGpx(
                drawings = listOf(lineDrawing()),
                scope = ExportScope.EntireCanvas,
                selectedDrawingId = "1",
            ),
        )
        assertFalse(
            DrawingGpxExporter.canExportSelectedDrawingAsGpx(
                drawings = listOf(rectangleDrawing()),
                scope = ExportScope.SelectedDrawing,
                selectedDrawingId = "3",
            ),
        )
    }

    @Test
    fun buildRoute_preservesLinePointOrder() {
        val route = DrawingGpxExporter.buildRoute(
            drawings = listOf(lineDrawing()),
            metadata = metadata(),
            scope = ExportScope.SelectedDrawing,
            selectedDrawingId = "1",
            routeName = "ridge-line",
            exportedAtEpochMillis = 1_700_000_000_000L,
        )

        assertEquals(2, route.points.size)
        assertEquals(-37.1234, route.points[0].latitude, 0.0)
        assertEquals(144.9876, route.points[0].longitude, 0.0)
        assertEquals(-37.2234, route.points[1].latitude, 0.0)
        assertEquals(145.0876, route.points[1].longitude, 0.0)
        assertEquals("drawing_export", route.regionMetadata?.source)
    }

    @Test
    fun buildRoute_closesPolygonRing() {
        val route = DrawingGpxExporter.buildRoute(
            drawings = listOf(polygonDrawing()),
            metadata = metadata(),
            scope = ExportScope.SelectedDrawing,
            selectedDrawingId = "2",
            routeName = "survey-area",
            exportedAtEpochMillis = 1_700_000_000_000L,
        )

        assertEquals(4, route.points.size)
        assertEquals(route.points.first().latitude, route.points.last().latitude, 0.0)
        assertEquals(route.points.first().longitude, route.points.last().longitude, 0.0)
    }

    @Test
    fun serializeRoute_reusesRouteGpxWriterForDrawingExport() {
        val repository =
            RouteGpxRepository(Files.createTempDirectory("drawing-gpx-export").toFile())
        val route = DrawingGpxExporter.buildRoute(
            drawings = listOf(polygonDrawing()),
            metadata = metadata(),
            scope = ExportScope.SelectedDrawing,
            selectedDrawingId = "2",
            routeName = "survey-area",
            exportedAtEpochMillis = 1_700_000_000_000L,
        )

        val gpx = repository.serializeRoute(route)

        assertTrue(gpx.contains("<gpx"))
        assertTrue(gpx.contains("<trk>"))
        assertTrue(gpx.contains("<name>survey-area</name>"))
        assertTrue(gpx.contains("drawing_export"))
        assertEquals(4, "<trkpt ".toRegex().findAll(gpx).count())
    }

    @Test
    fun buildDrawingExportFileName_and_normalizeDrawingExportFileName_useSelectedFormat() {
        val fileName = buildDrawingExportFileName(
            regionId = "region 42",
            canvasName = "Survey notes",
            selectedDrawingId = "12",
            scope = ExportScope.SelectedDrawing,
            format = DrawingExportFormat.Gpx,
            exportDate = LocalDate.of(2026, 4, 22),
        )

        assertEquals(
            "region-42_Survey-notes_drawing-12_2026-04-22.gpx",
            fileName,
        )
        assertEquals(
            "field-export.gpx",
            normalizeDrawingExportFileName("field-export.geojson", DrawingExportFormat.Gpx),
        )
        assertEquals(
            "field-export",
            stripDrawingExportFileExtension(" field-export.gpx "),
        )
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
    )

    private fun polygonDrawing() = MapDrawing(
        id = "2",
        featureType = DrawingFeatureType.POLYGON,
        geometry = PointListGeometry(
            points = listOf(
                GeoPoint(latitude = -37.1234, longitude = 144.9876),
                GeoPoint(latitude = -37.2234, longitude = 145.0876),
                GeoPoint(latitude = -37.3234, longitude = 145.1876),
            ),
        ),
    )

    private fun rectangleDrawing() = MapDrawing(
        id = "3",
        featureType = DrawingFeatureType.RECTANGLE,
        geometry = RectangleGeometry(
            center = GeoPoint(latitude = -37.5, longitude = 145.2),
            halfWidthMeters = 120.0,
            halfHeightMeters = 60.0,
            rotationDegrees = 18.0,
        ),
    )
}
