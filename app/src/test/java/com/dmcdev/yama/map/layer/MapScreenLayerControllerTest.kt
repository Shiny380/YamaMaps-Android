package com.dmcdev.yama.map.layer

import com.dmcdev.yama.LayerGroup
import com.dmcdev.yama.LayerProps
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MapScreenLayerControllerTest {

    @Test
    fun selectExclusiveLayerGroup_hidesOtherOverlapGroups_only() {
        val groups = linkedMapOf(
            "roads" to LayerGroup(
                id = "roads",
                label = "Roads",
                layers = mutableListOf(LayerProps("roads")),
                visible = true,
            ),
            "slope" to LayerGroup(
                id = "slope",
                label = "Slope",
                layers = mutableListOf(LayerProps("slope")),
                visible = true,
                avoidOverlap = true,
            ),
            "aspect" to LayerGroup(
                id = "aspect",
                label = "Aspect",
                layers = mutableListOf(LayerProps("aspect")),
                visible = true,
                avoidOverlap = true,
            ),
        )

        val update = selectExclusiveLayerGroup(groups, "aspect")

        assertTrue(update.groups.getValue("roads").visible)
        assertFalse(update.groups.getValue("slope").visible)
        assertTrue(update.groups.getValue("aspect").visible)
        assertEquals(setOf("slope"), update.changedGroupIds)
    }

    @Test
    fun normalizeExclusiveLayerGroups_keepsFirstVisibleOverlapGroup() {
        val groups = linkedMapOf(
            "slope" to LayerGroup(
                id = "slope",
                label = "Slope",
                layers = mutableListOf(LayerProps("slope")),
                visible = true,
                avoidOverlap = true,
            ),
            "aspect" to LayerGroup(
                id = "aspect",
                label = "Aspect",
                layers = mutableListOf(LayerProps("aspect")),
                visible = true,
                avoidOverlap = true,
            ),
        )

        val update = normalizeExclusiveLayerGroups(groups)

        assertTrue(update.groups.getValue("slope").visible)
        assertFalse(update.groups.getValue("aspect").visible)
        assertEquals(setOf("aspect"), update.changedGroupIds)
    }
}
