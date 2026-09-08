package com.dmcdev.yama.community

import com.dmcdev.yama.cloud.PendingTransientMapOpenRequest
import com.dmcdev.yama.cloud.TransientMapOpenTarget
import com.dmcdev.yama.cloud.TransientPlan
import com.dmcdev.yama.cloud.resolvePendingTransientMapOpenRequest
import com.dmcdev.yama.draw.CanvasDraftBaseline
import com.dmcdev.yama.draw.CanvasInfo
import com.dmcdev.yama.draw.DrawingCanvasSessionState
import com.dmcdev.yama.draw.MapDrawing
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CommunityMapOpenRequestTest {
    @Test
    fun resolvePendingTransientMapOpenRequest_waitsForCanvasRegion() {
        val request = planRequest()

        val action = resolvePendingTransientMapOpenRequest(
            request = request,
            activeCanvasRegionId = "region-2",
            activeRecordingRegionId = null,
        )

        assertNull(action)
    }

    @Test
    fun resolvePendingTransientMapOpenRequest_returnsPlanWhenRegionReady() {
        val request = planRequest()

        val action = resolvePendingTransientMapOpenRequest(
            request = request,
            activeCanvasRegionId = "region-1",
            activeRecordingRegionId = null,
        )

        assertEquals(request.target, action)
    }

    @Test
    fun loadTransientCanvasIntoSession_setsTransientBaseline() {
        val drawings = listOf<MapDrawing>()
        val session = DrawingCanvasSessionState()

        loadTransientCanvasIntoSession(
            title = "Community plan",
            notes = "Notes",
            drawings = drawings,
            drawingCanvasSession = session,
        )

        assertEquals(
            CanvasDraftBaseline.Published(
                info = CanvasInfo(title = "Community plan", notes = "Notes"),
                drawings = drawings,
            ),
            session.currentCanvasBaseline,
        )
        assertEquals(true, session.isCurrentCanvasTransient)
        assertNull(session.wipCanvasesByRegion["region-1"])
    }

    private fun planRequest() = PendingTransientMapOpenRequest(
        requestToken = 4,
        target = TransientMapOpenTarget.Plan(
            TransientPlan(
                cloudDocumentId = "doc-1",
                regionId = "region-1",
                title = "Community plan",
                notes = "Notes",
                drawings = emptyList(),
            ),
        ),
    )
}
