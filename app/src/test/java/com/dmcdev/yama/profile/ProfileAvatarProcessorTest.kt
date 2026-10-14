package com.dmcdev.yama.profile

import org.junit.Assert.assertEquals
import org.junit.Test

class ProfileAvatarProcessorTest {
    @Test
    fun targetSize_keepsSmallImageUnchanged() {
        assertEquals(
            800 to 600,
            calculateProfileAvatarTargetSize(800, 600),
        )
    }

    @Test
    fun targetSize_scalesLandscapeToMaximumDimension() {
        assertEquals(
            1024 to 512,
            calculateProfileAvatarTargetSize(4000, 2000),
        )
    }

    @Test
    fun targetSize_scalesPortraitToMaximumDimension() {
        assertEquals(
            512 to 1024,
            calculateProfileAvatarTargetSize(1500, 3000),
        )
    }
}
