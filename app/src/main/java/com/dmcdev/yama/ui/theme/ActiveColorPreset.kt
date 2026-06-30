package com.dmcdev.yama.ui.theme

import androidx.compose.ui.graphics.Color

enum class ActiveColorPreset(val label: String, val color: Color) {
    DEFAULT("Default", Color(0xFF44785B)),
    SKY_BLUE("Sky blue", Color(0xFF2F80ED)),
    FOREST_GREEN("Forest green", Color(0xFF2E7D32)),
    LIGHT_GREEN("Light green", Color(0xFF66BB6A)),
    DARK_ORANGE("Dark orange", Color(0xFFEF6C00)),
    RED("Red", Color(0xFFC62828)),
}

val DefaultActiveColorPreset = ActiveColorPreset.DEFAULT
