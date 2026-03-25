package com.example.mapapp.draw

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DrawingGestureOverlayTest {
    private val pendingStroke = PendingStroke(
        screenX = 100f,
        screenY = 200f,
        mapPoint = GeoPoint(latitude = -36.0, longitude = 148.0),
    )

    @Test
    fun hasDraggedBeyondTouchSlop_returnsFalseWithinTouchSlop() {
        assertFalse(
            hasDraggedBeyondTouchSlop(
                pendingStroke = pendingStroke,
                x = 108f,
                y = 206f,
                touchSlop = 10f,
            )
        )
    }

    @Test
    fun hasDraggedBeyondTouchSlop_returnsTrueAfterTouchSlopExceeded() {
        assertTrue(
            hasDraggedBeyondTouchSlop(
                pendingStroke = pendingStroke,
                x = 111f,
                y = 206f,
                touchSlop = 10f,
            )
        )
    }
}
