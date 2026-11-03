package com.dmcdev.yama.map.layer

import org.json.JSONArray
import org.json.JSONObject

/** Changes how existing vector-tile names are displayed, not the language of the map. */
enum class MapLabelDisplayMode(val label: String) {
    NATIVE_ENGLISH("Native + English"),
    ENGLISH_NATIVE("English + Native"),
    NATIVE_ONLY("Native only"),
    ENGLISH_ONLY("English only"),
}

internal data class MapLabelLayerExpression(
    val layerId: String,
    val expression: JSONArray,
    val namingBlocks: Int,
)

internal data class MapLabelStyleExpressions(
    val layers: List<MapLabelLayerExpression>,
    val skippedLayerIds: List<String>,
)

internal data class MapLabelExpressionResult(
    val expression: JSONArray,
    val namingBlocks: Int,
    val unsupported: Boolean,
)

/**
 * Reads only explicitly opted-in symbol layers. Nothing is changed in the source style JSON.
 * Each resulting text-field is rebuilt from the ORIGINAL style, never from a previous override.
 */
internal fun mapLabelStyleExpressions(
    originalStyleJson: String,
    mode: MapLabelDisplayMode,
): MapLabelStyleExpressions {
    val styleLayers = JSONObject(originalStyleJson).optJSONArray("layers")
        ?: return MapLabelStyleExpressions(emptyList(), emptyList())
    val changed = mutableListOf<MapLabelLayerExpression>()
    val skipped = mutableListOf<String>()

    for (index in 0 until styleLayers.length()) {
        val layer = styleLayers.optJSONObject(index) ?: continue
        if (layer.optJSONObject("metadata")?.opt("yama:localizable") != true) continue

        val id = layer.optString("id").takeIf { it.isNotBlank() } ?: continue
        val textField = layer.optJSONObject("layout")?.optJSONArray("text-field")
        if (layer.optString("type") != "symbol" || textField == null) {
            skipped += id
            continue
        }

        val result = transformMapLabelExpression(textField, mode)
        if (result.unsupported || result.namingBlocks == 0) {
            skipped += id
        } else {
            changed += MapLabelLayerExpression(id, result.expression, result.namingBlocks)
        }
    }

    return MapLabelStyleExpressions(changed, skipped)
}

/**
 * Recurses through supported expression operands, including nested trail/route names and
 * mountain labels. An unknown native/latin naming block invalidates the WHOLE layer.
 */
internal fun transformMapLabelExpression(
    original: JSONArray,
    mode: MapLabelDisplayMode,
): MapLabelExpressionResult {
    val copy = JSONArray(original.toString())
    var matches = 0
    var unsupported = false

    fun visit(node: JSONArray) {
        if (node.optString(0) == "literal") return

        if (isNativeLatinCandidate(node)) {
            if (!isKnownNativeLatinBlock(node)) {
                unsupported = true
                return
            }
            val fallback = node.getJSONArray(5).get(7)
            node.put(5, nameSelection(mode, fallback))
            matches++
            return
        }

        for (index in 1 until node.length()) {
            (node.opt(index) as? JSONArray)?.let(::visit)
        }
    }

    visit(copy)
    return if (unsupported) {
        MapLabelExpressionResult(original, 0, true)
    } else {
        MapLabelExpressionResult(copy, matches, false)
    }
}

private fun isNativeLatinCandidate(node: JSONArray): Boolean =
    node.optString(0) == "let" && node.length() >= 5 &&
            setOf(node.optString(1), node.optString(3)) == setOf("native", "latin")

private fun isKnownNativeLatinBlock(node: JSONArray): Boolean {
    if (node.length() != 6 || node.optString(1) != "native" ||
        node.optString(3) != "latin"
    ) return false

    if (!isNameBinding(node.optJSONArray(2)) || !isNameBinding(node.optJSONArray(4))) {
        return false
    }

    val selection = node.optJSONArray(5) ?: return false
    if (selection.length() != 8 || selection.optString(0) != "case") return false

    val nativeExists = nonEmpty("native")
    val englishExists = nonEmpty("latin")
    return sameExpression(selection.optJSONArray(1), array("all", nativeExists, englishExists)) &&
            sameExpression(
                selection.optJSONArray(2),
                array("concat", variable("native"), "\n", variable("latin"))
            ) &&
            sameExpression(selection.optJSONArray(3), nativeExists) &&
            sameExpression(selection.optJSONArray(4), variable("native")) &&
            sameExpression(selection.optJSONArray(5), englishExists) &&
            sameExpression(selection.optJSONArray(6), variable("latin"))
    // The final fallback at index 7 is deliberately not constrained to a specific name field.
}

private fun isNameBinding(binding: JSONArray?): Boolean {
    if (binding?.length() != 3 || binding.optString(0) != "coalesce" ||
        binding.optString(2) != ""
    ) return false
    val get = binding.optJSONArray(1) ?: return false
    return get.length() == 2 && get.optString(0) == "get" &&
            get.optString(1).isNotBlank()
}

private fun sameExpression(actual: JSONArray?, expected: JSONArray): Boolean =
    actual?.toString() == expected.toString()

private fun variable(name: String) = array("var", name)
private fun nonEmpty(name: String) = array("!=", variable(name), "")

private fun nameSelection(mode: MapLabelDisplayMode, fallback: Any): JSONArray {
    val first = if (mode == MapLabelDisplayMode.ENGLISH_NATIVE ||
        mode == MapLabelDisplayMode.ENGLISH_ONLY
    ) "latin" else "native"
    val second = if (first == "native") "latin" else "native"

    val selection = array("case")
    if (mode == MapLabelDisplayMode.NATIVE_ENGLISH ||
        mode == MapLabelDisplayMode.ENGLISH_NATIVE
    ) {
        selection.put(
            array("all", nonEmpty(first), nonEmpty(second))
        ).put(
            array("concat", variable(first), "\n", variable(second))
        )
    }

    return selection
        .put(nonEmpty(first)).put(variable(first))
        .put(nonEmpty(second)).put(variable(second))
        .put(fallback)
}

private fun array(vararg values: Any): JSONArray = JSONArray().apply {
    for (value in values) put(value)
}
