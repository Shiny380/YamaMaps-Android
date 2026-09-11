package com.dmcdev.yama.map.screen

import com.dmcdev.yama.cloud.TransientMapOpenTarget
import com.dmcdev.yama.cloud.TransientPlan
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MapScreenCommunityOpenEffectTest {
    @Test
    fun transientPlanOpen_waitsForTargetCanvasRegionToFinishLoading() {
        val target = TransientMapOpenTarget.Plan(
            TransientPlan(
                cloudDocumentId = "cloud-plan",
                regionId = "target-region",
                title = "Plan",
                notes = "",
                drawings = emptyList(),
            )
        )

        assertFalse(isTransientPlanOpenReady(target, loadedCanvasRegionId = "old-region"))
        assertTrue(isTransientPlanOpenReady(target, loadedCanvasRegionId = "target-region"))
    }
}
