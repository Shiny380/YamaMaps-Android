package com.dmcdev.yama.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DocumentSizeFormatTest {
    @Test
    fun formatDocumentSize_returnsNullForMissingOrZero() {
        assertNull(formatDocumentSize(null))
        assertNull(formatDocumentSize(0))
    }

    @Test
    fun formatDocumentSize_formatsKilobytes() {
        assertEquals("2.00 KB", formatDocumentSize(2048))
        assertEquals("12.1 KB", formatDocumentSize(12345))
    }

    @Test
    fun formatDocumentSize_formatsMegabytes() {
        assertEquals("1.20 MB", formatDocumentSize(1258291))
    }
}
