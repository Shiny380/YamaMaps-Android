package com.example.mapapp.draw

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import org.maplibre.android.geometry.LatLng
import kotlin.math.cos
import kotlin.math.sqrt

private const val MIN_POINT_DISTANCE_METERS = 3.0
private const val ELLIPSE_SEGMENTS = 48

data class GeoPoint(
    val latitude: Double,
    val longitude: Double,
) {
    fun toLatLng(): LatLng = LatLng(latitude, longitude)

    companion object {
        fun fromLatLng(latLng: LatLng): GeoPoint = GeoPoint(latLng.latitude, latLng.longitude)
    }
}

enum class DrawMode {
    HAND,
    LINE,
    POLYGON,
    RECTANGLE,
    ELLIPSE,
}

data class DrawingColor(
    val label: String,
    val hex: String,
    val swatchColor: Color,
) {
    companion object {
        val Red = DrawingColor("Red", "#FF3B30", Color(0xFFFF3B30))
        val Yellow = DrawingColor("Yellow", "#FFD60A", Color(0xFFFFD60A))
        val Green = DrawingColor("Green", "#34C759", Color(0xFF34C759))
        val Blue = DrawingColor("Blue", "#0A84FF", Color(0xFF0A84FF))
        val Black = DrawingColor("Black", "#1C1C1E", Color(0xFF1C1C1E))
        val White = DrawingColor("White", "#FFFFFF", Color(0xFFFFFFFF))

        val options = listOf(Red, Yellow, Green, Blue, Black, White)
    }
}

data class MapDrawing(
    val id: Long,
    val mode: DrawMode,
    val points: List<GeoPoint>,
    val color: DrawingColor = DrawingColor.Red,
)

data class DrawingHistorySnapshot(
    val undoHistory: List<List<MapDrawing>> = emptyList(),
    val redoHistory: List<List<MapDrawing>> = emptyList(),
)

class DrawingCanvasState {
    var selectedMode by mutableStateOf(DrawMode.LINE)
        private set

    var selectedColor by mutableStateOf(DrawingColor.Red)
        private set

    var drawings by mutableStateOf(emptyList<MapDrawing>())
        private set

    var activeStroke by mutableStateOf(emptyList<GeoPoint>())
        private set

    private var nextDrawingId by mutableStateOf(0L)
    private var undoHistory by mutableStateOf(emptyList<List<MapDrawing>>())
    private var redoHistory by mutableStateOf(emptyList<List<MapDrawing>>())
    private var activeUndoHistory by mutableStateOf(emptyList<List<GeoPoint>>())
    private var activeRedoHistory by mutableStateOf(emptyList<List<GeoPoint>>())

    val hasActiveStroke: Boolean
        get() = activeStroke.isNotEmpty()

    val hasDrawings: Boolean
        get() = drawings.isNotEmpty()

    val hasCanvasContent: Boolean
        get() = hasDrawings || hasActiveStroke

    val canUndo: Boolean
        get() = activeUndoHistory.isNotEmpty() || undoHistory.isNotEmpty()

    val canRedo: Boolean
        get() = activeRedoHistory.isNotEmpty() || redoHistory.isNotEmpty()

    val canCompleteActiveShape: Boolean
        get() = when (selectedMode) {
            DrawMode.HAND -> false
            DrawMode.LINE, DrawMode.RECTANGLE, DrawMode.ELLIPSE -> activeStroke.size >= 2
            DrawMode.POLYGON -> activeStroke.size >= 3
        }

    fun setMode(mode: DrawMode) {
        if (selectedMode == mode) {
            return
        }

        selectedMode = mode
        cancelActiveStroke()
    }

    fun setColor(color: DrawingColor) {
        selectedColor = color
    }

    fun startStroke(point: GeoPoint) {
        activeStroke = listOf(point)
        clearActivePointHistory()
    }

    fun updateDragPoint(point: GeoPoint) {
        val start = activeStroke.firstOrNull() ?: return
        activeStroke = listOf(start, point)
    }

    fun appendPoint(point: GeoPoint) {
        val lastPoint = activeStroke.lastOrNull()
        if (lastPoint == null) {
            recordPointHistoryBeforeMutation()
            activeStroke = listOf(point)
            return
        }

        if (lastPoint == point || distanceMeters(lastPoint, point) < MIN_POINT_DISTANCE_METERS) {
            return
        }

        recordPointHistoryBeforeMutation()
        activeStroke = activeStroke + point
    }

    fun finishStroke() {
        val committedPoints = buildCommittedShapePoints() ?: run {
            activeStroke = emptyList()
            return
        }

        recordHistoryBeforeMutation()
        drawings = drawings + MapDrawing(
            id = nextDrawingId,
            mode = selectedMode,
            points = committedPoints,
            color = selectedColor,
        )
        nextDrawingId += 1
        activeStroke = emptyList()
        clearActivePointHistory()
    }

    fun activePreviewPoints(): List<GeoPoint> = when (selectedMode) {
        DrawMode.RECTANGLE -> activeStroke.takeIf { it.size >= 2 }?.let {
            rectanglePoints(it.first(), it.last())
        } ?: emptyList()

        DrawMode.ELLIPSE -> activeStroke.takeIf { it.size >= 2 }?.let {
            ellipsePoints(it.first(), it.last())
        } ?: emptyList()

        DrawMode.POLYGON -> activeStroke
        DrawMode.LINE -> activeStroke
        DrawMode.HAND -> emptyList()
    }

    fun undo() {
        if (selectedMode.usesPointUndoRedo && activeUndoHistory.isNotEmpty()) {
            val previousStroke = activeUndoHistory.last()
            activeRedoHistory = appendPointHistoryEntry(activeRedoHistory, activeStroke.toList())
            activeUndoHistory = activeUndoHistory.dropLast(1)
            activeStroke = previousStroke
            return
        }

        if (tryRestoreLastCommittedShapeToActiveStroke()) {
            return
        }

        cancelActiveStroke()
        val previousSnapshot = undoHistory.lastOrNull() ?: return
        redoHistory = appendHistoryEntry(redoHistory, cloneDrawings(drawings))
        undoHistory = undoHistory.dropLast(1)
        applyDrawingSnapshot(previousSnapshot)
    }

    fun redo() {
        if (selectedMode.usesPointUndoRedo && activeRedoHistory.isNotEmpty()) {
            val nextStroke = activeRedoHistory.last()
            activeUndoHistory = appendPointHistoryEntry(activeUndoHistory, activeStroke.toList())
            activeRedoHistory = activeRedoHistory.dropLast(1)
            activeStroke = nextStroke
            return
        }

        cancelActiveStroke()
        val nextSnapshot = redoHistory.lastOrNull() ?: return
        undoHistory = appendHistoryEntry(undoHistory, cloneDrawings(drawings))
        redoHistory = redoHistory.dropLast(1)
        applyDrawingSnapshot(nextSnapshot)
    }

    fun cancelActiveStroke() {
        activeStroke = emptyList()
        clearActivePointHistory()
    }

    fun clear(resetHistory: Boolean = false) {
        val hadDrawings = drawings.isNotEmpty()
        activeStroke = emptyList()
        clearActivePointHistory()
        if (resetHistory) {
            drawings = emptyList()
            nextDrawingId = 0L
            undoHistory = emptyList()
            redoHistory = emptyList()
            return
        }

        if (!hadDrawings) {
            return
        }

        recordHistoryBeforeMutation()
        drawings = emptyList()
        nextDrawingId = 0L
    }

    fun loadCanvas(
        savedDrawings: List<MapDrawing>,
        historySnapshot: DrawingHistorySnapshot = DrawingHistorySnapshot(),
        mode: DrawMode = DrawMode.LINE,
    ) {
        selectedMode = mode
        drawings = cloneDrawings(savedDrawings)
        activeStroke = emptyList()
        clearActivePointHistory()
        nextDrawingId = (savedDrawings.maxOfOrNull(MapDrawing::id) ?: -1L) + 1L
        undoHistory = cloneHistory(historySnapshot.undoHistory)
        redoHistory = cloneHistory(historySnapshot.redoHistory)
    }

    fun snapshotDrawings(): List<MapDrawing> = cloneDrawings(drawings)
    fun snapshotHistory(): DrawingHistorySnapshot = DrawingHistorySnapshot(
        undoHistory = cloneHistory(undoHistory),
        redoHistory = cloneHistory(redoHistory),
    )

    private fun buildCommittedShapePoints(): List<GeoPoint>? = when (selectedMode) {
        DrawMode.HAND -> null
        DrawMode.LINE -> activeStroke.takeIf { it.size >= 2 }
        DrawMode.POLYGON -> activeStroke.takeIf { it.size >= 3 }
        DrawMode.RECTANGLE -> activeStroke.takeIf { it.size >= 2 }?.let {
            rectanglePoints(it.first(), it.last())
        }

        DrawMode.ELLIPSE -> activeStroke.takeIf { it.size >= 2 }?.let {
            ellipsePoints(it.first(), it.last())
        }
    }

    private fun recordHistoryBeforeMutation() {
        undoHistory = appendHistoryEntry(undoHistory, cloneDrawings(drawings))
        redoHistory = emptyList()
    }

    private fun applyDrawingSnapshot(snapshot: List<MapDrawing>) {
        drawings = cloneDrawings(snapshot)
        nextDrawingId = (drawings.maxOfOrNull(MapDrawing::id) ?: -1L) + 1L
    }

    private fun appendHistoryEntry(
        history: List<List<MapDrawing>>,
        snapshot: List<MapDrawing>,
    ): List<List<MapDrawing>> = history + listOf(snapshot)

    private fun recordPointHistoryBeforeMutation() {
        if (!selectedMode.usesPointUndoRedo) {
            return
        }

        activeUndoHistory = appendPointHistoryEntry(activeUndoHistory, activeStroke.toList())
        activeRedoHistory = emptyList()
    }

    private fun clearActivePointHistory() {
        activeUndoHistory = emptyList()
        activeRedoHistory = emptyList()
    }

    private fun tryRestoreLastCommittedShapeToActiveStroke(): Boolean {
        if (!selectedMode.usesPointUndoRedo || activeStroke.isNotEmpty()) {
            return false
        }

        val lastDrawing = drawings.lastOrNull() ?: return false
        if (lastDrawing.mode != selectedMode || lastDrawing.points.size < 2) {
            return false
        }

        recordHistoryBeforeMutation()
        drawings = drawings.dropLast(1)
        activeStroke = lastDrawing.points.toList()
        activeUndoHistory = activeStroke
            .indices
            .drop(1)
            .map { index -> activeStroke.take(index) }
        activeRedoHistory = emptyList()
        return true
    }

    private fun appendPointHistoryEntry(
        history: List<List<GeoPoint>>,
        snapshot: List<GeoPoint>,
    ): List<List<GeoPoint>> = history + listOf(snapshot)

    private fun cloneDrawings(source: List<MapDrawing>): List<MapDrawing> =
        source.map { drawing ->
            drawing.copy(points = drawing.points.toList())
        }

    private fun cloneHistory(source: List<List<MapDrawing>>): List<List<MapDrawing>> =
        source.map(::cloneDrawings)
}

private val DrawMode.usesPointUndoRedo: Boolean
    get() = this == DrawMode.LINE || this == DrawMode.POLYGON

private fun rectanglePoints(firstCorner: GeoPoint, secondCorner: GeoPoint): List<GeoPoint> {
    val minLatitude = minOf(firstCorner.latitude, secondCorner.latitude)
    val maxLatitude = maxOf(firstCorner.latitude, secondCorner.latitude)
    val minLongitude = minOf(firstCorner.longitude, secondCorner.longitude)
    val maxLongitude = maxOf(firstCorner.longitude, secondCorner.longitude)

    return listOf(
        GeoPoint(latitude = minLatitude, longitude = minLongitude),
        GeoPoint(latitude = minLatitude, longitude = maxLongitude),
        GeoPoint(latitude = maxLatitude, longitude = maxLongitude),
        GeoPoint(latitude = maxLatitude, longitude = minLongitude),
    )
}

private fun ellipsePoints(firstCorner: GeoPoint, secondCorner: GeoPoint): List<GeoPoint> {
    val centerLatitude = (firstCorner.latitude + secondCorner.latitude) / 2.0
    val centerLongitude = (firstCorner.longitude + secondCorner.longitude) / 2.0
    val radiusLatitude = kotlin.math.abs(secondCorner.latitude - firstCorner.latitude) / 2.0
    val radiusLongitude = kotlin.math.abs(secondCorner.longitude - firstCorner.longitude) / 2.0

    if (radiusLatitude == 0.0 || radiusLongitude == 0.0) {
        return emptyList()
    }

    return (0 until ELLIPSE_SEGMENTS).map { index ->
        val theta = (2.0 * Math.PI * index) / ELLIPSE_SEGMENTS
        GeoPoint(
            latitude = centerLatitude + (radiusLatitude * kotlin.math.sin(theta)),
            longitude = centerLongitude + (radiusLongitude * cos(theta)),
        )
    }
}

private fun distanceMeters(first: GeoPoint, second: GeoPoint): Double {
    val latitudeMeters = (second.latitude - first.latitude) * 111_320.0
    val avgLatitudeRadians = Math.toRadians((first.latitude + second.latitude) / 2.0)
    val longitudeMeters =
        (second.longitude - first.longitude) * 111_320.0 * cos(avgLatitudeRadians)

    return sqrt(
        latitudeMeters * latitudeMeters + longitudeMeters * longitudeMeters
    )
}
