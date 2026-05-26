package com.dmcdev.yama.offline

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MapRegionProvidersTest {

    @Test
    fun buildAvailableRegionsRoot_wrapsProvidersAsSyntheticNodes() {
        val providers = listOf(
            MapRegionProvider(
                id = "yama_maps",
                name = "Yama Maps",
                navRegions = listOf(
                    NavRegion(
                        id = "kosciuszko",
                        name = "Kosciuszko",
                        bounds = null,
                    )
                ),
            )
        )

        val root = buildAvailableRegionsRoot(providers)

        assertEquals("Regions", root.name)
        assertEquals(1, root.subRegions.size)
        assertEquals("__provider__yama_maps", root.subRegions.single().id)
        assertEquals("Yama Maps", root.subRegions.single().name)
        assertEquals("Kosciuszko", root.subRegions.single().subRegions.single().name)
    }

    @Test
    fun parseMapRegionProviders_defaultsProviderNameToId() {
        val providers = parseMapRegionProviders(
            JSONObject(
                """
                {
                  "mapbox": {
                    "nav_regions": []
                  }
                }
                """.trimIndent()
            )
        )

        assertEquals(1, providers.size)
        assertEquals("mapbox", providers.single().name)
    }

    @Test
    fun parseMapRegionProviders_keepsUnavailableLeafWithoutBounds() {
        val providers = parseMapRegionProviders(
            JSONObject(
                """
                {
                  "mapbox": {
                    "name": "Mapbox",
                    "nav_regions": [
                      {
                        "name": "World",
                        "available": false,
                        "subRegions": []
                      }
                    ]
                  }
                }
                """.trimIndent()
            )
        )

        val region = providers.single().navRegions.single()
        assertEquals(false, region.available)
        assertNull(region.bounds)
    }
}
