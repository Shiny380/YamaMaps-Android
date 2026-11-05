package com.dmcdev.yama.map.screen

import com.dmcdev.yama.LayerProps
import com.dmcdev.yama.TileSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MapScreenStyleLoaderTest {

    @Test
    fun resolveRasterDemSourceId_returnsFirstRasterDemSource() {
        val sourceId = resolveRasterDemSourceId(
            linkedMapOf(
                "roads" to tileSource(type = "vector"),
                "terrain-dem" to tileSource(type = "raster-dem"),
                "terrain-dem-2" to tileSource(type = "raster-dem"),
            )
        )

        assertEquals("terrain-dem", sourceId)
    }

    @Test
    fun resolveRasterDemSourceId_returnsNullWhenMissing() {
        val sourceId = resolveRasterDemSourceId(
            linkedMapOf(
                "roads" to tileSource(type = "vector"),
                "imagery" to tileSource(type = "raster"),
            )
        )

        assertNull(sourceId)
    }

    @Test
    fun styleJsonIsRequiredForRemoteStyles() {
        assertTrue(isUsableLoadedStyleJson("asset://defaultstyle.json", null))
        assertFalse(isUsableLoadedStyleJson("https://example.org/styles/terrain.json", null))
        assertFalse(isUsableLoadedStyleJson("https://example.org/styles/terrain.json", ""))
        assertTrue(isUsableLoadedStyleJson("https://example.org/styles/terrain.json", "{}"))
    }

    private fun tileSource(type: String) = TileSource(
        id = type,
        label = type,
        type = type,
        layers = mutableListOf<LayerProps>(),
    )
}
