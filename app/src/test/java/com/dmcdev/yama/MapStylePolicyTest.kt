package com.dmcdev.yama

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MapStylePolicyTest {
    @Test
    fun parseOfflineRegionMetadata_readsKnownFields() {
        val metadata = parseOfflineRegionMetadata(
            """{"region_id":"r1","source_region_id":"src","source_region_name":"Snowy","user_label":"Mine","style_id":"style-1"}""",
        )

        assertEquals("r1", metadata.regionId)
        assertEquals("src", metadata.sourceRegionId)
        assertEquals("Snowy", metadata.sourceRegionName)
        assertEquals("Mine", metadata.userLabel)
        assertEquals("style-1", metadata.styleId)
    }

    @Test
    fun parseOfflineRegionMetadata_handlesEscapedValues() {
        val metadata = parseOfflineRegionMetadata(
            """{"source_region_name":"Snowy \"Mountains\"","user_label":"Path \\ Camp","style_id":"style-1"}""",
        )

        assertEquals("Snowy \"Mountains\"", metadata.sourceRegionName)
        assertEquals("Path \\ Camp", metadata.userLabel)
        assertEquals("style-1", metadata.styleId)
    }

    @Test
    fun parseOfflineRegionMetadata_returnsEmptyMetadataForMalformedJson() {
        val metadata = parseOfflineRegionMetadata("{bad json")

        assertEquals(OfflineRegionMetadata(), metadata)
    }

    @Test
    fun renameOfflineRegionMetadataUserLabel_updatesOnlyUserLabel() {
        val renamedMetadata = renameOfflineRegionMetadataUserLabel(
            """{"region_id":"r1","source_region_id":"src","source_region_name":"Snowy","user_label":"Old","style_id":"style-1","is_hidden":false}""",
            "New Name",
        )
        val json = JSONObject(renamedMetadata ?: error("Expected renamed metadata"))

        assertEquals("r1", json.getString("region_id"))
        assertEquals("src", json.getString("source_region_id"))
        assertEquals("Snowy", json.getString("source_region_name"))
        assertEquals("New Name", json.getString("user_label"))
        assertEquals("style-1", json.getString("style_id"))
        assertEquals(false, json.getBoolean("is_hidden"))
    }

    @Test
    fun renameOfflineRegionMetadataUserLabel_returnsNullForMalformedJson() {
        val renamedMetadata = renameOfflineRegionMetadataUserLabel("{bad json", "New Name")

        assertNull(renamedMetadata)
    }

    @Test
    fun resolveOnlineStyleSelection_prefersExistingPreferredStyle() {
        val selection = resolveOnlineStyleSelection(
            baseMapStyles = listOf(
                MapStyle("a", "A"),
                MapStyle("b", "B"),
            ),
            onlineRegion = null,
            preferredStyleId = "b",
        )

        assertEquals("b", selection?.styleId)
        assertTrue(selection?.styleUri?.contains("b") == true)
    }

    @Test
    fun resolveOnlineStyleSelection_returnsNullWhenNoStylesAndNoPreference() {
        assertNull(resolveOnlineStyleSelection(emptyList(), null, null))
    }

    @Test
    fun resolveAvailableBaseMapStyles_filtersByRegionOrder() {
        val availableStyles = resolveAvailableBaseMapStyles(
            baseMapStyles = listOf(
                MapStyle("basic", "Basic"),
                MapStyle("terrain", "Terrain"),
                MapStyle("satellite", "Satellite"),
            ),
            onlineRegion = com.dmcdev.yama.offline.NavRegion(
                id = "region-1",
                name = "Region 1",
                bounds = org.maplibre.android.geometry.LatLngBounds.from(1.0, 2.0, 0.0, -1.0),
                availableStyleIds = listOf("terrain", "basic", "missing"),
                defaultStyleId = "terrain",
            ),
        )

        assertEquals(listOf("terrain", "basic"), availableStyles.map(MapStyle::id))
    }

    @Test
    fun resolveOfflineStyleSelection_prefersMetadataStyleId() {
        val selection = resolveOfflineStyleSelection(
            styleUri = "https://maps.example.com/api/filteredstyle/satellite?source=roads",
            metadataJson = """{"style_id":"topographic"}""",
        )

        assertEquals("topographic", selection.styleId)
        assertEquals(
            "https://maps.example.com/api/filteredstyle/satellite?source=roads",
            selection.styleUri,
        )
    }

    @Test
    fun resolveOfflineStyleSelection_fallsBackToDefaultStyleWhenUriBlank() {
        val selection = resolveOfflineStyleSelection(
            styleUri = "   ",
            metadataJson = null,
        )

        assertEquals(DEFAULT_MAP_STYLE, selection.styleUri)
        assertNull(selection.styleId)
    }

    @Test
    fun resolveDefaultSelectedSourcesForOfflineDownload_usesVisibleLayerLinks() {
        val source = TileSource(
            id = "roads-src",
            label = "Roads",
            layers = mutableListOf(LayerProps("roads-layer")),
        )
        val groups = mapOf(
            "roads" to LayerGroup(
                id = "roads",
                label = "Roads",
                layers = mutableListOf(LayerProps("roads-layer")),
                visible = true,
            ),
        )

        val selected = resolveDefaultSelectedSourcesForOfflineDownload(
            tileSources = mapOf(source.id to source),
            layerGroups = groups,
        )

        assertEquals(setOf("roads-src"), selected)
    }

    @Test
    fun resolveRouteRecordingEntryGuard_matchesExpectedStates() {
        assertEquals(
            RouteRecordingEntryGuardResult.NO_ACTIVE_REGION,
            resolveRouteRecordingEntryGuard(
                hasActiveRegion = false,
                hasRecordingDraft = false,
            ),
        )
        assertEquals(
            RouteRecordingEntryGuardResult.ALLOW_EXISTING_DRAFT,
            resolveRouteRecordingEntryGuard(
                hasActiveRegion = true,
                hasRecordingDraft = true,
            ),
        )
        assertEquals(
            RouteRecordingEntryGuardResult.ALLOW_NEW_DRAFT,
            resolveRouteRecordingEntryGuard(
                hasActiveRegion = true,
                hasRecordingDraft = false,
            ),
        )
    }

    @Test
    fun resolveActiveRegionLocationValidationResult_coversBranches() {
        assertEquals(
            ActiveRegionLocationValidationResult.LOCATION_UNAVAILABLE,
            resolveActiveRegionLocationValidationResult(
                hasResolvedLocation = false,
                isUserInsideActiveRegion = false,
            ),
        )
        assertEquals(
            ActiveRegionLocationValidationResult.CANCEL_OUTSIDE_ACTIVE_REGION,
            resolveActiveRegionLocationValidationResult(
                hasResolvedLocation = true,
                isUserInsideActiveRegion = false,
            ),
        )
        assertEquals(
            ActiveRegionLocationValidationResult.CONTINUE,
            resolveActiveRegionLocationValidationResult(
                hasResolvedLocation = true,
                isUserInsideActiveRegion = true,
            ),
        )
    }
}
