package com.dmcdev.yama

import com.dmcdev.yama.map.screen.route.OfflineSavedRouteCandidate
import com.dmcdev.yama.map.screen.route.resolveOfflineSavedRouteOpen
import com.dmcdev.yama.offline.NavRegion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.maplibre.android.geometry.LatLngBounds

class MapStyleStateResolutionTest {

    @Test
    fun resolveOnlineStyleIdsByRegionAfterRegionsRefresh_clearsSavedStyleIds_whenRegionsChanged() {
        val resolved = MapViewModel.resolveOnlineStyleIdsByRegionAfterRegionsRefresh(
            currentStyleIdsByRegion = mapOf(
                "kosciuszko" to "terrain",
                "blue_mountains" to "basic",
            ),
            regionsChanged = true,
        )

        assertTrue(resolved.isEmpty())
    }

    @Test
    fun resolveOnlineStyleIdsByRegionAfterRegionsRefresh_keepsSavedStyleIds_whenRegionsUnchanged() {
        val current = mapOf(
            "kosciuszko" to "terrain",
            "blue_mountains" to "basic",
        )

        val resolved = MapViewModel.resolveOnlineStyleIdsByRegionAfterRegionsRefresh(
            currentStyleIdsByRegion = current,
            regionsChanged = false,
        )

        assertEquals(current, resolved)
    }

    @Test
    fun resolveOnlineStyleSelection_prefersSavedStyleId() {
        val resolved = resolveOnlineStyleSelection(
            baseMapStyles = emptyList(),
            onlineRegion = null,
            preferredStyleId = "satellite",
        )

        assertNotNull(resolved)
        assertEquals("satellite", resolved?.styleId)
        assertEquals("satellite", com.dmcdev.yama.utils.getStyleIdFromURL(resolved?.styleUri))
    }

    @Test
    fun resolveOnlineStyleSelection_fallsBackToFirstStyle() {
        val styles = listOf(
            MapStyle("topographic", "Topographic"),
            MapStyle("satellite", "Satellite"),
        )

        val resolved = resolveOnlineStyleSelection(
            baseMapStyles = styles,
            onlineRegion = null,
            preferredStyleId = null,
        )

        assertNotNull(resolved)
        assertEquals("topographic", resolved?.styleId)
        assertEquals("topographic", com.dmcdev.yama.utils.getStyleIdFromURL(resolved?.styleUri))
    }

    @Test
    fun resolveOnlineStyleSelection_returnsNull_whenNoCachedStylesAndNoSavedStyleId() {
        val resolved = resolveOnlineStyleSelection(
            baseMapStyles = emptyList(),
            onlineRegion = null,
            preferredStyleId = null,
        )

        assertNull(resolved)
    }

    @Test
    fun resolveOnlineStyleSelection_usesRegionDefaultBeforeFirstGlobalStyle() {
        val resolved = resolveOnlineStyleSelection(
            baseMapStyles = listOf(
                MapStyle("basic", "Basic"),
                MapStyle("terrain", "Terrain"),
            ),
            onlineRegion = NavRegion(
                id = "kosciuszko",
                name = "Kosciuszko",
                bounds = LatLngBounds.from(-35.5, 149.5, -36.5, 148.5),
                availableStyleIds = listOf("basic", "terrain"),
                defaultStyleId = "terrain",
            ),
            preferredStyleId = null,
        )

        assertEquals("terrain", resolved?.styleId)
    }

    @Test
    fun resolveOnlineStyleSelection_ignoresSavedStyleWhenNoLongerAllowed() {
        val resolved = resolveOnlineStyleSelection(
            baseMapStyles = listOf(
                MapStyle("basic", "Basic"),
                MapStyle("terrain", "Terrain"),
                MapStyle("satellite", "Satellite"),
            ),
            onlineRegion = NavRegion(
                id = "kosciuszko",
                name = "Kosciuszko",
                bounds = LatLngBounds.from(-35.5, 149.5, -36.5, 148.5),
                availableStyleIds = listOf("basic", "terrain"),
                defaultStyleId = "terrain",
            ),
            preferredStyleId = "satellite",
        )

        assertEquals("terrain", resolved?.styleId)
    }

    @Test
    fun resolveOnlineStyleSelection_fallsBackToFirstAllowedWhenDefaultInvalid() {
        val resolved = resolveOnlineStyleSelection(
            baseMapStyles = listOf(
                MapStyle("basic", "Basic"),
                MapStyle("terrain", "Terrain"),
            ),
            onlineRegion = NavRegion(
                id = "kosciuszko",
                name = "Kosciuszko",
                bounds = LatLngBounds.from(-35.5, 149.5, -36.5, 148.5),
                availableStyleIds = listOf("terrain", "basic"),
                defaultStyleId = "missing",
            ),
            preferredStyleId = null,
        )

        assertEquals("terrain", resolved?.styleId)
    }

    @Test
    fun resolveOfflineStyleSelection_prefersMetadataStyleId_forFilteredStyleUrl() {
        val resolved = resolveOfflineStyleSelection(
            styleUri = "https://maps.example.com/api/filteredstyle/satellite?source=roads",
            metadataJson = """{"style_id":"satellite"}""",
        )

        assertEquals("satellite", resolved.styleId)
        assertEquals(
            "https://maps.example.com/api/filteredstyle/satellite?source=roads",
            resolved.styleUri,
        )
    }

    @Test
    fun resolveOfflineStyleSelection_fallsBackToStyleUrl_whenMetadataOmitsStyleId() {
        val resolved = resolveOfflineStyleSelection(
            styleUri = "https://maps.example.com/api/tiles/styles/topographic/style.json",
            metadataJson = """{"region_id":"region-1"}""",
        )

        assertEquals("topographic", resolved.styleId)
    }

    @Test
    fun resolveOfflineStyleSelection_allowsMissingStyleId_forFilteredStyleUrl() {
        val resolved = resolveOfflineStyleSelection(
            styleUri = "https://maps.example.com/api/filteredstyle/satellite?source=roads",
            metadataJson = """{"region_id":"region-1"}""",
        )

        assertNull(resolved.styleId)
    }

    @Test
    fun parseOfflineRegionMetadata_readsSourceRegionId() {
        val metadata = parseOfflineRegionMetadata(
            """{"region_id":"download-1","source_region_id":"kosciuszko","source_region_name":"Kosciuszko National Park","user_label":"My region","style_id":"satellite"}""",
        )

        assertEquals("download-1", metadata.regionId)
        assertEquals("kosciuszko", metadata.sourceRegionId)
        assertEquals("Kosciuszko National Park", metadata.sourceRegionName)
        assertEquals("My region", metadata.userLabel)
        assertEquals("satellite", metadata.styleId)
    }

    @Test
    fun parseOfflineRegionMetadata_allowsMissingSourceRegionId() {
        val metadata = parseOfflineRegionMetadata("""{"region_id":"download-1"}""")

        assertEquals("download-1", metadata.regionId)
        assertNull(metadata.sourceRegionId)
    }

    @Test
    fun resolveCanvasRegionId_prefersOnlineRegionId() {
        val onlineRegion = NavRegion(
            id = "kosciuszko",
            name = "Kosciuszko",
            bounds = LatLngBounds.from(-35.5, 149.5, -36.5, 148.5),
        )

        val resolved = resolveCanvasRegionId(
            onlineRegion = onlineRegion,
            offlineMetadata = OfflineRegionMetadata(sourceRegionId = "ignored-offline-source"),
        )

        assertEquals("kosciuszko", resolved)
    }

    @Test
    fun resolveCanvasRegionId_usesOfflineSourceRegionId() {
        val resolved = resolveCanvasRegionId(
            onlineRegion = null,
            offlineMetadata = OfflineRegionMetadata(
                regionId = "download-1",
                sourceRegionId = "kosciuszko",
            ),
        )

        assertEquals("kosciuszko", resolved)
    }

    @Test
    fun resolveCanvasRegionId_returnsNullWithoutCanonicalSource() {
        val resolved = resolveCanvasRegionId(
            onlineRegion = null,
            offlineMetadata = OfflineRegionMetadata(regionId = "download-1"),
        )

        assertNull(resolved)
    }

    @Test
    fun resolveRecordingRegionId_prefersCanonicalOnlineRegionIdForOfflineRegion() {
        val resolved = resolveRecordingRegionId(
            onlineRegion = null,
            offlineMetadata = OfflineRegionMetadata(
                regionId = "download-1",
                sourceRegionId = "kosciuszko",
            ),
            activeRegionId = "download-1",
            offlineRegion = null,
        )

        assertEquals("kosciuszko", resolved)
    }

    @Test
    fun resolveRecordingRegionId_fallsBackToActiveRegionIdWhenCanonicalSourceMissing() {
        val resolved = resolveRecordingRegionId(
            onlineRegion = null,
            offlineMetadata = OfflineRegionMetadata(regionId = "download-1"),
            activeRegionId = "download-1",
            offlineRegion = null,
        )

        assertEquals("download-1", resolved)
    }

    @Test
    fun resolveRecordingRegionId_prefersOnlineRegionIdWhenAvailable() {
        val resolved = resolveRecordingRegionId(
            onlineRegion = NavRegion(
                id = "kosciuszko",
                name = "Kosciuszko",
                bounds = LatLngBounds.from(-35.5, 149.5, -36.5, 148.5),
            ),
            offlineMetadata = OfflineRegionMetadata(
                regionId = "download-1",
                sourceRegionId = "ignored-offline-source",
            ),
            activeRegionId = "download-1",
            offlineRegion = null,
        )

        assertEquals("kosciuszko", resolved)
    }

    @Test
    fun resolveOfflineRegionDisplayLabel_prefersCanonicalSourceName() {
        val resolved = resolveOfflineRegionDisplayLabel(
            offlineMetadata = OfflineRegionMetadata(
                regionId = "download-1",
                sourceRegionId = "kosciuszko",
                sourceRegionName = "Kosciuszko National Park",
            ),
            activeRegionId = "download-1",
            offlineRegion = null,
        )

        assertEquals("Kosciuszko National Park", resolved)
    }

    @Test
    fun resolveOfflineRegionDisplayLabel_fallsBackToSourceRegionId() {
        val resolved = resolveOfflineRegionDisplayLabel(
            offlineMetadata = OfflineRegionMetadata(
                regionId = "download-1",
                sourceRegionId = "kosciuszko",
            ),
            activeRegionId = "download-1",
            offlineRegion = null,
        )

        assertEquals("kosciuszko", resolved)
    }

    @Test
    fun resolveOfflineRegionDisplayLabel_fallsBackToDownloadIdWhenSourceMissing() {
        val resolved = resolveOfflineRegionDisplayLabel(
            offlineMetadata = OfflineRegionMetadata(regionId = "download-1"),
            activeRegionId = "download-1",
            offlineRegion = null,
        )

        assertEquals("download-1", resolved)
    }

    @Test
    fun resolveOnlineMapOpenKey_returnsOnlineScopedId() {
        val region = NavRegion(
            id = "kosciuszko",
            name = "Kosciuszko",
            bounds = LatLngBounds.from(-35.5, 149.5, -36.5, 148.5),
        )

        val resolved = resolveOnlineMapOpenKey(region)

        assertEquals("online:kosciuszko", resolved)
    }

    @Test
    fun resolveOfflineMapOpenKey_usesOfflineRegionMetadataId() {
        val resolved = resolveOfflineMapOpenKey(
            offlineRegion = null,
            offlineMetadata = OfflineRegionMetadata(regionId = "my-downloaded-region"),
        )

        assertEquals("offline:my-downloaded-region", resolved)
    }

    @Test
    fun resolveOfflineSavedRouteOpen_returnsCurrentRegionWhenBoundsMatch() {
        val resolved = resolveOfflineSavedRouteOpen(
            routePoints = routePoints(
                startLat = -36.1,
                startLon = 148.8,
                endLat = -36.2,
                endLon = 148.9,
            ),
            currentOfflineRegionId = 11L,
            currentOfflineRegionBounds = LatLngBounds.from(-35.5, 149.5, -36.5, 148.5),
            currentSourceRegionId = "kosciuszko",
            offlineRegions = listOf(
                OfflineSavedRouteCandidate(
                    offlineRegionId = 11L,
                    bounds = LatLngBounds.from(-35.5, 149.5, -36.5, 148.5),
                    sourceRegionId = "kosciuszko",
                ),
            ),
        )

        assertEquals(true, resolved?.openInCurrentRegion)
        assertEquals(11L, resolved?.targetOfflineRegionId)
    }

    @Test
    fun resolveOfflineSavedRouteOpen_fallsBackToFirstMatchingSiblingRegion() {
        val resolved = resolveOfflineSavedRouteOpen(
            routePoints = routePoints(
                startLat = -36.8,
                startLon = 149.6,
                endLat = -36.9,
                endLon = 149.7,
            ),
            currentOfflineRegionId = 11L,
            currentOfflineRegionBounds = LatLngBounds.from(-35.5, 149.5, -36.5, 148.5),
            currentSourceRegionId = "kosciuszko",
            offlineRegions = listOf(
                OfflineSavedRouteCandidate(
                    offlineRegionId = 11L,
                    bounds = LatLngBounds.from(-35.5, 149.5, -36.5, 148.5),
                    sourceRegionId = "kosciuszko",
                ),
                OfflineSavedRouteCandidate(
                    offlineRegionId = 22L,
                    bounds = LatLngBounds.from(-36.7, 149.9, -37.1, 149.5),
                    sourceRegionId = "other-region",
                ),
                OfflineSavedRouteCandidate(
                    offlineRegionId = 33L,
                    bounds = LatLngBounds.from(-36.7, 149.9, -37.1, 149.5),
                    sourceRegionId = "kosciuszko",
                ),
                OfflineSavedRouteCandidate(
                    offlineRegionId = 44L,
                    bounds = LatLngBounds.from(-36.7, 149.9, -37.1, 149.5),
                    sourceRegionId = "kosciuszko",
                ),
            ),
        )

        assertEquals(false, resolved?.openInCurrentRegion)
        assertEquals(33L, resolved?.targetOfflineRegionId)
    }

    @Test
    fun resolveOfflineSavedRouteOpen_returnsNullWithoutMatchingCanonicalRegion() {
        val resolved = resolveOfflineSavedRouteOpen(
            routePoints = routePoints(
                startLat = -36.8,
                startLon = 149.6,
                endLat = -36.9,
                endLon = 149.7,
            ),
            currentOfflineRegionId = 11L,
            currentOfflineRegionBounds = LatLngBounds.from(-35.5, 149.5, -36.5, 148.5),
            currentSourceRegionId = "kosciuszko",
            offlineRegions = listOf(
                OfflineSavedRouteCandidate(
                    offlineRegionId = 22L,
                    bounds = LatLngBounds.from(-36.7, 149.9, -37.1, 149.5),
                    sourceRegionId = "other-region",
                ),
            ),
        )

        assertNull(resolved)
    }

    @Test
    fun resolveOfflineSavedRouteOpen_returnsNullWhenCanonicalSourceMissing() {
        val resolved = resolveOfflineSavedRouteOpen(
            routePoints = routePoints(
                startLat = -36.8,
                startLon = 149.6,
                endLat = -36.9,
                endLon = 149.7,
            ),
            currentOfflineRegionId = 11L,
            currentOfflineRegionBounds = LatLngBounds.from(-35.5, 149.5, -36.5, 148.5),
            currentSourceRegionId = null,
            offlineRegions = listOf(
                OfflineSavedRouteCandidate(
                    offlineRegionId = 33L,
                    bounds = LatLngBounds.from(-36.7, 149.9, -37.1, 149.5),
                    sourceRegionId = "kosciuszko",
                ),
            ),
        )

        assertNull(resolved)
    }

    @Test
    fun shouldDiscardWipForRegionOpen_returnsFalse_forInitialOpen() {
        val shouldDiscard = shouldDiscardWipForRegionOpen(
            previousMapOpenKey = null,
            nextMapOpenKey = "online:kosciuszko",
        )

        assertEquals(false, shouldDiscard)
    }

    @Test
    fun shouldDiscardWipForRegionOpen_returnsFalse_forSameConcreteRegion() {
        val shouldDiscard = shouldDiscardWipForRegionOpen(
            previousMapOpenKey = "online:kosciuszko",
            nextMapOpenKey = "online:kosciuszko",
        )

        assertEquals(false, shouldDiscard)
    }

    @Test
    fun shouldDiscardWipForRegionOpen_returnsTrue_whenSwitchingOnlineToOfflineSameSource() {
        val shouldDiscard = shouldDiscardWipForRegionOpen(
            previousMapOpenKey = "online:kosciuszko",
            nextMapOpenKey = "offline:my-downloaded-region",
        )

        assertEquals(true, shouldDiscard)
    }

    @Test
    fun shouldDiscardWipForRegionOpen_returnsTrue_whenSwitchingBetweenOfflineRegions() {
        val shouldDiscard = shouldDiscardWipForRegionOpen(
            previousMapOpenKey = "offline:download-a",
            nextMapOpenKey = "offline:download-b",
        )

        assertEquals(true, shouldDiscard)
    }

    @Test
    fun withRequestedStyle_preservesExistingBucket_whenUriIsUnchanged() {
        val bucket = StyleStateBucket(
            selectedStyleId = "topographic",
            requestedStyleUri = "https://maps.example.com/api/tiles/styles/topographic/style.json",
            loadedStyleUri = "https://maps.example.com/api/tiles/styles/topographic/style.json",
            loadedStyleJson = """{"version":8}""",
            tileSettings = mapOf(
                "source" to TileSource(
                    id = "source",
                    label = "Source",
                    isRaster = false,
                    layers = mutableListOf(),
                )
            ),
            layerGroups = mapOf("group" to LayerGroup("group", "Group", false, mutableListOf())),
        )

        val updated = bucket.withRequestedStyle(
            ResolvedStyleSelection(
                styleId = "topographic",
                styleUri = "https://maps.example.com/api/tiles/styles/topographic/style.json",
            )
        )

        assertSame(bucket, updated)
    }

    @Test
    fun withRequestedStyle_clearsLoadedState_whenUriChanges() {
        val bucket = StyleStateBucket(
            selectedStyleId = "topographic",
            requestedStyleUri = "https://maps.example.com/api/tiles/styles/topographic/style.json",
            loadedStyleUri = "https://maps.example.com/api/tiles/styles/topographic/style.json",
            loadedStyleJson = """{"version":8}""",
            tileSettings = mapOf(
                "source" to TileSource(
                    id = "source",
                    label = "Source",
                    isRaster = false,
                    layers = mutableListOf(),
                )
            ),
            layerGroups = mapOf("group" to LayerGroup("group", "Group", false, mutableListOf())),
        )

        val updated = bucket.withRequestedStyle(
            ResolvedStyleSelection(
                styleId = "satellite",
                styleUri = "https://maps.example.com/api/tiles/styles/satellite/style.json",
            )
        )

        assertEquals("satellite", updated.selectedStyleId)
        assertEquals(
            "https://maps.example.com/api/tiles/styles/satellite/style.json",
            updated.requestedStyleUri,
        )
        assertNull(updated.loadedStyleUri)
        assertNull(updated.loadedStyleJson)
        assertTrue(updated.tileSettings.isEmpty())
        assertTrue(updated.layerGroups.isEmpty())
    }

    @Test
    fun emptyOnlineStyleBucket_startsWithoutDefaultMapStyle() {
        val bucket = emptyOnlineStyleBucket()

        assertNull(bucket.requestedStyleUri)
        assertNull(bucket.selectedStyleId)
        assertNull(bucket.loadedStyleUri)
        assertNull(bucket.loadedStyleJson)
        assertTrue(bucket.tileSettings.isEmpty())
        assertTrue(bucket.layerGroups.isEmpty())
    }

    @Test
    fun resolveDefaultSelectedSourcesForOfflineDownload_selectsSourcesFromVisibleGroups() {
        val roadsSource = TileSource(
            id = "roads",
            label = "Roads",
            isRaster = false,
            layers = mutableListOf(LayerProps("roads-main")),
        )
        val placesSource = TileSource(
            id = "places",
            label = "Places",
            isRaster = false,
            layers = mutableListOf(LayerProps("places-label")),
        )
        val hiddenGroup = LayerGroup(
            id = "hidden-group",
            label = "Hidden Group",
            layers = mutableListOf(LayerProps("places-label")),
            visible = false,
        )
        val visibleGroup = LayerGroup(
            id = "transport",
            label = "Transport",
            layers = mutableListOf(LayerProps("roads-main")),
            visible = true,
        )

        val selected = resolveDefaultSelectedSourcesForOfflineDownload(
            tileSources = mapOf("roads" to roadsSource, "places" to placesSource),
            layerGroups = mapOf("hidden" to hiddenGroup, "transport" to visibleGroup),
        )

        assertEquals(setOf("roads"), selected)
    }

    @Test
    fun resolveDefaultSelectedSourcesForOfflineDownload_fallsBackToNameMatching() {
        val roadsSource = TileSource(
            id = "road_network",
            label = "Road Network",
            isRaster = false,
            layers = mutableListOf(LayerProps("roads-main")),
        )
        val terrainSource = TileSource(
            id = "terrain",
            label = "Terrain",
            isRaster = false,
            layers = mutableListOf(LayerProps("terrain-fill")),
        )
        val visibleGroupWithoutLayerMatch = LayerGroup(
            id = "roads",
            label = "Roads Overlay",
            layers = mutableListOf(LayerProps("layer-not-in-source-map")),
            visible = true,
        )

        val selected = resolveDefaultSelectedSourcesForOfflineDownload(
            tileSources = mapOf(
                "road_network" to roadsSource,
                "terrain" to terrainSource,
            ),
            layerGroups = mapOf("roads" to visibleGroupWithoutLayerMatch),
        )

        assertEquals(setOf("road_network"), selected)
    }

    private fun routePoints(
        startLat: Double,
        startLon: Double,
        endLat: Double,
        endLon: Double,
    ) = listOf(
        com.dmcdev.yama.record.RecordedTrackPoint(
            latitude = startLat,
            longitude = startLon,
            timeEpochMillis = 1L,
        ),
        com.dmcdev.yama.record.RecordedTrackPoint(
            latitude = endLat,
            longitude = endLon,
            timeEpochMillis = 2L,
        ),
    )
}
