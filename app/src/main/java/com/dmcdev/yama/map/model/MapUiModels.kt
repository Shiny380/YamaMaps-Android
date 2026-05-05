package com.dmcdev.yama
import com.dmcdev.yama.offline.*
import com.dmcdev.yama.settings.*
import com.dmcdev.yama.feedback.*
import com.dmcdev.yama.files.*


import androidx.compose.runtime.saveable.listSaver
import com.dmcdev.yama.ui.theme.ActiveColorPreset
import com.dmcdev.yama.ui.theme.DefaultActiveColorPreset

enum class MapActivityState {
    DEFAULT, CREATE_REGION, DRAW, RECORD
}

enum class CameraModeCustom {
    NONE, TRACKING, TRACKING_COMPASS
}

enum class ActionDockPosition {
    BOTTOM_RIGHT, BOTTOM_LEFT
}

data class MapUiPreferences(
    val actionDockPosition: ActionDockPosition = ActionDockPosition.BOTTOM_RIGHT,
    val activeColorPreset: ActiveColorPreset = DefaultActiveColorPreset,
)

val MapUiPreferencesSaver = listSaver<MapUiPreferences, String>(
    save = { preferences ->
        listOf(
            preferences.actionDockPosition.name,
            preferences.activeColorPreset.name,
        )
    },
    restore = { values ->
        MapUiPreferences(
            actionDockPosition = values.firstOrNull()?.let { value ->
                ActionDockPosition.entries.firstOrNull { it.name == value }
            } ?: ActionDockPosition.BOTTOM_RIGHT,
            activeColorPreset = values.getOrNull(1)?.let { value ->
                ActiveColorPreset.entries.firstOrNull { it.name == value }
            } ?: DefaultActiveColorPreset,
        )
    },
)

enum class MapMode {
    ONLINE,
    OFFLINE,
}

enum class Destination(
    val route: String,
    val label: String,
    val icon: Int,
    val contentDescription: String,
) {
    MAIN_MENU(
        "main_menu",
        "Menu",
        R.drawable.iconsearchlist,
        "Main menu",
    ),
    MAP("map", "Map", R.drawable.iconmap, "Map"),
}
