package com.dmcdev.yama.community

import com.dmcdev.yama.cloud.CloudOnlyPlanOrigin
import com.dmcdev.yama.cloud.PendingTransientMapOpenRequest
import com.dmcdev.yama.cloud.TransientMapOpenTarget
import com.dmcdev.yama.cloud.TransientPlan
import com.dmcdev.yama.cloud.resolvePendingTransientMapOpenRequest
import com.dmcdev.yama.draw.CanvasDraftBaseline
import com.dmcdev.yama.draw.CanvasInfo
import com.dmcdev.yama.draw.DrawingCanvasSessionState
import com.dmcdev.yama.draw.DrawingFeatureType
import com.dmcdev.yama.draw.GeoPoint
import com.dmcdev.yama.draw.MapDrawing
import com.dmcdev.yama.draw.cloud.GeoJsonPublishedAuthor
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
    fun loadTransientCanvasIntoSession_preservesPublishedAuthor() {
        val author = GeoJsonPublishedAuthor(
            userId = "user-1",
            username = "dan",
            displayName = "Daniel",
            avatarPath = "user-1/avatar.webp",
        )
        val plan = TransientPlan(
            cloudDocumentId = "community-plan",
            regionId = "region-1",
            title = "Community plan",
            notes = "Notes",
            drawings = emptyList(),
            publishedAuthor = author,
        )
        val session = DrawingCanvasSessionState()

        loadTransientCanvasIntoSession(plan, session)

        assertEquals(author, session.currentCanvasCommunityPublishedAuthor)
        assertEquals(
            author,
            session.wipCanvasesByRegion[plan.regionId]?.communityPublishedAuthor,
        )
        session.loadDraftForRegion(plan.regionId)
        assertEquals(author, session.currentCanvasCommunityPublishedAuthor)
    }

    @Test
    fun loadTransientCanvasIntoSession_createsRegionWip() {
        val plan = TransientPlan(
            cloudDocumentId = "doc-1",
            regionId = "region-1",
            title = "Community plan",
            notes = "Notes",
            drawings = listOf(
                MapDrawing(
                    id = "drawing-1",
                    featureType = DrawingFeatureType.POI,
                    points = listOf(GeoPoint(latitude = -36.85, longitude = 174.76)),
                ),
            ),
            cloudOnlyOrigin = CloudOnlyPlanOrigin(
                documentId = "doc-1",
                version = 2,
                sizeBytes = 100,
                publishedSlug = "community-plan",
            ),
        )
        val session = DrawingCanvasSessionState()

        loadTransientCanvasIntoSession(plan, session)

        assertEquals(
            CanvasDraftBaseline.Published(
                info = CanvasInfo(title = "Community plan", notes = "Notes"),
                drawings = plan.drawings,
            ),
            session.currentCanvasBaseline,
        )
        assertEquals(plan.regionId, session.loadedCanvasRegionId)
        assertEquals(false, session.isCurrentCanvasTransient)
        assertEquals("doc-1", session.currentCanvasSourceId)
        assertEquals(plan.cloudOnlyOrigin, session.currentCloudOnlyOrigin)
        assertEquals(
            plan.cloudOnlyOrigin,
            session.wipCanvasesByRegion[plan.regionId]?.cloudOnlyOrigin,
        )
        assertEquals(plan.drawings, session.wipCanvasesByRegion[plan.regionId]?.drawings)

        session.loadDraftForRegion(plan.regionId)

        assertEquals(plan.drawings, session.canvasState.drawings)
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
