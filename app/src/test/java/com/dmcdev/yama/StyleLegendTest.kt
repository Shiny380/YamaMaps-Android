package com.dmcdev.yama

import androidx.compose.ui.graphics.Color
import com.dmcdev.yama.map.layer.buildColorWheelSegments
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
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
    fun parseSourceLegend_parsesColorWheelJsonObjectBody() {
        val sourceJson = JSONObject(
            """
            {
              "type": "vector",
              "legend": {
                "type": "color-wheel",
                "title": "Aspect",
                "unit": "degrees",
                "items": [
                  { "label": "N", "color": "#00FF00" },
                  { "label": "E", "color": "#FFFF00" },
                  { "label": "S", "color": "#FFA500" },
                  { "label": "W", "color": "#FF0000" }
                ]
              }
            }
            """.trimIndent()
        )

        val legend = parseSourceLegend(sourceJson) as? ColorWheelLegend

        assertNotNull(legend)
        assertEquals("color-wheel", legend?.type)
        assertEquals("Aspect", legend?.title)
        assertEquals("degrees", legend?.unit)
        assertEquals(
            listOf(
                ColorWheelLegendItem("N", "#00FF00"),
                ColorWheelLegendItem("E", "#FFFF00"),
                ColorWheelLegendItem("S", "#FFA500"),
                ColorWheelLegendItem("W", "#FF0000"),
            ),
            legend?.items,
        )
    }

    @Test
    fun parseSourceLegend_parsesColorWheelJsonStringBody() {
        val sourceJson = JSONObject(
            "{\"type\":\"vector\",\"legend\":\"{\\\"type\\\":\\\"color-wheel\\\",\\\"title\\\":\\\"Aspect\\\",\\\"items\\\":[{\\\"label\\\":\\\"N\\\",\\\"color\\\":\\\"#00FF00\\\"},{\\\"label\\\":\\\"S\\\",\\\"color\\\":\\\"#FF0000\\\"}]}\"}"
        )

        val legend = parseSourceLegend(sourceJson) as? ColorWheelLegend

        assertNotNull(legend)
        assertEquals(
            listOf(
                ColorWheelLegendItem("N", "#00FF00"),
                ColorWheelLegendItem("S", "#FF0000"),
            ),
            legend?.items,
        )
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
    fun parseSourceLegend_returnsNullForColorWheelWithTooFewItems() {
        val sourceJson = JSONObject(
            """
            {
              "type": "vector",
              "legend": {
                "type": "color-wheel",
                "title": "Aspect",
                "items": [
                  { "label": "N", "color": "#00FF00" }
                ]
              }
            }
            """.trimIndent()
        )

        val legend = parseSourceLegend(sourceJson)

        assertNull(legend)
    }

    @Test
    fun parseSourceLegend_returnsNullForColorWheelWithTooManyItems() {
        val sourceJson = JSONObject(
            """
            {
              "type": "vector",
              "legend": {
                "type": "color-wheel",
                "title": "Aspect",
                "items": [
                  { "label": "1", "color": "#111111" },
                  { "label": "2", "color": "#222222" },
                  { "label": "3", "color": "#333333" },
                  { "label": "4", "color": "#444444" },
                  { "label": "5", "color": "#555555" },
                  { "label": "6", "color": "#666666" },
                  { "label": "7", "color": "#777777" },
                  { "label": "8", "color": "#888888" },
                  { "label": "9", "color": "#999999" }
                ]
              }
            }
            """.trimIndent()
        )

        val legend = parseSourceLegend(sourceJson)

        assertNull(legend)
    }

    @Test
    fun parseSourceLegend_returnsNullForColorWheelWithoutTitle() {
        val sourceJson = JSONObject(
            """
            {
              "type": "vector",
              "legend": {
                "type": "color-wheel",
                "items": [
                  { "label": "N", "color": "#00FF00" },
                  { "label": "S", "color": "#FF0000" }
                ]
              }
            }
            """.trimIndent()
        )

        val legend = parseSourceLegend(sourceJson)

        assertNull(legend)
    }

    @Test
    fun parseSourceLegend_returnsNullForColorWheelWithInvalidItem() {
        val sourceJson = JSONObject(
            """
            {
              "type": "vector",
              "legend": {
                "type": "color-wheel",
                "title": "Aspect",
                "items": [
                  { "label": "N", "color": "#00FF00" },
                  { "label": "", "color": "#FF0000" }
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
    fun shouldShowMapboxLogo_returnsTrueWhenVisibleSourceUsesMapboxProvider() {
        val tileSources = mapOf(
            "mapbox-satellite" to TileSource(
                id = "mapbox-satellite",
                label = "Mapbox Satellite",
                layers = mutableListOf(LayerProps("satellite-layer")),
                provider = "mapbox",
            ),
            "roads" to TileSource(
                id = "roads",
                label = "Roads",
                layers = mutableListOf(LayerProps("roads-layer")),
            ),
        )
        val layerGroups = mapOf(
            "satellite" to LayerGroup(
                id = "satellite",
                label = "Satellite",
                layers = mutableListOf(LayerProps("satellite-layer")),
                visible = true,
            ),
            "roads" to LayerGroup(
                id = "roads",
                label = "Roads",
                layers = mutableListOf(LayerProps("roads-layer")),
                visible = false,
            ),
        )

        assertTrue(shouldShowMapboxLogo(tileSources, layerGroups))
    }

    @Test
    fun shouldShowMapboxLogo_returnsFalseWhenMapboxSourceIsHidden() {
        val tileSources = mapOf(
            "mapbox-satellite" to TileSource(
                id = "mapbox-satellite",
                label = "Mapbox Satellite",
                layers = mutableListOf(LayerProps("satellite-layer")),
                provider = "mapbox",
            )
        )
        val layerGroups = mapOf(
            "satellite" to LayerGroup(
                id = "satellite",
                label = "Satellite",
                layers = mutableListOf(LayerProps("satellite-layer")),
                visible = false,
            )
        )

        assertFalse(shouldShowMapboxLogo(tileSources, layerGroups))
    }

    @Test
    fun selectFirstVisibleLegend_returnsFirstLegendOnly() {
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

        val selectedLegend = selectFirstVisibleLegend(visibleSourceLegends)

        assertSame(firstLegend, selectedLegend)
    }

    @Test
    fun selectFirstVisibleLegend_returnsColorWheelWhenListedFirst() {
        val firstLegend = ColorWheelLegend(
            title = "Aspect",
            items = listOf(
                ColorWheelLegendItem("N", "#00FF00"),
                ColorWheelLegendItem("S", "#FF0000"),
            ),
        )
        val secondLegend = ColorScaleLegend(
            title = "Slope Angle",
            items = listOf(ColorScaleLegendItem("20-29", "#00FF00")),
        )
        val visibleSourceLegends = listOf(
            TileSource(
                id = "aspect",
                label = "Aspect",
                layers = mutableListOf(LayerProps("aspect-layer")),
                legend = firstLegend,
            ),
            TileSource(
                id = "slope",
                label = "Slope",
                layers = mutableListOf(LayerProps("slope-layer")),
                legend = secondLegend,
            ),
        )

        val selectedLegend = selectFirstVisibleLegend(visibleSourceLegends)

        assertSame(firstLegend, selectedLegend)
    }

    @Test
    fun buildColorWheelSegments_returnsClockwiseEqualSegments() {
        val segments = buildColorWheelSegments(
            listOf(
                ColorWheelLegendItem("N", "#00FF00"),
                ColorWheelLegendItem("E", "#FFFF00"),
                ColorWheelLegendItem("S", "#FFA500"),
                ColorWheelLegendItem("W", "#FF0000"),
            )
        )

        assertEquals(4, segments.size)
        assertEquals("N", segments[0].item.label)
        assertEquals(-135f, segments[0].startAngle)
        assertEquals(90f, segments[0].sweepAngle)
        assertEquals(-90f, segments[0].midAngle)
        assertEquals("E", segments[1].item.label)
        assertEquals(-45f, segments[1].startAngle)
        assertEquals("S", segments[2].item.label)
        assertEquals(45f, segments[2].startAngle)
        assertEquals("W", segments[3].item.label)
        assertEquals(135f, segments[3].startAngle)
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
