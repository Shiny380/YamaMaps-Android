package com.dmcdev.yama.draw

internal enum class CanvasCountedDrawingType(
    val featureType: DrawingFeatureType,
    val label: String,
) {
    Point(featureType = DrawingFeatureType.POI, label = "Point"),
    Line(featureType = DrawingFeatureType.LINE, label = "Line"),
    Polygon(featureType = DrawingFeatureType.POLYGON, label = "Polygon"),
    Rectangle(featureType = DrawingFeatureType.RECTANGLE, label = "Rectangle"),
    Ellipse(featureType = DrawingFeatureType.ELLIPSE, label = "Ellipse"),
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
    val countsByFeatureType = drawings
        .groupingBy(MapDrawing::featureType)
        .eachCount()

    val typeCounts = CanvasCountedDrawingType.entries.map { type ->
        CanvasDrawingTypeCount(
            type = type,
            count = countsByFeatureType[type.featureType] ?: 0,
        )
    }

    return CanvasDrawingStats(
        totalDrawings = typeCounts.sumOf(CanvasDrawingTypeCount::count),
        typeCounts = typeCounts,
    )
}
