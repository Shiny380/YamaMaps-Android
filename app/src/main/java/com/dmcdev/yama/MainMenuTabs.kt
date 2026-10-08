package com.dmcdev.yama

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.outlined.TravelExplore
import androidx.compose.ui.graphics.vector.ImageVector

internal const val MAIN_MENU_TAB_REGIONS = "REGIONS"
internal const val MAIN_MENU_TAB_LIBRARY = "LIBRARY"
internal const val MAIN_MENU_TAB_MAP = "MAP"
internal const val MAIN_MENU_TAB_COMMUNITY = "COMMUNITY"
internal const val MAIN_MENU_TAB_PROFILE = "PROFILE"

internal data class MainMenuTab(
    val key: String,
    val label: String,
    val icon: ImageVector,
)

internal val MAIN_MENU_TABS = listOf(
    MainMenuTab(MAIN_MENU_TAB_REGIONS, "Regions", Icons.Outlined.TravelExplore),
    MainMenuTab(MAIN_MENU_TAB_LIBRARY, "Library", Icons.Filled.Folder),
    MainMenuTab(MAIN_MENU_TAB_MAP, "Map", Icons.Filled.Map),
    MainMenuTab(MAIN_MENU_TAB_COMMUNITY, "Community", Icons.Filled.Groups),
    MainMenuTab(MAIN_MENU_TAB_PROFILE, "Profile", Icons.Filled.Person),
)

internal fun resolveMapReturnTabForTopLevelSelection(
    currentTab: String,
    selectedTab: String,
    currentMapReturnTab: String,
): String = if (selectedTab == MAIN_MENU_TAB_MAP && currentTab != MAIN_MENU_TAB_MAP) {
    currentTab
} else {
    currentMapReturnTab
}

internal fun resolveRequestedMapReturnTab(
    requestedTab: String,
    currentMapReturnTab: String,
): String = if (requestedTab == MAIN_MENU_TAB_MAP) {
    currentMapReturnTab
} else {
    requestedTab
}
