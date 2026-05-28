package com.dmcdev.yama

internal const val MAIN_MENU_TAB_REGIONS = "REGIONS"
internal const val MAIN_MENU_TAB_LIBRARY = "LIBRARY"
internal const val MAIN_MENU_TAB_COMMUNITY = "COMMUNITY"
internal const val MAIN_MENU_TAB_PROFILE = "PROFILE"
internal const val MAIN_MENU_TAB_SETTINGS = "SETTINGS"

internal data class MainMenuTab(
    val key: String,
    val label: String,
)

internal val MAIN_MENU_TABS = listOf(
    MainMenuTab(MAIN_MENU_TAB_REGIONS, "Regions"),
    MainMenuTab(MAIN_MENU_TAB_LIBRARY, "Library"),
    MainMenuTab(MAIN_MENU_TAB_COMMUNITY, "Community"),
    MainMenuTab(MAIN_MENU_TAB_PROFILE, "Profile"),
    MainMenuTab(MAIN_MENU_TAB_SETTINGS, "Settings"),
)
