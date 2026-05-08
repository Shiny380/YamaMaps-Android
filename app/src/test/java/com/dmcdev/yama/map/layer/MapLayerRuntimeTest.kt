package com.dmcdev.yama.map.layer

import org.junit.Assert.assertFalse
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
}
