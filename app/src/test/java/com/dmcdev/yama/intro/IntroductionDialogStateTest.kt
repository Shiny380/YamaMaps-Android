package com.dmcdev.yama.intro

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class IntroductionDialogStateTest {

    @Test
    fun isLastIntroPage_returnsTrueOnlyForFinalPage() {
        assertFalse(isLastIntroPage(currentPage = 0, pageCount = 3))
        assertFalse(isLastIntroPage(currentPage = 1, pageCount = 3))
        assertTrue(isLastIntroPage(currentPage = 2, pageCount = 3))
    }

    @Test
    fun resolveIntroPrimaryButtonLabel_returnsDoneOnFinalPage() {
        assertEquals("Next", resolveIntroPrimaryButtonLabel(currentPage = 0, pageCount = 3))
        assertEquals("Done", resolveIntroPrimaryButtonLabel(currentPage = 2, pageCount = 3))
    }

    @Test
    fun shouldRenderIntroductionDialog_returnsFalseWhenAnotherModalIsActive() {
        assertTrue(
            shouldRenderIntroductionDialog(
                showIntroductionDialog = true,
                hasExternalConfirm = false,
                hasCanvasCloseDialog = false,
                hasCanvasSaveDialog = false,
            ),
        )
        assertFalse(
            shouldRenderIntroductionDialog(
                showIntroductionDialog = true,
                hasExternalConfirm = true,
                hasCanvasCloseDialog = false,
                hasCanvasSaveDialog = false,
            ),
        )
        assertFalse(
            shouldRenderIntroductionDialog(
                showIntroductionDialog = true,
                hasExternalConfirm = false,
                hasCanvasCloseDialog = true,
                hasCanvasSaveDialog = false,
            ),
        )
        assertFalse(
            shouldRenderIntroductionDialog(
                showIntroductionDialog = true,
                hasExternalConfirm = false,
                hasCanvasCloseDialog = false,
                hasCanvasSaveDialog = true,
            ),
        )
    }
}
