package com.example.mapapp.record

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import java.nio.file.Files
import java.time.Instant

class RouteGpxRepositoryTest {
    @Test
    fun gpxWriterEmitsSingleTrackSingleSegmentWithMetadataAndExtensions() {
        val workingDir = Files.createTempDirectory("route-gpx-test").toFile()
        val repository = RouteGpxRepository(workingDir)
        val route = RecordedRoute(
            name = "ridge_walk",
            exportedAtEpochMillis = 1_710_000_000_000L,
            recordedDurationMillis = 90_000L,
            regionMetadata = RecordingRegionMetadata(
                regionId = "region-42",
                regionName = "Ridge",
                regionSlug = "ridge",
                source = "online",
            ),
            points = listOf(
                RecordedTrackPoint(
                    latitude = -36.0,
                    longitude = 148.0,
                    timeEpochMillis = 1_710_000_000_000L,
                    elevationMeters = 1500.0,
                    speedMetersPerSecond = 1.5,
                    horizontalAccuracyMeters = 4.0,
                ),
                RecordedTrackPoint(
                    latitude = -36.0005,
                    longitude = 148.0005,
                    timeEpochMillis = 1_710_000_030_000L,
                    elevationMeters = 1502.0,
                    bearingDegrees = 180.0,
                ),
            ),
        )

        val savedFile = repository.saveRoute(route, "ridge_walk")
        val parsed = repository.readRouteFile(savedFile.toPath())

        assertEquals("MapApp", parsed.gpx.creator)
        assertEquals(1, parsed.gpx.tracks().count())
        assertEquals(1, parsed.gpx.getTracks().single().getSegments().size)
        assertEquals(2, parsed.gpx.getTracks().single().getSegments().single().getPoints().size)
        assertEquals("ridge_walk", parsed.metadataExtension("name"))
        assertEquals("region-42", parsed.metadataExtension("id"))
        assertEquals("online", parsed.metadataExtension("source"))
        assertNotNull(parsed.pointExtension(0, "horizontalAccuracyMeters"))
        assertNotNull(parsed.pointExtension(1, "bearingDegrees"))
        assertTrue(savedFile.exists())
    }

    @Test
    fun metadataExtensionsIncludeRouteNameAndRegionMetadata() {
        val repository = RouteGpxRepository(Files.createTempDirectory("route-gpx-metadata-test").toFile())
        val route = RecordedRoute(
            name = "ridge_walk",
            exportedAtEpochMillis = 1_710_000_000_000L,
            recordedDurationMillis = 90_000L,
            regionMetadata = RecordingRegionMetadata(
                regionId = "region-42",
                regionName = "Ridge",
                regionSlug = "ridge",
                source = "online",
                mapOpenKey = "online:region-42",
                bounds = RegionBoundsSnapshot(
                    north = -35.0,
                    east = 149.0,
                    south = -36.0,
                    west = 148.0,
                ),
            ),
            points = listOf(
                RecordedTrackPoint(
                    latitude = -36.0,
                    longitude = 148.0,
                    timeEpochMillis = 1_710_000_000_000L,
                ),
            ),
        )

        val document = repository.buildGpxDocument(route)
        val metadataElement = document.getElementsByTagName("metadata").item(0) as Element
        val metadataXml = metadataElement.textContent

        assertTrue(metadataXml.contains("ridge_walk"))
        assertTrue(metadataXml.contains("region-42"))
        assertTrue(metadataXml.contains("online:region-42"))
        assertTrue(metadataXml.contains("90000"))
    }

    @Test
    fun defaultAndNormalizedFileNamesAreDeterministic() {
        val repository = RouteGpxRepository(Files.createTempDirectory("route-gpx-name-test").toFile())

        assertEquals(
            "20240309_160000_snowy_mountains.gpx",
            repository.buildDefaultFileName(
                exportedAtEpochMillis = Instant.parse("2024-03-09T16:00:00Z").toEpochMilli(),
                regionSlug = "Snowy Mountains",
            ),
        )
        assertEquals("route.gpx", repository.sanitizeRouteFileName("   "))
        assertEquals("my_route_01.gpx", repository.sanitizeRouteFileName(" My Route 01!!.gpx "))
        assertFalse(repository.sanitizeRouteFileName("My Route 01!!.gpx").contains(" "))
    }

    @Test
    fun listSavedRecordingsReturnsOnlyRoutesForTheRequestedRegionNewestFirst() {
        val repository = RouteGpxRepository(Files.createTempDirectory("route-gpx-list-test").toFile())

        saveRoute(
            repository = repository,
            fileName = "older-region-one",
            routeName = "Older Region One",
            exportedAt = 1_700_000_000_000L,
            regionId = "region-1",
        )
        saveRoute(
            repository = repository,
            fileName = "other-region",
            routeName = "Other Region",
            exportedAt = 1_800_000_000_000L,
            regionId = "region-2",
        )
        saveRoute(
            repository = repository,
            fileName = "newer-region-one",
            routeName = "Newer Region One",
            exportedAt = 1_900_000_000_000L,
            regionId = "region-1",
        )

        val recordings = repository.listSavedRecordings("region-1")

        assertEquals(listOf("Newer Region One", "Older Region One"), recordings.map(SavedRouteRecording::name))
        assertTrue(recordings.all { it.regionMetadata.regionId == "region-1" })
    }

    @Test
    fun listSavedRecordingsKeepsExactRegionMatchForCanonicalIds() {
        val repository = RouteGpxRepository(Files.createTempDirectory("route-gpx-canonical-test").toFile())
        saveRoute(
            repository = repository,
            fileName = "canonical-region",
            routeName = "Canonical Region",
            exportedAt = 1_900_000_000_000L,
            regionId = "kosciuszko",
        )

        assertEquals(
            listOf("Canonical Region"),
            repository.listSavedRecordings("kosciuszko").map(SavedRouteRecording::name),
        )
        assertTrue(repository.listSavedRecordings("download-1").isEmpty())
    }

    @Test
    fun deleteSavedRecordingRemovesOnlyTheSelectedRoute() {
        val repository = RouteGpxRepository(Files.createTempDirectory("route-gpx-delete-test").toFile())
        saveRoute(
            repository = repository,
            fileName = "keep-route",
            routeName = "Keep Route",
            exportedAt = 1_700_000_000_000L,
            regionId = "region-1",
        )
        saveRoute(
            repository = repository,
            fileName = "delete-route",
            routeName = "Delete Route",
            exportedAt = 1_800_000_000_000L,
            regionId = "region-1",
        )

        val recordings = repository.listSavedRecordings("region-1")
        val recordingToDelete = recordings.first { it.name == "Delete Route" }

        assertTrue(repository.deleteSavedRecording(recordingToDelete))

        val remainingRecordings = repository.listSavedRecordings("region-1")
        assertEquals(listOf("Keep Route"), remainingRecordings.map(SavedRouteRecording::name))
    }

    @Test
    fun listSavedRecordingsSkipsMalformedFilesWithoutFailing() {
        val workingDir = Files.createTempDirectory("route-gpx-malformed-test").toFile()
        val repository = RouteGpxRepository(workingDir)
        saveRoute(
            repository = repository,
            fileName = "valid-route",
            routeName = "Valid Route",
            exportedAt = 1_700_000_000_000L,
            regionId = "region-1",
        )
        File(repository.routesDirectory(), "broken.gpx").writeText("<gpx><broken>")

        val recordings = repository.listSavedRecordings("region-1")

        assertEquals(listOf("Valid Route"), recordings.map(SavedRouteRecording::name))
    }

    @Test
    fun loadSavedRouteReturnsRecordedPointsAndMetadata() {
        val repository = RouteGpxRepository(Files.createTempDirectory("route-gpx-load-test").toFile())
        val savedFile = repository.saveRoute(
            route = RecordedRoute(
                name = "Loaded Route",
                exportedAtEpochMillis = 1_710_000_000_000L,
                recordedDurationMillis = 120_000L,
                regionMetadata = RecordingRegionMetadata(
                    regionId = "region-1",
                    regionName = "Region 1",
                    regionSlug = "region-1",
                    source = "online",
                ),
                points = listOf(
                    RecordedTrackPoint(
                        latitude = -36.0,
                        longitude = 148.0,
                        timeEpochMillis = 1_710_000_000_000L,
                        elevationMeters = 1500.0,
                    ),
                    RecordedTrackPoint(
                        latitude = -36.0005,
                        longitude = 148.0005,
                        timeEpochMillis = 1_710_000_030_000L,
                    ),
                ),
            ),
            requestedFileName = "loaded-route",
        )
        val savedRecording = repository.listSavedRecordings("region-1").single()

        val loadedRoute = repository.loadSavedRoute(savedRecording)

        assertNotNull(loadedRoute)
        val firstPoint = loadedRoute!!.points.first()
        assertEquals(savedFile.absolutePath, savedRecording.backingFile.absolutePath)
        assertEquals("Loaded Route", loadedRoute.name)
        assertEquals(120_000L, loadedRoute.recordedDurationMillis)
        assertEquals(2, loadedRoute.points.size)
        assertEquals(-36.0, firstPoint.latitude, 0.0)
        assertEquals(1500.0, firstPoint.elevationMeters ?: 0.0, 0.0)
    }

    @Test
    fun loadSavedRouteReturnsNullForMalformedFile() {
        val repository = RouteGpxRepository(Files.createTempDirectory("route-gpx-load-bad-test").toFile())
        val malformedFile = File(repository.routesDirectory(), "broken.gpx").apply {
            writeText("<gpx><broken>")
        }

        val loadedRoute = repository.loadSavedRoute(
            SavedRouteRecording(
                id = malformedFile.absolutePath,
                name = "Broken Route",
                savedAtEpochMs = 0L,
                updatedAtEpochMs = 0L,
                backingFile = malformedFile,
                regionMetadata = RecordingRegionMetadata(
                    regionId = "region-1",
                    regionName = "Region 1",
                    regionSlug = "region-1",
                    source = "online",
                ),
            )
        )

        assertEquals(null, loadedRoute)
    }

    private fun saveRoute(
        repository: RouteGpxRepository,
        fileName: String,
        routeName: String,
        exportedAt: Long,
        regionId: String,
    ): File {
        val file = repository.saveRoute(
            route = RecordedRoute(
                name = routeName,
                exportedAtEpochMillis = exportedAt,
                recordedDurationMillis = 60_000L,
                regionMetadata = RecordingRegionMetadata(
                    regionId = regionId,
                    regionName = "Region $regionId",
                    regionSlug = regionId,
                    source = "online",
                ),
                points = listOf(
                    RecordedTrackPoint(
                        latitude = -36.0,
                        longitude = 148.0,
                        timeEpochMillis = exportedAt,
                    ),
                ),
            ),
            requestedFileName = fileName,
        )
        file.setLastModified(exportedAt)
        return file
    }
}
