package com.dmcdev.yama.draw

data class CanvasInfo(
    val title: String? = null,
    val notes: String = "",
) {
    val isEmpty: Boolean
        get() = title == null && notes.isBlank()
}
