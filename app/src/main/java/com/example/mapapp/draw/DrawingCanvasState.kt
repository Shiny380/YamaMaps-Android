package com.example.mapapp.draw

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import org.maplibre.android.geometry.LatLng

private const val MIN_POINT_DISTANCE_METERS = 3.0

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
    POLYLINE,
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

data class PolylineDrawing(
    val id: Long,
    val points: List<GeoPoint>,
    val color: DrawingColor = DrawingColor.Red,
)

data class DrawingHistorySnapshot(
    val undoHistory: List<List<PolylineDrawing>> = emptyList(),
    val redoHistory: List<List<PolylineDrawing>> = emptyList(),
)

class DrawingCanvasState {
    var selectedMode by mutableStateOf(DrawMode.POLYLINE)
        private set

    var selectedColor by mutableStateOf(DrawingColor.Red)
        private set

    var drawings by mutableStateOf(emptyList<PolylineDrawing>())
        private set

    var activeStroke by mutableStateOf(emptyList<GeoPoint>())
        private set

    private var nextDrawingId by mutableStateOf(0L)
    private var undoHistory by mutableStateOf(emptyList<List<PolylineDrawing>>())
    private var redoHistory by mutableStateOf(emptyList<List<PolylineDrawing>>())

    val hasActiveStroke: Boolean
        get() = activeStroke.isNotEmpty()

    val hasDrawings: Boolean
        get() = drawings.isNotEmpty()

    val hasCanvasContent: Boolean
        get() = hasDrawings || hasActiveStroke

    val canUndo: Boolean
        get() = undoHistory.isNotEmpty()

    val canRedo: Boolean
        get() = redoHistory.isNotEmpty()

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
    }

    fun appendPoint(point: GeoPoint) {
        val lastPoint = activeStroke.lastOrNull()
        if (lastPoint == null) {
            activeStroke = listOf(point)
            return
        }

        if (lastPoint == point || distanceMeters(lastPoint, point) < MIN_POINT_DISTANCE_METERS) {
            return
        }

        activeStroke = activeStroke + point
    }

    fun finishStroke() {
        if (activeStroke.size < 2) {
            activeStroke = emptyList()
            return
        }

        recordHistoryBeforeMutation()
        drawings = drawings + PolylineDrawing(
            id = nextDrawingId,
            points = activeStroke,
            color = selectedColor,
        )
        nextDrawingId += 1
        activeStroke = emptyList()
    }

    fun undo() {
        cancelActiveStroke()
        val previousSnapshot = undoHistory.lastOrNull() ?: return
        redoHistory = appendHistoryEntry(redoHistory, cloneDrawings(drawings))
        undoHistory = undoHistory.dropLast(1)
        applyDrawingSnapshot(previousSnapshot)
    }

    fun redo() {
        cancelActiveStroke()
        val nextSnapshot = redoHistory.lastOrNull() ?: return
        undoHistory = appendHistoryEntry(undoHistory, cloneDrawings(drawings))
        redoHistory = redoHistory.dropLast(1)
        applyDrawingSnapshot(nextSnapshot)
    }

    fun cancelActiveStroke() {
        activeStroke = emptyList()
    }

    fun clear(resetHistory: Boolean = false) {
        val hadDrawings = drawings.isNotEmpty()
        activeStroke = emptyList()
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
        savedDrawings: List<PolylineDrawing>,
        historySnapshot: DrawingHistorySnapshot = DrawingHistorySnapshot(),
        mode: DrawMode = DrawMode.POLYLINE,
    ) {
        selectedMode = mode
        drawings = cloneDrawings(savedDrawings)
        activeStroke = emptyList()
        nextDrawingId = (savedDrawings.maxOfOrNull(PolylineDrawing::id) ?: -1L) + 1L
        undoHistory = cloneHistory(historySnapshot.undoHistory)
        redoHistory = cloneHistory(historySnapshot.redoHistory)
    }

    fun snapshotDrawings(): List<PolylineDrawing> = cloneDrawings(drawings)
    fun snapshotHistory(): DrawingHistorySnapshot = DrawingHistorySnapshot(
        undoHistory = cloneHistory(undoHistory),
        redoHistory = cloneHistory(redoHistory),
    )

    private fun recordHistoryBeforeMutation() {
        undoHistory = appendHistoryEntry(undoHistory, cloneDrawings(drawings))
        redoHistory = emptyList()
    }

    private fun applyDrawingSnapshot(snapshot: List<PolylineDrawing>) {
        drawings = cloneDrawings(snapshot)
        nextDrawingId = (drawings.maxOfOrNull(PolylineDrawing::id) ?: -1L) + 1L
    }

    private fun appendHistoryEntry(
        history: List<List<PolylineDrawing>>,
        snapshot: List<PolylineDrawing>,
    ): List<List<PolylineDrawing>> = history + listOf(snapshot)

    private fun cloneDrawings(source: List<PolylineDrawing>): List<PolylineDrawing> =
        source.map { drawing ->
            drawing.copy(points = drawing.points.toList())
        }

    private fun cloneHistory(source: List<List<PolylineDrawing>>): List<List<PolylineDrawing>> =
        source.map(::cloneDrawings)
}

private fun distanceMeters(first: GeoPoint, second: GeoPoint): Double {
    val latitudeMeters = (second.latitude - first.latitude) * 111_320.0
    val avgLatitudeRadians = Math.toRadians((first.latitude + second.latitude) / 2.0)
    val longitudeMeters =
        (second.longitude - first.longitude) * 111_320.0 * kotlin.math.cos(avgLatitudeRadians)

    return kotlin.math.sqrt(
        latitudeMeters * latitudeMeters + longitudeMeters * longitudeMeters
    )
}
