package com.dmcdev.yama.map.layer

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
}
