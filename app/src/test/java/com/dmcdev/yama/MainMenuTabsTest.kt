package com.dmcdev.yama

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class MainMenuTabsTest {

    @Test
    fun mainMenuTabs_containsTopLevelTabsInOrder() {
        assertEquals(
            listOf(
                MAIN_MENU_TAB_REGIONS,
                MAIN_MENU_TAB_LIBRARY,
                MAIN_MENU_TAB_MAP,
                MAIN_MENU_TAB_COMMUNITY,
                MAIN_MENU_TAB_PROFILE,
            ),
            MAIN_MENU_TABS.map(MainMenuTab::key),
        )
        assertEquals(
            listOf("Regions", "Library", "Map", "Community", "Profile"),
            MAIN_MENU_TABS.map(MainMenuTab::label),
        )
    }

    @Test
    fun mainMenuTabs_doesNotContainDownloadedTab() {
        assertFalse(MAIN_MENU_TABS.any { it.label == "Downloaded" })
    }

    @Test
    fun selectingMap_remembersPreviousTopLevelTab() {
        assertEquals(
            MAIN_MENU_TAB_LIBRARY,
            resolveMapReturnTabForTopLevelSelection(
                currentTab = MAIN_MENU_TAB_LIBRARY,
                selectedTab = MAIN_MENU_TAB_MAP,
                currentMapReturnTab = MAIN_MENU_TAB_REGIONS,
            ),
        )
    }

    @Test
    fun selectingMapWhileAlreadyOnMap_keepsExistingReturnTab() {
        assertEquals(
            MAIN_MENU_TAB_COMMUNITY,
            resolveMapReturnTabForTopLevelSelection(
                currentTab = MAIN_MENU_TAB_MAP,
                selectedTab = MAIN_MENU_TAB_MAP,
                currentMapReturnTab = MAIN_MENU_TAB_COMMUNITY,
            ),
        )
    }

    @Test
    fun mapCannotBecomeItsOwnReturnTab() {
        assertEquals(
            MAIN_MENU_TAB_PROFILE,
            resolveRequestedMapReturnTab(
                requestedTab = MAIN_MENU_TAB_MAP,
                currentMapReturnTab = MAIN_MENU_TAB_PROFILE,
            ),
        )
    }
}
