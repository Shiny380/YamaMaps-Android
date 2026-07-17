package com.dmcdev.yama

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Settings
import androidx.compose.ui.graphics.vector.ImageVector

internal const val MAIN_MENU_TAB_REGIONS = "REGIONS"
internal const val MAIN_MENU_TAB_LIBRARY = "LIBRARY"
internal const val MAIN_MENU_TAB_COMMUNITY = "COMMUNITY"
internal const val MAIN_MENU_TAB_PROFILE = "PROFILE"
internal const val MAIN_MENU_TAB_SETTINGS = "SETTINGS"

internal data class MainMenuTab(
    val key: String,
    val label: String,
    val icon: ImageVector,
)

internal val MAIN_MENU_TABS = listOf(
    MainMenuTab(MAIN_MENU_TAB_REGIONS, "Regions", Icons.Filled.Map),
    MainMenuTab(MAIN_MENU_TAB_LIBRARY, "Library", Icons.Filled.Folder),
    MainMenuTab(MAIN_MENU_TAB_COMMUNITY, "Community", Icons.Filled.Groups),
    MainMenuTab(MAIN_MENU_TAB_PROFILE, "Profile", Icons.Filled.Person),
    MainMenuTab(MAIN_MENU_TAB_SETTINGS, "Settings", Icons.Filled.Settings),
)
