package com.dmcdev.yama.map.featureTypel

import com.dmcdev.yama.LayerGroup
import com.dmcdev.yama.LayerProps
import com.dmcdev.yama.MapViewModel
import com.dmcdev.yama.map.layer.updateLayerGroups
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MapSessionHelpersTest {

    @Test
    fun resolveLayerOverrideKey_prefersStyleId_andScopesByMapKey() {
        val resolved = resolveLayerOverrideKey(
            mapOpenKey = "online:kosciuszko",
            styleId = "topographic",
            styleUri = "https://dmcdev.yamayles/topographic.json",
        )

        assertEquals("online:kosciuszko|topographic", resolved)
    }

    @Test
    fun resolveLayerOverrideKey_fallsBackToStyleUri_whenStyleIdMissing() {
        val resolved = resolveLayerOverrideKey(
            mapOpenKey = "offline:download-1",
            styleId = null,
            styleUri = "file:///data/user/0/com.dmcdev.yama/files/style.json",
        )

        assertEquals(
            "offline:download-1|file:///data/user/0/com.dmcdev.yama/files/style.json",
            resolved
        )
    }

    @Test
    fun resolveLayerOverrideKey_returnsNull_whenMapKeyOrStyleKeyMissing() {
        assertNull(
            resolveLayerOverrideKey(
                mapOpenKey = null,
                styleId = "topographic",
                styleUri = null,
            )
        )
        assertNull(
            resolveLayerOverrideKey(
                mapOpenKey = "online:kosciuszko",
                styleId = null,
                styleUri = null,
            )
        )
    }

    @Test
    fun shouldRestoreSavedCamera_onlyRestoresForSameMapWithSavedCamera() {
        val savedCamera = SavedMapCamera(
            latitude = -36.5,
            longitude = 148.2,
            zoom = 10.5,
            bearing = 25.0,
            tilt = 15.0,
        )

        assertTrue(
            shouldRestoreSavedCamera(
                previousMapOpenKey = "online:kosciuszko",
                nextMapOpenKey = "online:kosciuszko",
                savedCamera = savedCamera,
            )
        )
        assertFalse(
            shouldRestoreSavedCamera(
                previousMapOpenKey = "online:kosciuszko",
                nextMapOpenKey = "offline:download-1",
                savedCamera = savedCamera,
            )
        )
        assertFalse(
            shouldRestoreSavedCamera(
                previousMapOpenKey = "online:kosciuszko",
                nextMapOpenKey = "online:kosciuszko",
                savedCamera = null,
            )
        )
    }

    @Test
    fun mergeLayerGroupOverrides_appliesMatchingOverrides_withoutMutatingOriginalGroups() {
        val originalLayers = mutableListOf(LayerProps("layer-a"))
        val parsedGroups = mapOf(
            "roads" to LayerGroup(
                id = "roads",
                label = "Roads",
                visible = true,
                opacity = 0.6f,
                layers = originalLayers,
            ),
            "water" to LayerGroup(
                id = "water",
                label = "Water",
                visible = false,
                opacity = 0.4f,
                layers = mutableListOf(LayerProps("layer-b")),
            ),
        )
        val overrides = mapOf(
            "roads" to LayerGroupOverride(visible = false, opacity = 0.2f),
        )

        val merged = mergeLayerGroupOverrides(parsedGroups, overrides)

        assertEquals(false, merged.getValue("roads").visible)
        assertEquals(0.2f, merged.getValue("roads").opacity)
        assertEquals(false, merged.getValue("water").visible)
        assertEquals(0.4f, merged.getValue("water").opacity)
        assertNotSame(parsedGroups.getValue("roads").layers, merged.getValue("roads").layers)
        assertEquals(listOf(LayerProps("layer-a")), merged.getValue("roads").layers)
        assertEquals(listOf(LayerProps("layer-a")), originalLayers)
    }

    @Test
    fun updateLayerGroups_updatesMatchingGroup_withoutMutatingOriginalLayers() {
        val originalLayers = mutableListOf(LayerProps("layer-a"))
        val currentGroups = mapOf(
            "roads" to LayerGroup(
                id = "roads",
                label = "Roads",
                visible = true,
                opacity = 0.6f,
                layers = originalLayers,
            ),
            "water" to LayerGroup(
                id = "water",
                label = "Water",
                visible = false,
                opacity = 0.4f,
                layers = mutableListOf(LayerProps("layer-b")),
            ),
        )

        val updated = updateLayerGroups(currentGroups, "roads") {
            it.copy(visible = false, opacity = 0.2f)
        }

        assertEquals(false, updated.getValue("roads").visible)
        assertEquals(0.2f, updated.getValue("roads").opacity)
        assertEquals(false, updated.getValue("water").visible)
        assertEquals(0.4f, updated.getValue("water").opacity)
        assertNotSame(currentGroups.getValue("roads").layers, updated.getValue("roads").layers)
        assertEquals(listOf(LayerProps("layer-a")), updated.getValue("roads").layers)
        assertEquals(listOf(LayerProps("layer-a")), originalLayers)
    }

    @Test
    fun updateLayerGroups_returnsOriginalMap_whenGroupMissing() {
        val currentGroups = mapOf(
            "roads" to LayerGroup(
                id = "roads",
                label = "Roads",
                layers = mutableListOf(LayerProps("layer-a")),
            ),
        )

        val updated = updateLayerGroups(currentGroups, "water") { it.copy(visible = false) }

        assertTrue(updated === currentGroups)
    }

    @Test
    fun encodeAndDecodeSavedCameras_roundTripsCameraState() {
        val encoded = MapViewModel.encodeSavedCameras(
            mapOf(
                "online:kosciuszko" to SavedMapCamera(
                    latitude = -36.4560494,
                    longitude = 148.2636783,
                    zoom = 9.25,
                    bearing = 45.0,
                    tilt = 12.5,
                ),
                "offline:download-1" to SavedMapCamera(
                    latitude = -35.8,
                    longitude = 148.1,
                    zoom = 11.0,
                    bearing = 0.0,
                    tilt = 0.0,
                ),
            )
        )

        val decoded = MapViewModel.decodeSavedCameras(encoded)

        assertEquals(2, decoded.size)
        assertEquals(
            SavedMapCamera(
                latitude = -36.4560494,
                longitude = 148.2636783,
                zoom = 9.25,
                bearing = 45.0,
                tilt = 12.5,
            ),
            decoded.getValue("online:kosciuszko"),
        )
        assertEquals(
            SavedMapCamera(
                latitude = -35.8,
                longitude = 148.1,
                zoom = 11.0,
                bearing = 0.0,
                tilt = 0.0,
            ),
            decoded.getValue("offline:download-1"),
        )
    }

    @Test
    fun encodeAndDecodeSavedCameras_returnsEmptyMap_forBlankInput() {
        assertTrue(MapViewModel.decodeSavedCameras(null).isEmpty())
        assertTrue(MapViewModel.decodeSavedCameras("").isEmpty())
    }

    @Test
    fun encodeAndDecodeLayerOverridesByKey_roundTripsNestedOverrides() {
        val encoded = MapViewModel.encodeLayerOverridesByKey(
            mapOf(
                "online:kosciuszko|topographic" to mapOf(
                    "roads" to LayerGroupOverride(visible = false, opacity = 0.25f),
                    "water" to LayerGroupOverride(visible = true, opacity = null),
                ),
                "offline:download-1|file:///style.json" to mapOf(
                    "contours" to LayerGroupOverride(visible = null, opacity = 0.8f),
                ),
            )
        )

        val decoded = MapViewModel.decodeLayerOverridesByKey(encoded)

        assertEquals(2, decoded.size)
        assertEquals(
            LayerGroupOverride(visible = false, opacity = 0.25f),
            decoded.getValue("online:kosciuszko|topographic").getValue("roads"),
        )
        assertEquals(
            LayerGroupOverride(visible = true, opacity = null),
            decoded.getValue("online:kosciuszko|topographic").getValue("water"),
        )
        assertEquals(
            LayerGroupOverride(visible = null, opacity = 0.8f),
            decoded.getValue("offline:download-1|file:///style.json").getValue("contours"),
        )
    }

    @Test
    fun encodeAndDecodeLayerOverridesByKey_returnsEmptyMap_forBlankInput() {
        assertTrue(MapViewModel.decodeLayerOverridesByKey(null).isEmpty())
        assertTrue(MapViewModel.decodeLayerOverridesByKey("").isEmpty())
    }

    @Test
    fun encodeAndDecodeAllowLayeringByKey_roundTripsSavedSelectionMode() {
        val encoded = MapViewModel.encodeAllowLayeringByKey(
            mapOf(
                "online:kosciuszko|topographic" to true,
                "offline:download-1|file:///style.json" to false,
            )
        )

        val decoded = MapViewModel.decodeAllowLayeringByKey(encoded)

        assertEquals(
            mapOf(
                "online:kosciuszko|topographic" to true,
                "offline:download-1|file:///style.json" to false,
            ),
            decoded,
        )
    }

    @Test
    fun encodeAndDecodeAllowLayeringByKey_returnsEmptyMap_forBlankInput() {
        assertTrue(MapViewModel.decodeAllowLayeringByKey(null).isEmpty())
        assertTrue(MapViewModel.decodeAllowLayeringByKey("").isEmpty())
    }
}
