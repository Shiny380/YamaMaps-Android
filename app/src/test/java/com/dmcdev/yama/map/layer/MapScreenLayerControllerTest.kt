package com.dmcdev.yama.map.layer

import com.dmcdev.yama.LayerGroup
import com.dmcdev.yama.LayerProps
import com.dmcdev.yama.subscriptions.EntitlementAccessLevel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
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
    fun normalizeExclusiveLayerGroups_keepsFirstVisibleOverlapGroupByDisplayOrder() {
        val groups = linkedMapOf(
            "slope" to LayerGroup(
                id = "slope",
                label = "Slope",
                layers = mutableListOf(LayerProps("slope")),
                visible = true,
                avoidOverlap = true,
                displayOrder = 1,
            ),
            "aspect" to LayerGroup(
                id = "aspect",
                label = "Aspect",
                layers = mutableListOf(LayerProps("aspect")),
                visible = true,
                avoidOverlap = true,
                displayOrder = 2,
            ),
        )

        val update = normalizeExclusiveLayerGroups(groups)

        assertTrue(update.groups.getValue("slope").visible)
        assertFalse(update.groups.getValue("aspect").visible)
        assertEquals(setOf("aspect"), update.changedGroupIds)
    }

    @Test
    fun updateLayerGroups_returnsOriginalMap_whenGroupLocked() {
        val groups = linkedMapOf(
            "satellite" to LayerGroup(
                id = "satellite",
                label = "Satellite",
                layers = mutableListOf(),
                visible = false,
                access = EntitlementAccessLevel.PRO,
            ),
        )

        val updated = updateLayerGroups(
            currentGroups = groups,
            groupId = "satellite",
            transform = { it.copy(visible = true) },
            canAccessLayerGroup = { it.access != EntitlementAccessLevel.PRO },
        )

        assertSame(groups, updated)
        assertFalse(groups.getValue("satellite").visible)
    }

    @Test
    fun selectExclusiveLayerGroup_returnsOriginalState_whenSelectedGroupLocked() {
        val groups = linkedMapOf(
            "roads" to LayerGroup(
                id = "roads",
                label = "Roads",
                layers = mutableListOf(LayerProps("roads")),
                visible = true,
            ),
            "satellite" to LayerGroup(
                id = "satellite",
                label = "Satellite",
                layers = mutableListOf(),
                visible = false,
                avoidOverlap = true,
                access = EntitlementAccessLevel.PRO,
            ),
        )

        val update = selectExclusiveLayerGroup(
            currentGroups = groups,
            selectedGroupId = "satellite",
            canAccessLayerGroup = { it.access != EntitlementAccessLevel.PRO },
        )

        assertSame(groups, update.groups)
        assertTrue(update.changedGroupIds.isEmpty())
        assertTrue(update.groups.getValue("roads").visible)
        assertFalse(update.groups.getValue("satellite").visible)
    }
}
