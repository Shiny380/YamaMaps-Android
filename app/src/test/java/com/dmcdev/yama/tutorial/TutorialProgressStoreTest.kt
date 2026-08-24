package com.dmcdev.yama.tutorial

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class TutorialProgressStoreTest {

    @Test
    fun tutorialProgressPreferenceKeyNameFor_scopesKeyByUserAndTutorial() {
        val first = tutorialProgressPreferenceKeyNameFor("user-a", TutorialId("map"))
        val secondUser = tutorialProgressPreferenceKeyNameFor("user-b", TutorialId("map"))
        val secondTutorial = tutorialProgressPreferenceKeyNameFor("user-a", TutorialId("menu"))

        assertEquals("tutorial_complete_dXNlci1h.bWFw", first)
        assertNotEquals(first, secondUser)
        assertNotEquals(first, secondTutorial)
    }

    @Test
    fun tutorialProgressPreferenceKeyNameFor_rejectsBlankUser() {
        assertThrows(IllegalArgumentException::class.java) {
            tutorialProgressPreferenceKeyNameFor(" ", TutorialId("map"))
        }
    }
}
