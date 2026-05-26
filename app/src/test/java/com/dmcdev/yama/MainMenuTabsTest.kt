package com.dmcdev.yama

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class MainMenuTabsTest {

    @Test
    fun mainMenuTabs_containsRegionsLibrarySettingsInOrder() {
        assertEquals(
            listOf(
                MAIN_MENU_TAB_REGIONS,
                MAIN_MENU_TAB_LIBRARY,
                MAIN_MENU_TAB_COMMUNITY,
                MAIN_MENU_TAB_PROFILE,
                MAIN_MENU_TAB_SETTINGS,
            ),
            MAIN_MENU_TABS.map(MainMenuTab::key),
        )
        assertEquals(
            listOf("Regions", "Library", "Community", "Profile", "Settings"),
            MAIN_MENU_TABS.map(MainMenuTab::label),
        )
    }

    @Test
    fun mainMenuTabs_doesNotContainDownloadedTab() {
        assertFalse(MAIN_MENU_TABS.any { it.label == "Downloaded" })
    }
}
