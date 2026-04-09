package com.example.mapapp

import androidx.compose.ui.graphics.Color
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

class StyleLegendTest {

    @Test
    fun parseSourceLegend_parsesJsonStringBody() {
        val sourceJson = JSONObject(
            "{\"type\":\"vector\",\"legend\":\"{\\\"type\\\":\\\"color-scale\\\",\\\"title\\\":\\\"Slope Angle\\\",\\\"unit\\\":\\\"degrees\\\",\\\"items\\\":[{\\\"label\\\":\\\"20-29\\\",\\\"color\\\":\\\"#00FF00\\\"}]}\"}"
        )

        val legend = parseSourceLegend(sourceJson) as? ColorScaleLegend

        assertNotNull(legend)
        assertEquals("color-scale", legend?.type)
        assertEquals("Slope Angle", legend?.title)
        assertEquals("degrees", legend?.unit)
        assertEquals(listOf(ColorScaleLegendItem("20-29", "#00FF00")), legend?.items)
    }

    @Test
    fun parseSourceLegend_parsesJsonObjectBody() {
        val sourceJson = JSONObject(
            """
            {
              "type": "vector",
              "legend": {
                "type": "color-scale",
                "title": "Slope Angle",
                "items": [
                  { "label": "30-39", "color": "#FFFF00" }
                ]
              }
            }
            """.trimIndent()
        )

        val legend = parseSourceLegend(sourceJson) as? ColorScaleLegend

        assertNotNull(legend)
        assertEquals("Slope Angle", legend?.title)
        assertEquals(listOf(ColorScaleLegendItem("30-39", "#FFFF00")), legend?.items)
    }

    @Test
    fun parseSourceLegend_acceptsColourScaleAlias() {
        val sourceJson = JSONObject(
            """
            {
              "type": "vector",
              "legend": {
                "type": "colour-scale",
                "title": "Slope Angle",
                "items": [
                  { "label": "40-49", "color": "#FFA500" }
                ]
              }
            }
            """.trimIndent()
        )

        val legend = parseSourceLegend(sourceJson) as? ColorScaleLegend

        assertNotNull(legend)
        assertEquals("color-scale", legend?.type)
    }

    @Test
    fun parseSourceLegend_returnsNullForMalformedJsonString() {
        val sourceJson = JSONObject("""{"type":"vector","legend":"{bad json"}""")

        val legend = parseSourceLegend(sourceJson)

        assertNull(legend)
    }

    @Test
    fun parseSourceLegend_returnsNullForUnsupportedType() {
        val sourceJson = JSONObject(
            """
            {
              "type": "vector",
              "legend": {
                "type": "normal",
                "title": "Slope Angle",
                "items": [
                  { "label": "40-49", "color": "#FFA500" }
                ]
              }
            }
            """.trimIndent()
        )

        val legend = parseSourceLegend(sourceJson)

        assertNull(legend)
    }

    @Test
    fun resolveVisibleSourceLegends_returnsVisibleLegendSourcesOnly() {
        val visibleLegend = ColorScaleLegend(
            title = "Slope Angle",
            items = listOf(ColorScaleLegendItem("20-29", "#00FF00")),
        )
        val hiddenLegend = ColorScaleLegend(
            title = "Aspect",
            items = listOf(ColorScaleLegendItem("North", "#0000FF")),
        )
        val tileSources = linkedMapOf(
            "slope" to TileSource(
                id = "slope",
                label = "Slope",
                layers = mutableListOf(LayerProps("slope-layer")),
                legend = visibleLegend,
            ),
            "aspect" to TileSource(
                id = "aspect",
                label = "Aspect",
                layers = mutableListOf(LayerProps("aspect-layer")),
                legend = hiddenLegend,
            ),
            "roads" to TileSource(
                id = "roads",
                label = "Roads",
                layers = mutableListOf(LayerProps("roads-layer")),
                legend = null,
            ),
        )
        val layerGroups = mapOf(
            "visible" to LayerGroup(
                id = "visible",
                label = "Visible",
                layers = mutableListOf(LayerProps("slope-layer"), LayerProps("roads-layer")),
                visible = true,
            ),
            "hidden" to LayerGroup(
                id = "hidden",
                label = "Hidden",
                layers = mutableListOf(LayerProps("aspect-layer")),
                visible = false,
            ),
        )

        val visibleLegends = resolveVisibleSourceLegends(tileSources, layerGroups)

        assertEquals(listOf(tileSources.getValue("slope")), visibleLegends)
    }

    @Test
    fun resolveVisibleSourceLegends_deduplicatesSourcesAcrossVisibleGroups() {
        val legend = ColorScaleLegend(
            title = "Slope Angle",
            items = listOf(ColorScaleLegendItem("50-59", "#FF0000")),
        )
        val source = TileSource(
            id = "slope",
            label = "Slope",
            layers = mutableListOf(LayerProps("slope-a"), LayerProps("slope-b")),
            legend = legend,
        )
        val layerGroups = mapOf(
            "a" to LayerGroup(
                id = "a",
                label = "A",
                layers = mutableListOf(LayerProps("slope-a")),
                visible = true,
            ),
            "b" to LayerGroup(
                id = "b",
                label = "B",
                layers = mutableListOf(LayerProps("slope-b")),
                visible = true,
            ),
        )

        val visibleLegends = resolveVisibleSourceLegends(mapOf("slope" to source), layerGroups)

        assertEquals(listOf(source), visibleLegends)
    }

    @Test
    fun selectFirstVisibleColorScaleLegend_returnsFirstColorScaleLegendOnly() {
        val firstLegend = ColorScaleLegend(
            title = "Slope Angle",
            items = listOf(ColorScaleLegendItem("20-29", "#00FF00")),
        )
        val secondLegend = ColorScaleLegend(
            title = "Aspect",
            items = listOf(ColorScaleLegendItem("North", "#0000FF")),
        )
        val visibleSourceLegends = listOf(
            TileSource(
                id = "slope",
                label = "Slope",
                layers = mutableListOf(LayerProps("slope-layer")),
                legend = firstLegend,
            ),
            TileSource(
                id = "aspect",
                label = "Aspect",
                layers = mutableListOf(LayerProps("aspect-layer")),
                legend = secondLegend,
            ),
        )

        val selectedLegend = selectFirstVisibleColorScaleLegend(visibleSourceLegends)

        assertSame(firstLegend, selectedLegend)
    }

    @Test
    fun parseLegendColor_parsesRgbHexValues() {
        val parsedColor = parseLegendColor("#FFA500")

        assertEquals(Color(0xFFFFA500), parsedColor)
    }

    @Test
    fun parseLegendColor_returnsNullForInvalidValues() {
        val parsedColor = parseLegendColor("orange")

        assertNull(parsedColor)
    }

    @Test
    fun legendTextColor_returnsDarkTextForLightBackground() {
        val textColor = legendTextColor(Color(0xFFFFFF00))

        assertEquals(Color.Black, textColor)
    }

    @Test
    fun legendTextColor_returnsLightTextForDarkBackground() {
        val textColor = legendTextColor(Color(0xFF323232))

        assertEquals(Color.White, textColor)
    }
}
