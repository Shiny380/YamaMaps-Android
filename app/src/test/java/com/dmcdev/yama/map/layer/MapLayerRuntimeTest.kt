package com.dmcdev.yama.map.layer

import com.dmcdev.yama.subscriptions.EntitlementAccessLevel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MapLayerRuntimeTest {

    @Test
    fun parseStyleJson_readsAvoidOverlapFlag() {
        val styleJson = """
            {
              "version": 8,
              "sources": {
                "slope": {
                  "type": "vector"
                },
                "aspect-source": {
                  "type": "vector"
                }
              },
              "layer-groups": {
                "slope-angle": {
                  "label": "Slope Angle",
                  "avoid_overlap": true,
                  "layers": ["slope-angle"]
                },
                "aspect": {
                  "label": "Aspect",
                  "layers": ["aspect"]
                }
              },
              "layers": [
                {
                  "id": "slope-angle",
                  "type": "fill",
                  "source": "slope"
                },
                {
                  "id": "aspect",
                  "type": "fill",
                  "source": "aspect-source"
                }
              ]
            }
        """.trimIndent()

        val parsedGroups = parseStyleJson(styleJson).second

        assertTrue(parsedGroups.getValue("slope-angle").avoidOverlap)
        assertFalse(parsedGroups.getValue("aspect").avoidOverlap)
    }

    @Test
    fun parseStyleJson_ordersLayerGroupsByDisplayOrder() {
        val styleJson = """
            {
              "version": 8,
              "sources": {},
              "layer-groups": {
                "zulu": {
                  "label": "Zulu",
                  "layers": []
                },
                "charlie": {
                  "label": "Charlie",
                  "display_order": 2,
                  "layers": []
                },
                "alpha": {
                  "label": "Alpha",
                  "display_order": 1,
                  "layers": []
                },
                "bravo": {
                  "label": "Bravo",
                  "display_order": 2,
                  "layers": []
                }
              },
              "layers": []
            }
        """.trimIndent()

        val parsedGroups = parseStyleJson(styleJson).second

        assertEquals(listOf("alpha", "bravo", "charlie", "zulu"), parsedGroups.keys.toList())
        assertEquals(1, parsedGroups.getValue("alpha").displayOrder)
    }

    @Test
    fun parseStyleJson_retainsRasterDemSourceWithoutLayers() {
        val styleJson = """
            {
              "version": 8,
              "sources": {
                "terrain-dem": {
                  "type": "raster-dem",
                  "url": "mbtiles://{terrainrgb}"
                },
                "roads": {
                  "type": "vector"
                }
              },
              "layer-groups": {
                "roads": {
                  "label": "Roads",
                  "layers": ["roads-line"]
                }
              },
              "layers": [
                {
                  "id": "roads-line",
                  "type": "line",
                  "source": "roads"
                }
              ]
            }
        """.trimIndent()

        val parsedSources = parseStyleJson(styleJson).first

        assertEquals("raster-dem", parsedSources.getValue("terrain-dem").type)
        assertTrue(parsedSources.containsKey("terrain-dem"))
        assertEquals("vector", parsedSources.getValue("roads").type)
    }

    @Test
    fun parseStyleJson_filtersUnusedNonDemSource() {
        val styleJson = """
            {
              "version": 8,
              "sources": {
                "terrain-dem": {
                  "type": "raster-dem",
                  "url": "mbtiles://{terrainrgb}"
                },
                "unused-vector": {
                  "type": "vector"
                }
              },
              "layer-groups": {
                "empty": {
                  "label": "Empty",
                  "layers": []
                }
              },
              "layers": []
            }
        """.trimIndent()

        val parsedSources = parseStyleJson(styleJson).first

        assertTrue(parsedSources.containsKey("terrain-dem"))
        assertNull(parsedSources["unused-vector"])
    }

    @Test
    fun parseStyleJson_usesOptionalCustomSourceLabelsWithFormatterFallback() {
        val styleJson = """
            {
              "version": 8,
              "sources": {
                "terrain-rgb": {
                  "type": "raster-dem"
                },
                "mapbox-satellite": {
                  "type": "raster"
                },
                "base_map": {
                  "type": "vector"
                }
              },
              "source-labels": {
                "terrain-rgb": "Terrain",
                "mapbox-satellite": "Satellite"
              },
              "layer-groups": {
                "satellite": {
                  "label": "Satellite",
                  "layers": ["satellite-layer"]
                },
                "base": {
                  "label": "Base",
                  "layers": ["base-layer"]
                }
              },
              "layers": [
                {
                  "id": "satellite-layer",
                  "type": "raster",
                  "source": "mapbox-satellite"
                },
                {
                  "id": "base-layer",
                  "type": "line",
                  "source": "base_map"
                }
              ]
            }
        """.trimIndent()

        val parsedSources = parseStyleJson(styleJson).first

        assertEquals("Terrain", parsedSources.getValue("terrain-rgb").label)
        assertEquals("Satellite", parsedSources.getValue("mapbox-satellite").label)
        assertEquals("Base Map", parsedSources.getValue("base_map").label)
    }

    @Test
    fun parseStyleJson_sourceLabelsObjectIsOptionalAndInvalidLabelsFallBack() {
        val styleWithoutLabels = """
            {
              "version": 8,
              "sources": {
                "terrain-rgb": {
                  "type": "raster-dem"
                }
              },
              "layers": []
            }
        """.trimIndent()
        val styleWithInvalidLabels = """
            {
              "version": 8,
              "sources": {
                "terrain-rgb": {
                  "type": "raster-dem"
                }
              },
              "source-labels": {
                "terrain-rgb": "   "
              },
              "layers": []
            }
        """.trimIndent()

        assertEquals(
            "Terrain Rgb",
            parseStyleJson(styleWithoutLabels).first.getValue("terrain-rgb").label,
        )
        assertEquals(
            "Terrain Rgb",
            parseStyleJson(styleWithInvalidLabels).first.getValue("terrain-rgb").label,
        )
    }

    @Test
    fun parseStyleJson_readsSourceProviderMetadata() {
        val styleJson = """
            {
              "version": 8,
              "sources": {
                "mapbox-satellite": {
                  "type": "raster",
                  "metadata": {
                    "provider": "mapbox"
                  }
                }
              },
              "layer-groups": {
                "satellite": {
                  "label": "Satellite",
                  "layers": ["satellite-layer"]
                }
              },
              "layers": [
                {
                  "id": "satellite-layer",
                  "type": "raster",
                  "source": "mapbox-satellite"
                }
              ]
            }
        """.trimIndent()

        val parsedSources = parseStyleJson(styleJson).first

        assertEquals("mapbox", parsedSources.getValue("mapbox-satellite").provider)
    }

    @Test
    fun parseStyleJson_preservesLockedGroupMetadataWhenLayersAreFilteredOut() {
        val styleJson = """
            {
              "version": 8,
              "sources": {
                "base": {
                  "type": "vector"
                }
              },
              "layer-groups": {
                "free": {
                  "label": "Free",
                  "layers": ["free-fill"]
                },
                "satellite": {
                  "label": "Satellite",
                  "access": "pro",
                  "layers": ["satellite-fill"]
                }
              },
              "layers": [
                {
                  "id": "free-fill",
                  "type": "fill",
                  "source": "base"
                }
              ]
            }
        """.trimIndent()

        val parsedGroups = parseStyleJson(styleJson).second

        assertTrue(parsedGroups.containsKey("satellite"))
        assertEquals(EntitlementAccessLevel.PRO, parsedGroups.getValue("satellite").access)
        assertTrue(parsedGroups.getValue("satellite").layers.isEmpty())
        assertFalse(parsedGroups.getValue("satellite").visible)
    }
}
