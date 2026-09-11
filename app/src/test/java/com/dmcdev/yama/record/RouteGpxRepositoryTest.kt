package com.dmcdev.yama.record

import com.dmcdev.yama.offline.NavRegion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.maplibre.android.geometry.LatLngBounds
import org.w3c.dom.Element
import java.io.File
import java.nio.file.Files
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

class RouteGpxRepositoryTest {
    private val userId = "user-1"
    private val otherUserId = "user-2"

    @Test
    fun gpxWriterEmitsSingleTrackSingleSegmentWithMetadataAndExtensions() {
        val workingDir = Files.createTempDirectory("route-gpx-test").toFile()
        val repository = RouteGpxRepository(workingDir)
        val route = RecordedRoute(
            name = "ridge_walk",
            exportedAtEpochMillis = 1_710_000_000_000L,
            recordedDurationMillis = 90_000L,
            notes = "Steep climb near saddle",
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

        val savedFile = repository.saveRoute(userId, route, "ridge_walk")
        val parsed = repository.readRouteDocument(savedFile.toPath())
        val loadedRoute = repository.loadSavedRoute(
            repository.listSavedRecordings(userId, "region-42").single(),
        )

        assertEquals("ridge_walk", parsed.preferredRouteName())
        assertEquals("Steep climb near saddle", parsed.preferredRouteNotes())
        val loaded = requireNotNull(loadedRoute)
        assertEquals(1_710_000_000_000L, parsed.preferredRouteTimeEpochMillis(loaded.points))
        assertEquals("region-42", parsed.metadataExtension("id"))
        assertEquals("online", parsed.metadataExtension("source"))
        assertNotNull(parsed.pointExtension(0, "horizontalAccuracyMeters"))
        assertNotNull(parsed.pointExtension(1, "bearingDegrees"))
        assertEquals(2, loaded.points.size)
        assertEquals("Steep climb near saddle", loaded.notes)
        assertTrue(savedFile.exists())
    }

    @Test
    fun gpxWriter_roundTripsRawGpsTelemetryWhileWritingDerivedElevation() {
        val repository =
            RouteGpxRepository(Files.createTempDirectory("route-gpx-gps-elevation").toFile())
        val route = RecordedRoute(
            name = "ridge_walk",
            exportedAtEpochMillis = 1_710_000_000_000L,
            recordedDurationMillis = 60_000L,
            points = listOf(
                RecordedTrackPoint(
                    latitude = -36.0,
                    longitude = 148.0,
                    timeEpochMillis = 1_710_000_000_000L,
                    elevationMeters = 105.0,
                    rawGpsElevationMeters = 100.0,
                    elevationSource = RecordedElevationSource.GPS_FALLBACK,
                    verticalAccuracyMeters = 5.0,
                ),
            ),
        )

        val serialized = repository.serializeRoute(route)
        val document = repository.buildGpxDocument(route)
        val loaded = repository.loadSavedRoute(
            SavedRouteRecording(
                id = "test",
                name = route.name,
                savedAtEpochMs = route.exportedAtEpochMillis,
                updatedAtEpochMs = route.exportedAtEpochMillis,
                backingFile = repository.saveRoute(userId, route, "gps-elevation"),
                regionMetadata = RecordingRegionMetadata(null, null, null, "test"),
            ),
        )

        assertTrue(serialized.contains("<ele>105"))
        assertEquals(
            "100.0", (document.getElementsByTagName("trkpt").item(0) as Element)
                .getElementsByTagNameNS(
                    RouteGpxRepository.GPX_EXTENSIONS_NAMESPACE_VALUE,
                    "rawGpsElevationMeters"
                )
                .item(0)
                .textContent
        )
        val point = requireNotNull(loaded).points.single()
        assertEquals(100.0, point.rawGpsElevationMeters ?: 0.0, 0.0)
        assertEquals(RecordedElevationSource.GPS_FALLBACK, point.elevationSource)

        val rawOnlyGpx = repository.serializeRoute(
            route.copy(points = listOf(route.points.single().copy(elevationMeters = null)))
        )
        assertFalse(rawOnlyGpx.contains("<ele>"))
        assertTrue(rawOnlyGpx.contains("<yama:rawGpsElevationMeters>100.0"))
    }

    @Test
    fun gpxWriter_roundTripsBarometerTelemetryAndCalibration() {
        val repository =
            RouteGpxRepository(Files.createTempDirectory("route-gpx-barometer").toFile())
        val route = RecordedRoute(
            name = "ridge_walk",
            exportedAtEpochMillis = 1_710_000_000_000L,
            recordedDurationMillis = 60_000L,
            barometricCalibration = BarometricCalibration(
                source = BarometricCalibrationSource.DEM,
                absoluteBaselineMeters = 1_500.0,
                firstBarometerRelativeMeters = 12.0,
            ),
            points = listOf(
                RecordedTrackPoint(
                    latitude = -36.0,
                    longitude = 148.0,
                    timeEpochMillis = 1_710_000_000_000L,
                    elevationMeters = 1_503.0,
                    barometerRelativeAltitudeMeters = 15.0,
                    barometerFilteredRelativeAltitudeMeters = 14.5,
                    elevationSource = RecordedElevationSource.BAROMETER,
                ),
            ),
        )
        val file = repository.saveRoute(userId, route, "barometer")
        val loaded = requireNotNull(
            repository.loadSavedRoute(
                SavedRouteRecording(
                    id = file.absolutePath,
                    name = route.name,
                    savedAtEpochMs = route.exportedAtEpochMillis,
                    updatedAtEpochMs = route.exportedAtEpochMillis,
                    backingFile = file,
                    regionMetadata = RecordingRegionMetadata(null, null, null, "test"),
                )
            )
        )

        assertEquals(BarometricCalibrationSource.DEM, loaded.barometricCalibration?.source)
        assertEquals(15.0, loaded.points.single().barometerRelativeAltitudeMeters ?: 0.0, 0.0)
        assertEquals(
            14.5,
            loaded.points.single().barometerFilteredRelativeAltitudeMeters ?: 0.0,
            0.0,
        )
        assertEquals(RecordedElevationSource.BAROMETER, loaded.points.single().elevationSource)
    }

    @Test
    fun serializeRoute_writesStandardMetadataAndOnlySupportedYamaExtensions() {
        val repository =
            RouteGpxRepository(Files.createTempDirectory("route-gpx-metadata-test").toFile())
        val route = RecordedRoute(
            name = "ridge_walk",
            exportedAtEpochMillis = 1_710_000_999_999L,
            recordedDurationMillis = 90_000L,
            notes = "Camp here",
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
                    latitude = -36.2,
                    longitude = 148.1,
                    timeEpochMillis = 1_710_000_000_000L,
                ),
                RecordedTrackPoint(
                    latitude = -35.9,
                    longitude = 148.6,
                    timeEpochMillis = 1_710_000_030_000L,
                ),
            ),
        )

        val gpx = repository.serializeRoute(route)
        val document = repository.buildGpxDocument(route)
        val metadataElement = document.getElementsByTagName("metadata").item(0) as Element
        val boundsElement = metadataElement.getElementsByTagName("bounds").item(0) as? Element

        assertTrue(gpx.contains("<name>ridge_walk</name>"))
        assertTrue(gpx.contains("<time>2024-03-09T16:00:00Z</time>"))
        assertTrue(gpx.contains("<desc>Camp here</desc>"))
        assertNotNull(boundsElement)
        assertEquals("-36.2", boundsElement!!.getAttribute("minlat"))
        assertEquals("148.1", boundsElement.getAttribute("minlon"))
        assertEquals("-35.9", boundsElement.getAttribute("maxlat"))
        assertEquals("148.6", boundsElement.getAttribute("maxlon"))
        assertTrue(gpx.contains("<yama:id>region-42</yama:id>"))
        assertTrue(gpx.contains("<yama:mapOpenKey>online:region-42</yama:mapOpenKey>"))
        assertFalse(gpx.contains("<yama:name>ridge_walk</yama:name>"))
        assertFalse(gpx.contains("<yama:notes>"))
        assertFalse(gpx.contains("yama:exportedAt"))
        assertFalse(gpx.contains("recordedDurationMillis"))
        assertFalse(gpx.contains("<yama:bounds>"))
        assertEquals(1, "xmlns:yama=".toRegex().findAll(gpx).count())
    }

    @Test
    fun serializeRoute_omitsTrackDescWhenNotesBlank() {
        val repository =
            RouteGpxRepository(Files.createTempDirectory("route-gpx-blank-notes").toFile())
        val route = RecordedRoute(
            name = "ridge_walk",
            exportedAtEpochMillis = 1_710_000_999_999L,
            recordedDurationMillis = 90_000L,
            notes = "   ",
            regionMetadata = RecordingRegionMetadata(
                regionId = "region-42",
                regionName = "Ridge",
                regionSlug = "ridge",
                source = "online",
            ),
            points = listOf(
                RecordedTrackPoint(
                    latitude = -36.2,
                    longitude = 148.1,
                    timeEpochMillis = 1_710_000_000_000L,
                ),
            ),
        )

        val document = repository.buildGpxDocument(route)
        val trackElement = document.getElementsByTagName("trk").item(0) as Element

        assertEquals(0, trackElement.getElementsByTagName("desc").length)
    }

    @Test
    fun defaultAndNormalizedFileNamesAreDeterministic() {
        val repository =
            RouteGpxRepository(Files.createTempDirectory("route-gpx-name-test").toFile())

        val exportedAt = Instant.parse("2024-03-09T16:00:00Z").toEpochMilli()
        val localTimestamp = DateTimeFormatter.ofPattern("dd-MM-yyyy HH:mm").format(
            Instant.ofEpochMilli(exportedAt).atZone(ZoneId.systemDefault())
        )
        assertEquals(
            "$localTimestamp Snowy Mountains",
            repository.buildDefaultRouteTitle(
                exportedAtEpochMillis = exportedAt,
                regionName = "Snowy Mountains",
            ),
        )
        assertEquals(
            "$localTimestamp Region",
            repository.buildDefaultRouteTitle(
                exportedAtEpochMillis = exportedAt,
                regionName = null,
            ),
        )
        assertEquals(
            "snowy_mountains_recording",
            repository.buildFileName("Snowy Mountains Recording"),
        )
        assertEquals(
            "$localTimestamp Snowy Mountains",
            repository.resolveRouteTitle(
                requestedTitle = "   ",
                exportedAtEpochMillis = exportedAt,
                regionName = "Snowy Mountains",
            ),
        )
        assertEquals(
            "Morning Ride",
            repository.resolveRouteTitle(
                requestedTitle = " Morning Ride ",
                exportedAtEpochMillis = exportedAt,
                regionName = "Snowy Mountains",
            ),
        )
        assertEquals("route.gpx", repository.sanitizeRouteFileName("   "))
        assertEquals("my_route_01.gpx", repository.sanitizeRouteFileName(" My Route 01!!.gpx "))
        assertFalse(repository.sanitizeRouteFileName("My Route 01!!.gpx").contains(" "))
    }

    @Test
    fun listSavedRecordingsReturnsOnlyRoutesForTheRequestedRegionNewestFirst() {
        val repository =
            RouteGpxRepository(Files.createTempDirectory("route-gpx-list-test").toFile())

        saveRoute(
            repository = repository,
            userId = userId,
            fileName = "older-region-one",
            routeName = "Older Region One",
            exportedAt = 1_700_000_000_000L,
            regionId = "region-1",
        )
        saveRoute(
            repository = repository,
            userId = otherUserId,
            fileName = "other-region",
            routeName = "Other Region",
            exportedAt = 1_800_000_000_000L,
            regionId = "region-2",
        )
        saveRoute(
            repository = repository,
            userId = otherUserId,
            fileName = "other-user-region-one",
            routeName = "Other User Region One",
            exportedAt = 1_875_000_000_000L,
            regionId = "region-1",
        )
        saveRoute(
            repository = repository,
            userId = userId,
            fileName = "newer-region-one",
            routeName = "Newer Region One",
            exportedAt = 1_900_000_000_000L,
            regionId = "region-1",
        )
        saveLegacyRoute(
            repository = repository,
            fileName = "legacy-region-one",
            routeName = "Legacy Region One",
            exportedAt = 1_850_000_000_000L,
            regionId = "region-1",
        )

        val recordings = repository.listSavedRecordings(userId, "region-1")

        assertEquals(
            listOf("Newer Region One", "Legacy Region One", "Older Region One"),
            recordings.map(SavedRouteRecording::name)
        )
        assertTrue(recordings.all { it.regionMetadata.regionId == "region-1" })
    }

    @Test
    fun listSavedRecordings_withoutUserId_returnsLegacySharedRoutesOnly() {
        val repository =
            RouteGpxRepository(Files.createTempDirectory("route-gpx-legacy-only-test").toFile())
        saveRoute(
            repository = repository,
            userId = userId,
            fileName = "owned-route",
            routeName = "Owned Route",
            exportedAt = 1_900_000_000_000L,
            regionId = "region-1",
        )
        saveLegacyRoute(
            repository = repository,
            fileName = "legacy-route",
            routeName = "Legacy Route",
            exportedAt = 1_800_000_000_000L,
            regionId = "region-1",
        )

        val recordings = repository.listSavedRecordings(null, "region-1")

        assertEquals(listOf("Legacy Route"), recordings.map(SavedRouteRecording::name))
    }

    @Test
    fun listSavedRecordings_usesSummarySidecarWithoutParsingGpx() {
        val repository =
            RouteGpxRepository(Files.createTempDirectory("route-gpx-sidecar-list-test").toFile())
        val routeFile = saveRoute(
            repository = repository,
            userId = userId,
            fileName = "sidecar-route",
            routeName = "Sidecar Route",
            exportedAt = 1_900_000_000_000L,
            regionId = "region-1",
        )

        assertEquals(
            listOf("Sidecar Route"),
            repository.listSavedRecordings(userId, "region-1").map(SavedRouteRecording::name),
        )
        val sourceLastModified = routeFile.lastModified()
        routeFile.writeText("not valid GPX")
        assertTrue(routeFile.setLastModified(sourceLastModified))

        assertEquals(
            listOf("Sidecar Route"),
            repository.listSavedRecordings(userId, "region-1").map(SavedRouteRecording::name),
        )
    }

    @Test
    fun listSavedRecordings_upgradesLegacyGpxToSummarySidecar() {
        val repository =
            RouteGpxRepository(Files.createTempDirectory("route-gpx-sidecar-upgrade-test").toFile())
        val routeFile = saveLegacyRoute(
            repository = repository,
            fileName = "legacy-route",
            routeName = "Legacy Route",
            exportedAt = 1_900_000_000_000L,
            regionId = "region-1",
        )

        assertEquals(
            listOf("Legacy Route"),
            repository.listSavedRecordings(null, "region-1").map(SavedRouteRecording::name),
        )
        val sourceLastModified = routeFile.lastModified()
        routeFile.writeText("not valid GPX")
        assertTrue(routeFile.setLastModified(sourceLastModified))

        assertEquals(
            listOf("Legacy Route"),
            repository.listSavedRecordings(null, "region-1").map(SavedRouteRecording::name),
        )
    }

    @Test
    fun listAllSavedRecordingsForUser_returnsUserOwnedRoutesAcrossRegionsOnly() {
        val repository =
            RouteGpxRepository(Files.createTempDirectory("route-gpx-library-list-test").toFile())
        val olderOwned = saveRoute(
            repository = repository,
            userId = userId,
            fileName = "older-owned",
            routeName = "Older Owned",
            exportedAt = 1_700_000_000_000L,
            regionId = "region-1",
        )
        saveRoute(
            repository = repository,
            userId = userId,
            fileName = "newer-owned",
            routeName = "Newer Owned",
            exportedAt = 1_900_000_000_000L,
            regionId = "region-2",
        )
        saveRoute(
            repository = repository,
            userId = otherUserId,
            fileName = "other-user",
            routeName = "Other User",
            exportedAt = 1_950_000_000_000L,
            regionId = "region-3",
        )
        saveLegacyRoute(
            repository = repository,
            fileName = "legacy-shared",
            routeName = "Legacy Shared",
            exportedAt = 1_875_000_000_000L,
            regionId = "region-4",
        )
        File(olderOwned.parentFile, "broken.gpx").writeText("not gpx")

        val recordings = repository.listAllSavedRecordingsForUser(userId)

        assertEquals(
            listOf("Newer Owned", "Older Owned"),
            recordings.map(SavedRouteRecording::name)
        )
        assertEquals(
            listOf("region-2", "region-1"),
            recordings.map { it.regionMetadata.regionId },
        )
        assertTrue(recordings.all { it.backingFile.parentFile == olderOwned.parentFile })
    }

    @Test
    fun saveRoute_writesIntoUserScopedSubfolder() {
        val repository =
            RouteGpxRepository(Files.createTempDirectory("route-gpx-user-folder-test").toFile())

        val savedFile = repository.saveRoute(
            userId = userId,
            route = RecordedRoute(
                name = "Scoped Route",
                exportedAtEpochMillis = 1_900_000_000_000L,
                recordedDurationMillis = 60_000L,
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
                        timeEpochMillis = 1_900_000_000_000L,
                    ),
                ),
            ),
            requestedFileName = "scoped-route",
        )

        assertEquals(repository.routesDirectory(), savedFile.parentFile?.parentFile)
        assertFalse(savedFile.parentFile == repository.routesDirectory())
    }

    @Test
    fun listSavedRecordingsKeepsExactRegionMatchForCanonicalIds() {
        val repository =
            RouteGpxRepository(Files.createTempDirectory("route-gpx-canonical-test").toFile())
        saveRoute(
            repository = repository,
            userId = userId,
            fileName = "canonical-region",
            routeName = "Canonical Region",
            exportedAt = 1_900_000_000_000L,
            regionId = "kosciuszko",
        )

        assertEquals(
            listOf("Canonical Region"),
            repository.listSavedRecordings(userId, "kosciuszko").map(SavedRouteRecording::name),
        )
        assertTrue(repository.listSavedRecordings(userId, "download-1").isEmpty())
    }

    @Test
    fun recordingMutationsIncrementChangeToken() {
        val repository =
            RouteGpxRepository(Files.createTempDirectory("route-gpx-change-token-test").toFile())

        saveRoute(
            repository = repository,
            userId = userId,
            fileName = "change-token-route",
            routeName = "Change Token Route",
            exportedAt = 1_800_000_000_000L,
            regionId = "region-1",
        )
        assertEquals(1L, repository.changeToken.value)

        val recording = repository.listSavedRecordings(userId, "region-1").single()
        val renamedRecording = repository.updateSavedRecordingInfo(
            userId = userId,
            recording = recording,
            requestedName = "Renamed Change Token Route",
            requestedNotes = "",
        )
        assertEquals(2L, repository.changeToken.value)

        assertTrue(repository.deleteSavedRecording(userId, renamedRecording))
        assertEquals(3L, repository.changeToken.value)
    }

    @Test
    fun deleteSavedRecordingRemovesOnlyTheSelectedRoute() {
        val repository =
            RouteGpxRepository(Files.createTempDirectory("route-gpx-delete-test").toFile())
        saveRoute(
            repository = repository,
            userId = userId,
            fileName = "keep-route",
            routeName = "Keep Route",
            exportedAt = 1_700_000_000_000L,
            regionId = "region-1",
        )
        saveRoute(
            repository = repository,
            userId = userId,
            fileName = "delete-route",
            routeName = "Delete Route",
            exportedAt = 1_800_000_000_000L,
            regionId = "region-1",
        )

        val recordings = repository.listSavedRecordings(userId, "region-1")
        val recordingToDelete = recordings.first { it.name == "Delete Route" }

        assertTrue(repository.deleteSavedRecording(userId, recordingToDelete))

        val remainingRecordings = repository.listSavedRecordings(userId, "region-1")
        assertEquals(listOf("Keep Route"), remainingRecordings.map(SavedRouteRecording::name))
    }

    @Test
    fun updateSavedRecordingInfoRenamesFileAndRewritesStoredRouteInfo() {
        val repository =
            RouteGpxRepository(Files.createTempDirectory("route-gpx-rename-test").toFile())
        saveRoute(
            repository = repository,
            userId = userId,
            fileName = "old_route",
            routeName = "Old Route",
            exportedAt = 1_800_000_000_000L,
            regionId = "region-1",
            notes = "Old notes",
        )
        val originalRecording = repository.listSavedRecordings(userId, "region-1").single()

        val renamedRecording = repository.updateSavedRecordingInfo(
            userId = userId,
            recording = originalRecording,
            requestedName = " Scenic Route 01 ",
            requestedNotes = "Water near creek",
        )
        val reparsedRoute = repository.loadSavedRoute(renamedRecording)
        val renamedGpx = renamedRecording.backingFile.readText()

        assertEquals("scenic_route_01.gpx", renamedRecording.backingFile.name)
        assertEquals("Scenic Route 01", renamedRecording.name)
        assertEquals("Water near creek", renamedRecording.notes)
        assertFalse(originalRecording.backingFile.exists())
        assertTrue(renamedRecording.backingFile.exists())
        assertNotNull(reparsedRoute)
        assertEquals("Scenic Route 01", reparsedRoute!!.name)
        assertTrue(renamedGpx.contains("<name>Scenic Route 01</name>"))
        assertEquals("Water near creek", reparsedRoute.notes)
        assertTrue(renamedGpx.contains("<desc>Water near creek</desc>"))
        assertFalse(renamedGpx.contains("yama:exportedAt"))
        assertFalse(renamedGpx.contains("recordedDurationMillis"))
        assertFalse(renamedGpx.contains("<yama:bounds>"))
        assertEquals(
            listOf("Scenic Route 01"),
            repository.listSavedRecordings(userId, "region-1").map(SavedRouteRecording::name),
        )
    }

    @Test
    fun updateSavedRecordingInfo_rewritesMetadataAndAllTracksAndClearsBlankNotes() {
        val repository =
            RouteGpxRepository(Files.createTempDirectory("route-gpx-rewrite-all-tracks").toFile())
        val originalFile = File(repository.routesDirectory(), "multi_track.gpx").apply {
            writeText(
                """
                <gpx version="1.1" creator="test" xmlns="http://www.topografix.com/GPX/1/1"
                     xmlns:yama="${RouteGpxRepository.GPX_EXTENSIONS_NAMESPACE_VALUE}">
                  <metadata>
                    <name>Old Metadata Name</name>
                    <desc>Keep metadata summary</desc>
                    <time>2024-03-09T16:00:00Z</time>
                    <extensions>
                      <yama:route>
                        <yama:region>
                          <yama:id>region-1</yama:id>
                          <yama:name>Region 1</yama:name>
                          <yama:slug>region-1</yama:slug>
                          <yama:source>online</yama:source>
                        </yama:region>
                      </yama:route>
                    </extensions>
                  </metadata>
                  <trk>
                    <name>Old Track 1</name>
                    <desc>Old note 1</desc>
                    <trkseg>
                      <trkpt lat="-36.0" lon="148.0">
                        <time>2024-03-09T16:00:00Z</time>
                      </trkpt>
                    </trkseg>
                  </trk>
                  <trk>
                    <name>Old Track 2</name>
                    <desc>Old note 2</desc>
                    <trkseg>
                      <trkpt lat="-36.1" lon="148.1">
                        <time>2024-03-09T16:01:00Z</time>
                      </trkpt>
                    </trkseg>
                  </trk>
                </gpx>
                """.trimIndent()
            )
            setLastModified(1_710_000_000_000L)
        }
        val originalRecording = repository.listSavedRecordings(null, "region-1").single()

        val updatedRecording = repository.updateSavedRecordingInfo(
            userId = userId,
            recording = originalRecording,
            requestedName = " Summit Push ",
            requestedNotes = "   ",
        )
        val rewrittenGpx = updatedRecording.backingFile.readText()

        assertEquals("summit_push.gpx", updatedRecording.backingFile.name)
        assertEquals("Summit Push", updatedRecording.name)
        assertEquals("", updatedRecording.notes)
        assertFalse(originalFile.exists())
        assertTrue(updatedRecording.backingFile.exists())
        assertTrue(rewrittenGpx.contains("<metadata>"))
        assertTrue(rewrittenGpx.contains("<name>Summit Push</name>"))
        assertTrue(rewrittenGpx.contains("<desc>Keep metadata summary</desc>"))
        assertFalse(rewrittenGpx.contains("<desc>Old note 1</desc>"))
        assertFalse(rewrittenGpx.contains("<desc>Old note 2</desc>"))
        assertEquals(1, "<desc>".toRegex().findAll(rewrittenGpx).count())
        assertEquals(3, "<name>Summit Push</name>".toRegex().findAll(rewrittenGpx).count())
    }

    @Test
    fun listSavedRecordingsSkipsMalformedFilesWithoutFailing() {
        val workingDir = Files.createTempDirectory("route-gpx-malformed-test").toFile()
        val repository = RouteGpxRepository(workingDir)
        saveRoute(
            repository = repository,
            userId = userId,
            fileName = "valid-route",
            routeName = "Valid Route",
            exportedAt = 1_700_000_000_000L,
            regionId = "region-1",
        )
        File(repository.routesDirectory(), "broken.gpx").writeText("<gpx><broken>")

        val recordings = repository.listSavedRecordings(userId, "region-1")

        assertEquals(listOf("Valid Route"), recordings.map(SavedRouteRecording::name))
    }

    @Test
    fun loadSavedRouteReturnsRecordedPointsAndMetadata() {
        val repository =
            RouteGpxRepository(Files.createTempDirectory("route-gpx-load-test").toFile())
        val savedFile = repository.saveRoute(
            userId = userId,
            route = RecordedRoute(
                name = "Loaded Route",
                exportedAtEpochMillis = 1_710_000_000_000L,
                recordedDurationMillis = 120_000L,
                notes = "Bring spikes",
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
        val savedRecording = repository.listSavedRecordings(userId, "region-1").single()

        val loadedRoute = repository.loadSavedRoute(savedRecording)

        assertNotNull(loadedRoute)
        val firstPoint = loadedRoute!!.points.first()
        assertEquals(savedFile.absolutePath, savedRecording.backingFile.absolutePath)
        assertEquals("Loaded Route", loadedRoute.name)
        assertEquals("Bring spikes", loadedRoute.notes)
        assertEquals(30_000L, loadedRoute.recordedDurationMillis)
        assertEquals(2, loadedRoute.points.size)
        assertEquals(-36.0, firstPoint.latitude, 0.0)
        assertEquals(1500.0, firstPoint.elevationMeters ?: 0.0, 0.0)
    }

    @Test
    fun loadSavedRouteReturnsNullForMalformedFile() {
        val repository =
            RouteGpxRepository(Files.createTempDirectory("route-gpx-load-bad-test").toFile())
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

    @Test
    fun loadSavedRoute_returnsNullDerivedDurationWithoutTwoValidTrackTimes() {
        val repository =
            RouteGpxRepository(Files.createTempDirectory("route-gpx-load-no-duration").toFile())
        val file = File(repository.routesDirectory(), "no_duration.gpx").apply {
            writeText(
                """
                <gpx version="1.1" creator="test" xmlns="http://www.topografix.com/GPX/1/1">
                  <trk>
                    <name>No Duration</name>
                    <trkseg>
                      <trkpt lat="-36.0" lon="148.0">
                        <time>2024-03-09T16:00:00Z</time>
                      </trkpt>
                    </trkseg>
                  </trk>
                </gpx>
                """.trimIndent()
            )
        }

        val loadedRoute = repository.loadSavedRoute(
            SavedRouteRecording(
                id = file.absolutePath,
                name = "No Duration",
                savedAtEpochMs = 0L,
                updatedAtEpochMs = 0L,
                backingFile = file,
                regionMetadata = RecordingRegionMetadata(
                    regionId = "region-1",
                    regionName = "Region 1",
                    regionSlug = "region-1",
                    source = "online",
                ),
            )
        )

        assertNotNull(loadedRoute)
        assertEquals(null, loadedRoute!!.recordedDurationMillis)
    }

    @Test
    fun loadSavedRoute_prefersTrackNameAndDerivesTimeAndDurationFromPoints() {
        val repository =
            RouteGpxRepository(Files.createTempDirectory("route-gpx-load-precedence").toFile())
        val file = File(repository.routesDirectory(), "precedence.gpx").apply {
            writeText(
                """
                <gpx version="1.1" creator="test" xmlns="http://www.topografix.com/GPX/1/1">
                  <metadata>
                    <name>Metadata Name</name>
                    <time>not-a-time</time>
                    <bounds minlat="-36.5" minlon="147.0" maxlat="-35.0" maxlon="149.0" />
                  </metadata>
                  <trk>
                    <name>Track Name</name>
                    <trkseg>
                      <trkpt lat="-36.0" lon="148.0">
                        <time>2024-03-09T16:00:00Z</time>
                      </trkpt>
                      <trkpt lat="-36.1" lon="148.1">
                        <time>2024-03-09T16:00:45Z</time>
                      </trkpt>
                    </trkseg>
                  </trk>
                </gpx>
                """.trimIndent()
            )
        }

        val loadedRoute = repository.loadSavedRoute(
            SavedRouteRecording(
                id = file.absolutePath,
                name = "Fallback Name",
                savedAtEpochMs = 123L,
                updatedAtEpochMs = 123L,
                backingFile = file,
                regionMetadata = RecordingRegionMetadata(
                    regionId = "region-1",
                    regionName = "Region 1",
                    regionSlug = "region-1",
                    source = "online",
                    bounds = RegionBoundsSnapshot(1.0, 2.0, 3.0, 4.0),
                ),
            )
        )

        assertNotNull(loadedRoute)
        assertEquals("Track Name", loadedRoute!!.name)
        assertEquals(1_710_000_000_000L, loadedRoute.exportedAtEpochMillis)
        assertEquals(45_000L, loadedRoute.recordedDurationMillis)
        assertEquals("region-1", loadedRoute.regionMetadata?.regionId)
        assertEquals(1.0, loadedRoute.regionMetadata?.bounds?.north ?: 0.0, 0.0)
    }

    @Test
    fun loadSavedRoute_readsStandardEleTrackPointsForElevationProfile() {
        val repository =
            RouteGpxRepository(Files.createTempDirectory("route-gpx-load-ele").toFile())
        val file = File(repository.routesDirectory(), "ele_route.gpx").apply {
            writeText(
                """
                <gpx version="1.1" creator="test" xmlns="http://www.topografix.com/GPX/1/1">
                  <trk>
                    <name>Elevation Route</name>
                    <trkseg>
                      <trkpt lat="-36.0" lon="148.0">
                        <ele>100.5</ele>
                        <time>2024-03-09T16:00:00Z</time>
                      </trkpt>
                      <trkpt lat="-36.0005" lon="148.0005">
                        <time>2024-03-09T16:00:30Z</time>
                      </trkpt>
                      <trkpt lat="-36.001" lon="148.001">
                        <ele>112.25</ele>
                        <time>2024-03-09T16:01:00Z</time>
                      </trkpt>
                    </trkseg>
                  </trk>
                </gpx>
                """.trimIndent()
            )
        }

        val loadedRoute = repository.loadSavedRoute(
            SavedRouteRecording(
                id = file.absolutePath,
                name = "Elevation Route",
                savedAtEpochMs = 0L,
                updatedAtEpochMs = 0L,
                backingFile = file,
                regionMetadata = RecordingRegionMetadata(
                    regionId = "region-1",
                    regionName = "Region 1",
                    regionSlug = "region-1",
                    source = "online",
                ),
            )
        )

        val loaded = requireNotNull(loadedRoute)
        assertEquals(100.5, loaded.points.first().elevationMeters ?: 0.0, 0.0)
        assertNull(loaded.points[1].elevationMeters)
        assertEquals(112.25, loaded.points.last().elevationMeters ?: 0.0, 0.0)

        val profile = deriveRecordedRouteElevationProfile(loaded.points)
        assertNotNull(profile)
        assertEquals(2, profile!!.samples.size)
        assertEquals(100.5, profile.samples.first().elevationMeters, 0.0)
        assertEquals(112.25, profile.samples.last().elevationMeters, 0.0)
    }

    @Test
    fun importRouteBytesUsesExistingMetadataWhenRegionIdPresent() {
        val repository =
            RouteGpxRepository(Files.createTempDirectory("route-gpx-import-existing-meta").toFile())
        val sourceFile = repository.saveRoute(
            userId = userId,
            route = RecordedRoute(
                name = "Source Route",
                exportedAtEpochMillis = 1_710_000_000_000L,
                recordedDurationMillis = 30_000L,
                notes = "Third-party note",
                regionMetadata = RecordingRegionMetadata(
                    regionId = "source-region",
                    regionName = "Source Region",
                    regionSlug = "source-region",
                    source = "online",
                ),
                points = listOf(
                    RecordedTrackPoint(
                        latitude = -36.0,
                        longitude = 148.0,
                        timeEpochMillis = 1_710_000_000_000L,
                    ),
                ),
            ),
            requestedFileName = "source-route",
        )

        val imported = repository.importRouteBytes(
            sourceBytes = sourceFile.readBytes(),
            fileDisplayName = "foreign.gpx",
            availableRegionsRoot = availableRegionsRoot(
                NavRegion(
                    id = "current-region",
                    name = "Current Region",
                    bounds = LatLngBounds.from(-35.0, 149.0, -37.0, 147.0),
                ),
            ),
        )

        assertEquals("source-region", imported.route.regionMetadata?.regionId)
        assertEquals("Source Route", imported.route.name)
        assertEquals("Third-party note", imported.route.notes)
        assertFalse(imported.usedFallbackRegionMetadata)
    }

    @Test
    fun importRouteBytes_prefersTrackNameThenFileStemThenFallback() {
        val repository = RouteGpxRepository(
            Files.createTempDirectory("route-gpx-import-name-precedence").toFile()
        )

        val withTrackName = repository.importRouteBytes(
            sourceBytes = """
                <gpx version="1.1" creator="ThirdParty">
                  <metadata>
                    <name>Metadata Name</name>
                    <bounds minlat="-40.0" minlon="140.0" maxlat="-30.0" maxlon="150.0" />
                  </metadata>
                  <trk>
                    <name>Track Name</name>
                    <desc>Track note</desc>
                    <trkseg>
                      <trkpt lat="-36.0" lon="148.0" />
                    </trkseg>
                  </trk>
                </gpx>
            """.trimIndent().toByteArray(),
            fileDisplayName = "fallback-file.gpx",
            availableRegionsRoot = availableRegionsRoot(
                NavRegion(
                    id = "leaf",
                    name = "Leaf",
                    bounds = LatLngBounds.from(-35.0, 149.0, -37.0, 147.0),
                ),
            ),
        )
        val fileStemOnly = repository.importRouteBytes(
            sourceBytes = """
                <gpx version="1.1" creator="ThirdParty">
                  <trk><trkseg><trkpt lat="-36.0" lon="148.0" /></trkseg></trk>
                </gpx>
            """.trimIndent().toByteArray(),
            fileDisplayName = "stem-name.gpx",
            availableRegionsRoot = availableRegionsRoot(
                NavRegion(
                    id = "leaf",
                    name = "Leaf",
                    bounds = LatLngBounds.from(-35.0, 149.0, -37.0, 147.0),
                ),
            ),
        )
        val fallbackOnly = repository.importRouteBytes(
            sourceBytes = """
                <gpx version="1.1" creator="ThirdParty">
                  <trk><trkseg><trkpt lat="-36.0" lon="148.0" /></trkseg></trk>
                </gpx>
            """.trimIndent().toByteArray(),
            fileDisplayName = null,
            availableRegionsRoot = availableRegionsRoot(
                NavRegion(
                    id = "leaf",
                    name = "Leaf",
                    bounds = LatLngBounds.from(-35.0, 149.0, -37.0, 147.0),
                ),
            ),
        )

        assertEquals("Track Name", withTrackName.route.name)
        assertEquals("Track note", withTrackName.route.notes)
        assertEquals("", fileStemOnly.route.notes)
        assertEquals("stem-name", fileStemOnly.route.name)
        assertEquals("Imported route", fallbackOnly.route.name)
    }

    @Test
    fun importRouteBytes_readsOnlyTrackDescriptionIntoNotes() {
        val repository = RouteGpxRepository(
            Files.createTempDirectory("route-gpx-import-track-desc-only").toFile()
        )

        val imported = repository.importRouteBytes(
            sourceBytes = """
                <gpx version="1.1" creator="ThirdParty">
                  <metadata>
                    <name>Metadata Name</name>
                    <desc>Metadata summary stays metadata</desc>
                  </metadata>
                  <trk>
                    <name>Track Name</name>
                    <trkseg>
                      <trkpt lat="-36.0" lon="148.0" />
                    </trkseg>
                  </trk>
                </gpx>
            """.trimIndent().toByteArray(),
            fileDisplayName = "track-desc-only.gpx",
            availableRegionsRoot = availableRegionsRoot(
                NavRegion(
                    id = "leaf",
                    name = "Leaf",
                    bounds = LatLngBounds.from(-35.0, 149.0, -37.0, 147.0),
                ),
            ),
        )

        assertEquals("Track Name", imported.route.name)
        assertEquals("", imported.route.notes)
    }

    @Test
    fun importRouteBytesInfersLeafRegionWhenMetadataMissing() {
        val repository =
            RouteGpxRepository(Files.createTempDirectory("route-gpx-import-placeholder").toFile())
        val imported = repository.importRouteBytes(
            sourceBytes = """
                <gpx version="1.1" creator="ThirdParty">
                  <metadata>
                    <name>Track Name</name>
                    <time>2024-03-09T16:00:00Z</time>
                  </metadata>
                  <trk>
                    <trkseg>
                      <trkpt lat="-36.0" lon="148.0">
                        <time>2024-03-09T16:00:00Z</time>
                      </trkpt>
                      <trkpt lat="-36.0005" lon="148.0005">
                        <time>2024-03-09T16:00:30Z</time>
                      </trkpt>
                    </trkseg>
                  </trk>
                </gpx>
            """.trimIndent().toByteArray(),
            fileDisplayName = "third-party.gpx",
            availableRegionsRoot = availableRegionsRoot(
                NavRegion(
                    id = "broad-region",
                    name = "Broad Region",
                    bounds = LatLngBounds.from(-35.0, 149.0, -37.0, 147.0),
                    subRegions = listOf(
                        NavRegion(
                            id = "target-leaf",
                            name = "Target Leaf",
                            bounds = LatLngBounds.from(-35.5, 148.5, -36.5, 147.5),
                        ),
                    ),
                ),
            ),
        )

        assertEquals("Track Name", imported.route.name)
        assertEquals(1_710_000_000_000L, imported.route.exportedAtEpochMillis)
        assertEquals("target-leaf", imported.route.regionMetadata?.regionId)
        assertEquals("Target Leaf", imported.route.regionMetadata?.regionName)
        assertEquals("target_leaf", imported.route.regionMetadata?.regionSlug)
        assertEquals(
            RouteGpxRepository.IMPORT_INFERRED_REGION_SOURCE,
            imported.route.regionMetadata?.source
        )
        assertEquals("third-party.gpx", imported.requestedFileName)
        assertTrue(imported.usedFallbackRegionMetadata)
    }

    @Test
    fun importRouteBytes_usesMetadataTimeAsTrackStart_elseFirstValidPointTime_andDerivesDuration() {
        val repository =
            RouteGpxRepository(Files.createTempDirectory("route-gpx-import-time-fallback").toFile())

        val metadataTimeImport = repository.importRouteBytes(
            sourceBytes = """
                <gpx version="1.1" creator="ThirdParty">
                  <metadata><time>2024-03-09T16:05:00Z</time></metadata>
                  <trk>
                    <trkseg>
                      <trkpt lat="-36.0" lon="148.0"><time>bad</time></trkpt>
                      <trkpt lat="-36.1" lon="148.1"><time>2024-03-09T16:00:30Z</time></trkpt>
                      <trkpt lat="-36.2" lon="148.2"><time>2024-03-09T16:01:30Z</time></trkpt>
                    </trkseg>
                  </trk>
                </gpx>
            """.trimIndent().toByteArray(),
            fileDisplayName = "meta-time.gpx",
            availableRegionsRoot = availableRegionsRoot(
                NavRegion(
                    id = "leaf",
                    name = "Leaf",
                    bounds = LatLngBounds.from(-35.0, 149.0, -37.0, 147.0),
                ),
            ),
        )
        val pointTimeFallbackImport = repository.importRouteBytes(
            sourceBytes = """
                <gpx version="1.1" creator="ThirdParty">
                  <trk>
                    <trkseg>
                      <trkpt lat="-36.0" lon="148.0"><time>bad</time></trkpt>
                      <trkpt lat="-36.1" lon="148.1"><time>2024-03-09T16:00:30Z</time></trkpt>
                      <trkpt lat="-36.2" lon="148.2"><time>2024-03-09T16:02:00Z</time></trkpt>
                    </trkseg>
                  </trk>
                </gpx>
            """.trimIndent().toByteArray(),
            fileDisplayName = "point-time.gpx",
            availableRegionsRoot = availableRegionsRoot(
                NavRegion(
                    id = "leaf",
                    name = "Leaf",
                    bounds = LatLngBounds.from(-35.0, 149.0, -37.0, 147.0),
                ),
            ),
        )

        assertEquals(1_710_000_300_000L, metadataTimeImport.route.exportedAtEpochMillis)
        assertEquals(60_000L, metadataTimeImport.route.recordedDurationMillis)
        assertEquals(1_710_000_030_000L, pointTimeFallbackImport.route.exportedAtEpochMillis)
        assertEquals(90_000L, pointTimeFallbackImport.route.recordedDurationMillis)
    }

    @Test
    fun importRouteBytes_ignoresMetadataBoundsForRegionInference() {
        val repository =
            RouteGpxRepository(Files.createTempDirectory("route-gpx-import-ignore-bounds").toFile())

        val imported = repository.importRouteBytes(
            sourceBytes = """
                <gpx version="1.1" creator="ThirdParty">
                  <metadata>
                    <bounds minlat="-20.0" minlon="130.0" maxlat="-10.0" maxlon="140.0" />
                  </metadata>
                  <trk>
                    <trkseg>
                      <trkpt lat="-36.0" lon="148.0"><time>2024-03-09T16:00:00Z</time></trkpt>
                      <trkpt lat="-36.1" lon="148.1"><time>2024-03-09T16:01:00Z</time></trkpt>
                    </trkseg>
                  </trk>
                </gpx>
            """.trimIndent().toByteArray(),
            fileDisplayName = "ignore-bounds.gpx",
            availableRegionsRoot = availableRegionsRoot(
                NavRegion(
                    id = "broad-region",
                    name = "Broad Region",
                    bounds = LatLngBounds.from(-35.0, 149.0, -37.0, 147.0),
                    subRegions = listOf(
                        NavRegion(
                            id = "target-leaf",
                            name = "Target Leaf",
                            bounds = LatLngBounds.from(-35.5, 148.5, -36.5, 147.5),
                        ),
                    ),
                ),
            ),
        )

        assertEquals("target-leaf", imported.route.regionMetadata?.regionId)
        assertEquals(
            RouteGpxRepository.IMPORT_INFERRED_REGION_SOURCE,
            imported.route.regionMetadata?.source
        )
    }

    @Test
    fun parsedRouteDocument_readsStandardMetadataBounds_onlyAsHelper() {
        val repository =
            RouteGpxRepository(Files.createTempDirectory("route-gpx-metadata-bounds").toFile())
        val file = File(repository.routesDirectory(), "bounds.gpx").apply {
            writeText(
                """
                <gpx version="1.1" creator="test" xmlns="http://www.topografix.com/GPX/1/1">
                  <metadata>
                    <bounds minlat="-36.5" minlon="147.0" maxlat="-35.0" maxlon="149.0" />
                  </metadata>
                  <trk><trkseg><trkpt lat="-36.0" lon="148.0" /></trkseg></trk>
                </gpx>
                """.trimIndent()
            )
        }

        val parsed = repository.readRouteDocument(file.toPath())

        assertEquals(-35.0, parsed.metadataBounds()!!.latitudeNorth, 0.0)
        assertEquals(149.0, parsed.metadataBounds()!!.longitudeEast, 0.0)
        assertEquals(-36.5, parsed.metadataBounds()!!.latitudeSouth, 0.0)
        assertEquals(147.0, parsed.metadataBounds()!!.longitudeWest, 0.0)
    }

    @Test
    fun importRouteBytesRejectsRouteWithIntermediatePointOutsideMatchedLeaf() {
        val repository =
            RouteGpxRepository(
                Files.createTempDirectory("route-gpx-import-intermediate-point").toFile()
            )

        try {
            repository.importRouteBytes(
                sourceBytes = """
                    <gpx version="1.1" creator="ThirdParty">
                      <trk><trkseg>
                        <trkpt lat="-36.0" lon="148.0" />
                        <trkpt lat="-34.0" lon="148.0" />
                        <trkpt lat="-36.1" lon="148.1" />
                      </trkseg></trk>
                    </gpx>
                """.trimIndent().toByteArray(),
                fileDisplayName = "outside-middle.gpx",
                availableRegionsRoot = availableRegionsRoot(
                    NavRegion(
                        id = "leaf",
                        name = "Leaf",
                        bounds = LatLngBounds.from(-35.0, 149.0, -37.0, 147.0),
                    ),
                ),
            )
            fail("Expected GpxImportException")
        } catch (error: GpxImportException) {
            assertEquals("No available region contains this route.", error.message)
        }
    }

    @Test
    fun importRouteBytesRejectsMissingRegionWhenNoLeafContainsStartAndEnd() {
        val repository =
            RouteGpxRepository(Files.createTempDirectory("route-gpx-import-no-region").toFile())

        try {
            repository.importRouteBytes(
                sourceBytes = """
                    <gpx version="1.1" creator="ThirdParty">
                      <trk>
                        <trkseg>
                          <trkpt lat="-36.0" lon="148.0">
                            <time>2024-03-09T16:00:00Z</time>
                          </trkpt>
                          <trkpt lat="-33.0" lon="151.0">
                            <time>2024-03-09T16:00:30Z</time>
                          </trkpt>
                        </trkseg>
                      </trk>
                    </gpx>
                """.trimIndent().toByteArray(),
                fileDisplayName = "outside.gpx",
                availableRegionsRoot = availableRegionsRoot(
                    NavRegion(
                        id = "broad-region",
                        name = "Broad Region",
                        bounds = LatLngBounds.from(-32.0, 152.0, -37.0, 147.0),
                        subRegions = listOf(
                            NavRegion(
                                id = "south-leaf",
                                name = "South Leaf",
                                bounds = LatLngBounds.from(-35.5, 148.5, -36.5, 147.5),
                            ),
                        ),
                    ),
                ),
            )
            fail("Expected GpxImportException")
        } catch (error: GpxImportException) {
            assertEquals("No available region contains this route.", error.message)
        }
    }

    @Test
    fun importRouteBytesRejectsFilesWithoutTrackPoints() {
        val repository =
            RouteGpxRepository(Files.createTempDirectory("route-gpx-import-empty").toFile())

        try {
            repository.importRouteBytes(
                sourceBytes = """
                    <gpx version="1.1" creator="ThirdParty">
                      <trk>
                        <trkseg />
                      </trk>
                    </gpx>
                """.trimIndent().toByteArray(),
                fileDisplayName = "empty.gpx",
                availableRegionsRoot = null,
            )
            fail("Expected GpxImportException")
        } catch (error: GpxImportException) {
            assertEquals("GPX file does not contain any valid track points.", error.message)
        }
    }

    private fun saveRoute(
        repository: RouteGpxRepository,
        userId: String,
        fileName: String,
        routeName: String,
        exportedAt: Long,
        regionId: String,
        notes: String = "",
    ): File {
        val file = repository.saveRoute(
            userId = userId,
            route = RecordedRoute(
                name = routeName,
                exportedAtEpochMillis = exportedAt,
                recordedDurationMillis = 60_000L,
                notes = notes,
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

    private fun saveLegacyRoute(
        repository: RouteGpxRepository,
        fileName: String,
        routeName: String,
        exportedAt: Long,
        regionId: String,
    ): File {
        val file = repository.serializeRoute(
            RecordedRoute(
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
            )
        )
        return File(
            repository.routesDirectory(),
            repository.sanitizeRouteFileName(fileName)
        ).apply {
            writeText(file)
            setLastModified(exportedAt)
        }
    }

    private fun availableRegionsRoot(vararg regions: NavRegion): NavRegion = NavRegion(
        id = "",
        name = "Root",
        bounds = LatLngBounds.from(-10.0, 160.0, -45.0, 110.0),
        subRegions = regions.toList(),
    )
}
