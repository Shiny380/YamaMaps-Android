package com.dmcdev.yama.draw

internal enum class CanvasCountedDrawingType(
    val mode: DrawMode,
    val label: String,
) {
    Point(mode = DrawMode.POI, label = "Point"),
    Line(mode = DrawMode.LINE, label = "Line"),
    Polygon(mode = DrawMode.POLYGON, label = "Polygon"),
    Rectangle(mode = DrawMode.RECTANGLE, label = "Rectangle"),
    Ellipse(mode = DrawMode.ELLIPSE, label = "Ellipse"),
}

internal data class CanvasDrawingTypeCount(
    val type: CanvasCountedDrawingType,
    val count: Int,
)

internal data class CanvasDrawingStats(
    val totalDrawings: Int,
    val typeCounts: List<CanvasDrawingTypeCount>,
)

internal fun calculateCanvasDrawingStats(
    drawings: List<MapDrawing>,
): CanvasDrawingStats {
    val countsByMode = drawings
        .groupingBy(MapDrawing::mode)
        .eachCount()

    val typeCounts = CanvasCountedDrawingType.entries.map { type ->
        CanvasDrawingTypeCount(
            type = type,
            count = countsByMode[type.mode] ?: 0,
        )
    }

    return CanvasDrawingStats(
        totalDrawings = typeCounts.sumOf(CanvasDrawingTypeCount::count),
        typeCounts = typeCounts,
    )
}
