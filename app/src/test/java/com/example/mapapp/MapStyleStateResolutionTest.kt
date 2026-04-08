package com.example.mapapp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class MapStyleStateResolutionTest {

    @Test
    fun resolveOnlineStyleSelection_prefersSavedStyleId() {
        val resolved = resolveOnlineStyleSelection(emptyList(), preferredStyleId = "satellite")

        assertNotNull(resolved)
        assertEquals("satellite", resolved?.styleId)
        assertEquals("satellite", com.example.mapapp.utils.getStyleIdFromURL(resolved?.styleUri))
    }

    @Test
    fun resolveOnlineStyleSelection_fallsBackToFirstStyle() {
        val styles = listOf(
            MapStyle("topographic", "Topographic"),
            MapStyle("satellite", "Satellite"),
        )

        val resolved = resolveOnlineStyleSelection(styles, preferredStyleId = null)

        assertNotNull(resolved)
        assertEquals("topographic", resolved?.styleId)
        assertEquals("topographic", com.example.mapapp.utils.getStyleIdFromURL(resolved?.styleUri))
    }

    @Test
    fun resolveOnlineStyleSelection_returnsNull_whenNoCachedStylesAndNoSavedStyleId() {
        val resolved = resolveOnlineStyleSelection(emptyList(), preferredStyleId = null)

        assertNull(resolved)
    }

    @Test
    fun resolveOfflineStyleSelection_prefersMetadataStyleId_forOfflineFileUri() {
        val resolved = resolveOfflineStyleSelection(
            styleUri = "file:///data/user/0/com.example.mapapp/files/offline_styles/region_1.json",
            metadataJson = """{"style_id":"satellite"}""",
        )

        assertEquals("satellite", resolved.styleId)
        assertEquals(
            "file:///data/user/0/com.example.mapapp/files/offline_styles/region_1.json",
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
    fun resolveOfflineStyleSelection_allowsMissingStyleId_forOfflineFileUri() {
        val resolved = resolveOfflineStyleSelection(
            styleUri = "file:///data/user/0/com.example.mapapp/files/offline_styles/region_1.json",
            metadataJson = """{"region_id":"region-1"}""",
        )

        assertNull(resolved.styleId)
    }

    @Test
    fun withRequestedStyle_preservesExistingBucket_whenUriIsUnchanged() {
        val bucket = StyleStateBucket(
            selectedStyleId = "topographic",
            requestedStyleUri = "https://maps.example.com/api/tiles/styles/topographic/style.json",
            loadedStyleUri = "https://maps.example.com/api/tiles/styles/topographic/style.json",
            loadedStyleJson = """{"version":8}""",
            tileSettings = mapOf("source" to TileSource("source", "Source", false, mutableListOf())),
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
            tileSettings = mapOf("source" to TileSource("source", "Source", false, mutableListOf())),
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
}
