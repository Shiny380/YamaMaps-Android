package com.dmcdev.yama.tutorial

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.LayoutDirection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TutorialPlacementTest {

    private val safeBounds = Rect(0f, 0f, 400f, 800f)
    private val cardSize = Size(160f, 100f)

    @Test
    fun resolveTutorialCardPosition_usesRequestedPlacementWhenItFits() {
        val position = resolveTutorialCardPosition(
            safeBounds = safeBounds,
            spotlightBounds = Rect(150f, 300f, 250f, 400f),
            cardSize = cardSize,
            requestedPlacement = TutorialCardPlacement.ABOVE,
            gapPx = 16f,
            layoutDirection = LayoutDirection.Ltr,
        )

        assertEquals(TutorialCardPlacement.ABOVE, position.placement)
        assertEquals(184f, position.offset.y)
    }

    @Test
    fun resolveTutorialCardPosition_usesOppositeSideWhenRequestedSideDoesNotFit() {
        val position = resolveTutorialCardPosition(
            safeBounds = safeBounds,
            spotlightBounds = Rect(150f, 10f, 250f, 110f),
            cardSize = cardSize,
            requestedPlacement = TutorialCardPlacement.ABOVE,
            gapPx = 16f,
            layoutDirection = LayoutDirection.Ltr,
        )

        assertEquals(TutorialCardPlacement.BELOW, position.placement)
        assertEquals(126f, position.offset.y)
    }

    @Test
    fun resolveTutorialCardPosition_resolvesStartByLayoutDirection() {
        val spotlight = Rect(180f, 300f, 220f, 400f)
        val ltr = resolveTutorialCardPosition(
            safeBounds,
            spotlight,
            cardSize,
            TutorialCardPlacement.START,
            16f,
            LayoutDirection.Ltr,
        )
        val rtl = resolveTutorialCardPosition(
            safeBounds,
            spotlight,
            cardSize,
            TutorialCardPlacement.START,
            16f,
            LayoutDirection.Rtl,
        )

        assertTrue(ltr.offset.x < spotlight.left)
        assertTrue(rtl.offset.x >= spotlight.right)
    }

    @Test
    fun resolveTutorialCardPosition_clampsWhenNoCandidateFits() {
        val position = resolveTutorialCardPosition(
            safeBounds = Rect(10f, 20f, 100f, 100f),
            spotlightBounds = Rect(30f, 40f, 70f, 80f),
            cardSize = Size(160f, 120f),
            requestedPlacement = TutorialCardPlacement.BELOW,
            gapPx = 8f,
            layoutDirection = LayoutDirection.Ltr,
        )

        assertEquals(10f, position.offset.x)
        assertEquals(20f, position.offset.y)
    }
}
