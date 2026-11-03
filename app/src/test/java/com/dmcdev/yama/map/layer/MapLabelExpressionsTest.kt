package com.dmcdev.yama.map.layer

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MapLabelExpressionsTest {
    private val expectedLayers = mapOf(
        "basic" to 7,
        "terrain" to 24,
        "mapbox-terrain" to 24,
        "satellite" to 13,
    )
    private val expectedBlocks = mapOf(
        "basic" to 7,
        "terrain" to 25,
        "mapbox-terrain" to 25,
        "satellite" to 13,
    )

    @Test
    fun allFourBackendTemplatesRecognizeEveryOptedInNamingExpression() {
        // Fixtures are snapshots of the original opted-in layers from
        // MapApp-Server/improve/i18n, including a few non-localizable layers.
        for ((styleName, expectedCount) in expectedLayers) {
            val original = fixture(styleName)
            for (mode in MapLabelDisplayMode.entries) {
                val updated = mapLabelStyleExpressions(original, mode)
                assertEquals(styleName, expectedCount, updated.layers.size)
                assertEquals(styleName, expectedBlocks.getValue(styleName),
                    updated.layers.sumOf { it.namingBlocks })
                assertTrue(styleName, updated.skippedLayerIds.isEmpty())

                val originalLayers = JSONObject(original).getJSONArray("layers")
                for (index in 0 until originalLayers.length()) {
                    val layer = originalLayers.getJSONObject(index)
                    val isMarked = layer.optJSONObject("metadata")?.opt("yama:localizable") == true
                    if (!isMarked) {
                        assertFalse(styleName, updated.layers.any { it.layerId == layer.getString("id") })
                    }
                }
            }
        }
    }

    @Test
    fun fourModesUseBothScriptsAndPreserveMissingScriptFallbacks() {
        val source = expression("basic", "poi_label")
        val both = mapOf(
            "name:nonlatin" to "白馬岳", "name:latin" to "Mount Shirouma", "name" to "Fallback"
        )
        val cases = mapOf(
            MapLabelDisplayMode.NATIVE_ENGLISH to "白馬岳\nMount Shirouma",
            MapLabelDisplayMode.ENGLISH_NATIVE to "Mount Shirouma\n白馬岳",
            MapLabelDisplayMode.NATIVE_ONLY to "白馬岳",
            MapLabelDisplayMode.ENGLISH_ONLY to "Mount Shirouma",
        )
        for ((mode, expected) in cases) {
            val updated = transformMapLabelExpression(source, mode)
            assertEquals(1, updated.namingBlocks)
            assertFalse(updated.unsupported)
            assertEquals(expected, eval(updated.expression, both))
            assertEquals("白馬岳", eval(updated.expression, both - "name:latin"))
            assertEquals("Mount Shirouma", eval(updated.expression, both - "name:nonlatin"))
            assertEquals("Fallback", eval(updated.expression, mapOf("name" to "Fallback")))
            assertEquals("Fallback", eval(updated.expression, mapOf(
                "name:nonlatin" to "", "name:latin" to "", "name" to "Fallback"
            )))
        }
    }

    @Test
    fun hikingTrailAndRouteNamesAreBothUpdatedWithoutChangingReferenceFallback() {
        val original = expression("terrain", "hiking-label")
        val input = mapOf(
            "name:nonlatin" to "登山道", "name:latin" to "Trail",
            "route_1_name:nonlatin" to "ルート", "route_1_name:latin" to "Route",
            "route_1_ref" to "R12",
        )
        for (mode in MapLabelDisplayMode.entries) {
            val updated = transformMapLabelExpression(original, mode)
            assertEquals(2, updated.namingBlocks)
            val trail = if (mode == MapLabelDisplayMode.ENGLISH_NATIVE) "Trail\n登山道"
                else if (mode == MapLabelDisplayMode.ENGLISH_ONLY) "Trail"
                else if (mode == MapLabelDisplayMode.NATIVE_ONLY) "登山道"
                else "登山道\nTrail"
            assertEquals(trail, eval(updated.expression, input))
            assertEquals("R12", eval(updated.expression, mapOf("route_1_ref" to "R12")))
            // The separate route label follows the SAME mode as the trail name.
            val routeOnly = input - "name:nonlatin" - "name:latin"
            val expectedRoute = when (mode) {
                MapLabelDisplayMode.NATIVE_ENGLISH -> "ルート\nRoute"
                MapLabelDisplayMode.ENGLISH_NATIVE -> "Route\nルート"
                MapLabelDisplayMode.NATIVE_ONLY -> "ルート"
                MapLabelDisplayMode.ENGLISH_ONLY -> "Route"
            }
            assertEquals(expectedRoute, eval(updated.expression, routeOnly))

            // Either script remains usable when the preferred script is unavailable.
            assertEquals("ルート", eval(updated.expression, mapOf(
                "route_1_name:nonlatin" to "ルート",
            )))
            assertEquals("Route", eval(updated.expression, mapOf(
                "route_1_name:latin" to "Route",
            )))
            // Preserve the route-specific fallback and outer route reference fallback.
            assertEquals("Generic route", eval(updated.expression, mapOf(
                "route_1_name" to "Generic route",
            )))
        }
    }

    @Test
    fun peakElevationFormattingAndPisteLiftFallbacksArePreserved() {
        for (style in listOf("terrain", "mapbox-terrain", "satellite")) {
            val peak = expression(style, "mountain_peak_1")
            val original = peak.toString()
            val changed = transformMapLabelExpression(peak, MapLabelDisplayMode.ENGLISH_ONLY)
            assertEquals(1, changed.namingBlocks)
            assertTrue(changed.expression.toString().contains("ele"))
            assertEquals("let", changed.expression.getString(0))
            assertEquals(original, peak.toString()) // Source remains unchanged.

            for ((id, fallback) in listOf(
                "skiing-piste-labels" to "piste:name",
                "skiing-lift-labels" to "aerialway:name",
            )) {
                val candidate = transformMapLabelExpression(expression(style, id),
                    MapLabelDisplayMode.NATIVE_ONLY)
                assertEquals(1, candidate.namingBlocks)
                assertEquals("Test fallback", eval(candidate.expression,
                    mapOf(fallback to "Test fallback")))
            }
        }
    }

    @Test
    fun unsupportedNamingBlocksLeaveEntireLayerUnchanged() {
        val original = expression("basic", "poi_label")
        val unknown = JSONArray(original.toString())
        unknown.put(5, JSONArray("""["concat",["var","latin"]]"""))
        val transformed = transformMapLabelExpression(unknown, MapLabelDisplayMode.ENGLISH_ONLY)
        assertTrue(transformed.unsupported)
        assertEquals(0, transformed.namingBlocks)
        assertEquals(unknown.toString(), transformed.expression.toString())
        assertEquals(unknown.toString(), JSONArray(unknown.toString()).toString())
    }

    @Test
    fun malformedNestedBlockDoesNotPartiallyTransformLayer() {
        val original = expression("terrain", "hiking-label")
        val unknown = JSONArray(original.toString())
        unknown.getJSONArray(4).put(5, JSONArray("""["var","latin"]"""))
        val result = transformMapLabelExpression(unknown, MapLabelDisplayMode.ENGLISH_ONLY)
        assertTrue(result.unsupported)
        assertEquals(unknown.toString(), result.expression.toString())
    }

    @Test
    fun repeatedSwitchingFromOriginalDoesNotAccumulateLineBreaks() {
        val original = expression("basic", "poi_label")
        val native = transformMapLabelExpression(original, MapLabelDisplayMode.NATIVE_ENGLISH)
        val english = transformMapLabelExpression(original, MapLabelDisplayMode.ENGLISH_NATIVE)
        val restored = transformMapLabelExpression(original, MapLabelDisplayMode.NATIVE_ENGLISH)
        assertEquals(native.expression.toString(), restored.expression.toString())
        assertEquals(original.toString(), restored.expression.toString())
        assertFalse(english.expression.toString() == restored.expression.toString())
    }

    @Test
    fun stylesWithoutLocalizableMetadataRemainUntouched() {
        val source = expression("basic", "poi_label")
        val noMetadata = JSONObject().put("layers", JSONArray().put(
            JSONObject()
                .put("id", "legacy-label")
                .put("type", "symbol")
                .put("layout", JSONObject().put("text-field", source))
        ))
        val results = mapLabelStyleExpressions(noMetadata.toString(),
            MapLabelDisplayMode.ENGLISH_ONLY)
        assertTrue(results.layers.isEmpty())
        assertTrue(results.skippedLayerIds.isEmpty())
    }

    @Test
    fun metadataMustBeExplicitlyTrueAndArbitraryLayerIdsWork() {
        val original = JSONObject(fixture("basic"))
        val layer = original.getJSONArray("layers").getJSONObject(0)
        layer.put("id", "an-entirely-new-layer-id")
        val valid = mapLabelStyleExpressions(original.toString(), MapLabelDisplayMode.ENGLISH_ONLY)
        assertTrue(valid.layers.any { it.layerId == "an-entirely-new-layer-id" })

        layer.getJSONObject("metadata").put("yama:localizable", "true")
        val unmarked = mapLabelStyleExpressions(original.toString(), MapLabelDisplayMode.ENGLISH_ONLY)
        assertFalse(unmarked.layers.any { it.layerId == "an-entirely-new-layer-id" })
    }

    private fun fixture(style: String): String =
        requireNotNull(javaClass.classLoader?.getResourceAsStream("map-label-styles/$style.json")) {
            "Missing template snapshot: $style"
        }.bufferedReader().use { it.readText() }

    private fun expression(style: String, id: String): JSONArray {
        val layers = JSONObject(fixture(style)).getJSONArray("layers")
        for (index in 0 until layers.length()) {
            val layer = layers.getJSONObject(index)
            if (layer.getString("id") == id) {
                return layer.getJSONObject("layout").getJSONArray("text-field")
            }
        }
        error("Missing $id in $style fixture")
    }

    /** Minimal test-only evaluator for the selection operators, independent of the renderer. */
    private fun eval(
        node: Any,
        feature: Map<String, String>,
        bindings: Map<String, Any?> = emptyMap(),
    ): Any? {
        if (node !is JSONArray) return node
        return when (val operator = node.getString(0)) {
            "get" -> feature[node.getString(1)]
            "var" -> bindings[node.getString(1)]
            "coalesce" -> (1 until node.length()).asSequence()
                .map { eval(node.get(it), feature, bindings) }.firstOrNull { it != null }
            "!=" -> eval(node.get(1), feature, bindings) != eval(node.get(2), feature, bindings)
            "all" -> (1 until node.length()).all { eval(node.get(it), feature, bindings) == true }
            "concat" -> (1 until node.length()).joinToString("") {
                eval(node.get(it), feature, bindings).toString()
            }
            "case" -> {
                var index = 1
                while (index < node.length() - 1) {
                    if (eval(node.get(index), feature, bindings) == true) {
                        return eval(node.get(index + 1), feature, bindings)
                    }
                    index += 2
                }
                eval(node.get(node.length() - 1), feature, bindings)
            }
            "let" -> {
                val newBindings = bindings.toMutableMap()
                var index = 1
                while (index < node.length() - 1) {
                    newBindings[node.getString(index)] = eval(node.get(index + 1), feature, newBindings)
                    index += 2
                }
                eval(node.get(node.length() - 1), feature, newBindings)
            }
            else -> error("Unsupported test evaluator operator: $operator")
        }
    }
}
