package com.example.mapapp.utils

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EmailValidationTest {
    @Test
    fun validateEmailAddress_acceptsWellFormedEmail() {
        assertTrue(validateEmailAddress("person.name+alerts@example-domain.com"))
    }

    @Test
    fun validateEmailAddress_rejectsInvalidEmails() {
        assertFalse(validateEmailAddress(""))
        assertFalse(validateEmailAddress("person"))
        assertFalse(validateEmailAddress("person@"))
        assertFalse(validateEmailAddress("person@example"))
        assertFalse(validateEmailAddress("person..name@example.com"))
    }
}
