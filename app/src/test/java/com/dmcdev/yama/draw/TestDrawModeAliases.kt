package com.dmcdev.yama.draw

typealias DrawMode = DrawingToolMode

fun DrawingCanvasState.setMode(mode: DrawingToolMode) {
    setTool(mode)
}
