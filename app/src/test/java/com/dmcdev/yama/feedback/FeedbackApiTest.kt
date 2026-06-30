package com.dmcdev.yama.feedback

import org.junit.Assert.assertEquals
import org.junit.Assert.fail
import org.junit.Test

class FeedbackApiTest {

    @Test
    fun validateFeedbackText_rejectsTrimmedLengthTwentyOrLess() {
        try {
            validateFeedbackText("  " + "a".repeat(20) + "  ")
            fail("Expected IllegalArgumentException")
        } catch (e: IllegalArgumentException) {
            assertEquals("Feedback must be more than 20 characters.", e.message)
        }
    }

    @Test
    fun validateFeedbackText_acceptsTrimmedLengthOverTwenty() {
        validateFeedbackText("  " + "a".repeat(21) + "  ")
    }
}
