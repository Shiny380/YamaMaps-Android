package com.dmcdev.yama.draw

internal fun MapDrawing.withInfo(
    title: String,
    notes: String,
): MapDrawing = copy(
    info = CanvasInfo(
        title = title,
        notes = notes,
    ),
)
