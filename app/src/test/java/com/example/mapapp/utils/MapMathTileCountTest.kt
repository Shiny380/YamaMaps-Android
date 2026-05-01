package com.example.mapapp.utils

import com.example.mapapp.LayerProps
import com.example.mapapp.TileSource
import com.example.mapapp.TilesetEnabled
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.maplibre.android.geometry.LatLngBounds

class MapMathTileCountTest {

    @Test
    fun calculateTileCount_countsEnabledSourcesPlusBaseSource() {
        val bounds = LatLngBounds.from(10.0, 10.0, -10.0, -10.0)
        val tilesSelected = listOf(
            TilesetEnabled(tileSource = tileSource("roads"), enabled = true),
            TilesetEnabled(tileSource = tileSource("contours"), enabled = true),
            TilesetEnabled(tileSource = tileSource("terrain"), enabled = false),
        )

        assertEquals(3, calculateTileCount(bounds, 0, 0, tilesSelected))
    }

    @Test
    fun isOfflineRegionTileCountOverLimit_returnsTrueOnlyAboveLimit() {
        assertFalse(
            isOfflineRegionTileCountOverLimit(
                tileCount = 5000,
                maxOfflineRegionTileCount = 5000
            )
        )
        assertTrue(
            isOfflineRegionTileCountOverLimit(
                tileCount = 5001,
                maxOfflineRegionTileCount = 5000
            )
        )
    }

    private fun tileSource(id: String) = TileSource(
        id = id,
        label = id,
        layers = mutableListOf(LayerProps(id = "$id-layer")),
    )
}
