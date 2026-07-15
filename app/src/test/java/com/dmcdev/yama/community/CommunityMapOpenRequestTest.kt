package com.dmcdev.yama.community

import com.dmcdev.yama.draw.CanvasDraftBaseline
import com.dmcdev.yama.draw.CanvasInfo
import com.dmcdev.yama.draw.DrawingCanvasSessionState
import com.dmcdev.yama.draw.MapDrawing
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CommunityMapOpenRequestTest {
    @Test
    fun resolvePendingCommunityMapOpenAction_waitsForCanvasRegion() {
        val request = PendingCommunityMapOpenRequest(
            requestToken = 4,
            regionId = "region-1",
            title = "Community plan",
            notes = "Notes",
            drawings = emptyList(),
        )

        val action = resolvePendingCommunityMapOpenAction(
            request = request,
            activeCanvasRegionId = "region-2",
        )

        assertNull(action)
    }

    @Test
    fun resolvePendingCommunityMapOpenAction_returnsActionWhenRegionReady() {
        val drawings = listOf<MapDrawing>()
        val request = PendingCommunityMapOpenRequest(
            requestToken = 4,
            regionId = "region-1",
            title = "Community plan",
            notes = "Notes",
            drawings = drawings,
        )

        val action = resolvePendingCommunityMapOpenAction(
            request = request,
            activeCanvasRegionId = "region-1",
        )

        assertEquals(
            PendingCommunityMapOpenAction(
                requestToken = 4,
                regionId = "region-1",
                title = "Community plan",
                notes = "Notes",
                drawings = drawings,
            ),
            action,
        )
    }

    @Test
    fun loadPublishedCanvasIntoSession_setsPublishedBaseline() {
        val drawings = listOf<MapDrawing>()
        val session = DrawingCanvasSessionState()

        loadPublishedCanvasIntoSession(
            regionId = "region-1",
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
        assertEquals(
            session.currentCanvasBaseline,
            session.wipCanvasesByRegion["region-1"]?.baseline
        )
    }
}
