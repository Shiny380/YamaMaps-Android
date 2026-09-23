package com.dmcdev.yama.profile

import org.junit.Assert.assertEquals
import org.junit.Test

class ProfileScreenTest {
    @Test
    fun profileInitials_usesFirstTwoWords() {
        assertEquals("DM", profileInitials("Daniel McKinnell"))
    }

    @Test
    fun profileInitials_fallsBackForBlankValue() {
        assertEquals("Y", profileInitials("   "))
    }
}
