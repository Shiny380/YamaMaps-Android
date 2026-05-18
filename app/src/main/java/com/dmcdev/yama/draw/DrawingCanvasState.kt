package com.dmcdev.yama.draw

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import com.dmcdev.yama.draw.snap.SnapAnchor
import org.maplibre.android.geometry.LatLng
import kotlin.math.cos

private const val MIN_POINT_DISTANCE_METERS = 20.0
private const val ERASER_HIT_RADIUS_METERS = 8.0
private const val MAX_DRAWING_HISTORY_ENTRIES = 100
private const val MAX_ACTIVE_STROKE_HISTORY_ENTRIES = 200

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
    POI,
    LINE,
    POLYGON,
    RECTANGLE,
    ELLIPSE,
    ERASER,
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
    val geometry: DrawingGeometry,
    val color: DrawingColor = DrawingColor.Red,
    val info: CanvasInfo = CanvasInfo(),
    val measurements: DrawingMeasurements = DrawingMeasurements.from(
        mode = mode,
        geometry = geometry,
    ),
) {
    constructor(
        id: Long,
        mode: DrawMode,
        points: List<GeoPoint>,
        color: DrawingColor = DrawingColor.Red,
        info: CanvasInfo = CanvasInfo(),
    ) : this(
        id = id,
        mode = mode,
        geometry = drawingGeometryForMode(mode = mode, points = points),
        color = color,
        info = info,
    )

    val points: List<GeoPoint>
        get() = geometry.renderPoints()

    val name: String
        get() = info.title.orEmpty()

    val notes: String
        get() = info.notes
}

data class DrawingHistorySnapshot(
    val undoHistory: List<List<MapDrawing>> = emptyList(),
    val redoHistory: List<List<MapDrawing>> = emptyList(),
)


data class ActiveEditTransaction(
    val drawingId: Long,
    val target: DrawingHitTarget,
    val historyRecorded: Boolean = false,
)

data class ContinuedDrawingSession(
    val sourceDrawingId: Long,
)

class DrawingCanvasState {
    var selectedMode by mutableStateOf(DrawMode.HAND)
        private set

    var selectedColor by mutableStateOf(DrawingColor.Red)
        private set

    var drawings by mutableStateOf(emptyList<MapDrawing>())
        private set

    var activeStroke by mutableStateOf(emptyList<GeoPoint>())
        private set

    var isPathSnapEnabled by mutableStateOf(false)
        private set

    var lastPathSnapAnchor by mutableStateOf<SnapAnchor?>(null)
        private set

    private var activeShapeRotationDegrees by mutableStateOf<Double?>(null)

    var selectedDrawingId by mutableStateOf<Long?>(null)
        private set

    var selectedHitTarget by mutableStateOf<DrawingHitTarget?>(null)
        private set

    var pendingContextualActionTarget by mutableStateOf<DrawingHitTarget?>(null)
        private set

    var activeEditTransaction by mutableStateOf<ActiveEditTransaction?>(null)
        private set

    var continuedDrawingSession by mutableStateOf<ContinuedDrawingSession?>(null)
        private set

    var isFreehandContinuationActive by mutableStateOf(false)
        private set

    private var nextDrawingId by mutableStateOf(0L)
    private var undoHistory by mutableStateOf(emptyList<List<MapDrawing>>())
    private var redoHistory by mutableStateOf(emptyList<List<MapDrawing>>())
    private var activeStrokeUndoHistory by mutableStateOf(emptyList<List<GeoPoint>>())
    private var activeStrokeRedoHistory by mutableStateOf(emptyList<List<GeoPoint>>())
    private var isFreehandHistoryGroupActive = false
    private var hasRecordedFreehandHistoryGroup = false

    val hasActiveStroke: Boolean
        get() = activeStroke.isNotEmpty()

    val hasDrawings: Boolean
        get() = drawings.isNotEmpty()

    val hasCanvasContent: Boolean
        get() = hasDrawings || hasActiveStroke

    val canUndo: Boolean
        get() = undoHistory.isNotEmpty() || canUndoActiveStroke()

    val canRedo: Boolean
        get() = redoHistory.isNotEmpty() || canRedoActiveStroke()

    val canCompleteActiveShape: Boolean
        get() = when (selectedMode) {
            DrawMode.HAND, DrawMode.POI, DrawMode.ERASER, DrawMode.RECTANGLE, DrawMode.ELLIPSE ->
                false

            DrawMode.LINE -> activeStroke.size >= 2
            DrawMode.POLYGON -> activeStroke.size >= 3
        }

    val canCancelActiveShape: Boolean
        get() = when (selectedMode) {
            DrawMode.LINE, DrawMode.POLYGON -> hasActiveStroke
            DrawMode.HAND, DrawMode.POI, DrawMode.RECTANGLE, DrawMode.ELLIPSE, DrawMode.ERASER ->
                false
        }

    fun setMode(mode: DrawMode) {
        if (selectedMode == mode) {
            return
        }

        selectedMode = mode
        cancelActiveStroke()
        clearSelectionState()
    }

    fun updatePathSnapEnabled(enabled: Boolean) {
        isPathSnapEnabled = enabled
        if (!enabled) {
            clearPathSnapAnchor()
        }
    }

    fun updatePathSnapAnchor(anchor: SnapAnchor?) {
        lastPathSnapAnchor = anchor
    }

    fun clearPathSnapAnchor() {
        lastPathSnapAnchor = null
    }

    fun setColor(color: DrawingColor) {
        val selectedId = selectedDrawingId
        if (selectedId != null) {
            val selectedDrawing = drawings.firstOrNull { it.id == selectedId } ?: run {
                clearSelectionState()
                selectedColor = color
                return
            }
            if (selectedDrawing.color == color) {
                selectedColor = color
                return
            }

            recordHistoryBeforeMutation()
            drawings = drawings.map { drawing ->
                if (drawing.id == selectedId) {
                    drawing.copy(color = color)
                } else {
                    drawing
                }
            }
        }
        selectedColor = color
    }

    fun startStroke(point: GeoPoint, rotationDegrees: Double? = null) {
        if (selectedMode == DrawMode.POI) {
            createPoiDrawing(point)
            return
        }
        endFreehandHistoryGroup()
        clearActiveStrokeHistory()
        clearPathSnapAnchor()
        activeStroke = listOf(point)
        activeShapeRotationDegrees = rotationDegrees.takeIf {
            selectedMode == DrawMode.RECTANGLE || selectedMode == DrawMode.ELLIPSE
        }
        isFreehandContinuationActive = false
    }

    fun updateDragPoint(point: GeoPoint) {
        val start = activeStroke.firstOrNull() ?: return
        clearPathSnapAnchor()
        activeStroke = listOf(start, point)
    }

    fun appendPoint(point: GeoPoint) {
        val lastPoint = activeStroke.lastOrNull()
        if (lastPoint == null) {
            clearActiveStrokeHistory()
            activeStroke = listOf(point)
            activeShapeRotationDegrees = null
            return
        }

        if (lastPoint == point || distanceMeters(lastPoint, point) < MIN_POINT_DISTANCE_METERS) {
            return
        }

        recordActiveStrokeHistoryBeforeMutation()
        activeStroke = activeStroke + point
    }

    fun appendPoints(points: List<GeoPoint>) {
        if (points.isEmpty()) {
            return
        }

        val startingStroke = activeStroke
        val startedEmpty = startingStroke.isEmpty()
        var updatedStroke = startingStroke
        var mutated = false
        var recordedHistory = false

        if (startedEmpty) {
            clearActiveStrokeHistory()
            activeShapeRotationDegrees = null
        }

        points.forEach { point ->
            val lastPoint = updatedStroke.lastOrNull()
            if (lastPoint == null) {
                updatedStroke = listOf(point)
                mutated = true
                return@forEach
            }

            if (lastPoint == point || distanceMeters(
                    lastPoint,
                    point
                ) < MIN_POINT_DISTANCE_METERS
            ) {
                return@forEach
            }

            if (!startedEmpty && !recordedHistory) {
                recordActiveStrokeHistoryBeforeMutation()
                recordedHistory = true
            }
            updatedStroke = updatedStroke + point
            mutated = true
        }

        if (mutated) {
            activeStroke = updatedStroke
        }
    }

    fun reverseActiveStroke() {
        if (activeStroke.size < 2) return
        if (selectedMode == DrawMode.LINE || selectedMode == DrawMode.POLYGON) {
            activeStrokeUndoHistory =
                appendActiveStrokeHistoryEntry(activeStrokeUndoHistory, activeStroke.toList())
            activeStrokeRedoHistory = emptyList()
        }
        activeStroke = activeStroke.reversed()
        clearPathSnapAnchor()
    }

    fun beginActiveStrokeEdit() {
        if (selectedMode != DrawMode.LINE && selectedMode != DrawMode.POLYGON) {
            return
        }
        if (activeStroke.isEmpty()) {
            return
        }
        activeStrokeUndoHistory =
            appendActiveStrokeHistoryEntry(activeStrokeUndoHistory, activeStroke.toList())
        activeStrokeRedoHistory = emptyList()
        clearPathSnapAnchor()
    }

    fun beginFreehandHistoryGroup() {
        if (selectedMode != DrawMode.LINE) {
            return
        }
        isFreehandHistoryGroupActive = true
        hasRecordedFreehandHistoryGroup = false
    }

    fun endFreehandHistoryGroup() {
        isFreehandHistoryGroupActive = false
        hasRecordedFreehandHistoryGroup = false
    }

    fun finishStroke() {
        val committedGeometry = buildCommittedShapeGeometry() ?: run {
            endFreehandHistoryGroup()
            activeStroke = emptyList()
            activeShapeRotationDegrees = null
            continuedDrawingSession = null
            isFreehandContinuationActive = false
            clearPathSnapAnchor()
            return
        }

        val committedPoints = committedGeometry.renderPoints()

        if (selectedMode == DrawMode.ERASER) {
            eraseDrawingsAlongStroke(committedPoints)
            endFreehandHistoryGroup()
            activeStroke = emptyList()
            activeShapeRotationDegrees = null
            continuedDrawingSession = null
            isFreehandContinuationActive = false
            clearPathSnapAnchor()
            return
        }

        recordHistoryBeforeMutation()
        val continuation = continuedDrawingSession
        if (continuation != null) {
            drawings = drawings.map { drawing ->
                if (drawing.id != continuation.sourceDrawingId) {
                    drawing
                } else {
                    drawing.withUpdatedShape(
                        mode = selectedMode,
                        geometry = committedGeometry.deepCopy(),
                        color = selectedColor,
                    )
                }
            }
            selectDrawing(continuation.sourceDrawingId)
        } else {
            drawings = drawings + MapDrawing(
                id = nextDrawingId,
                mode = selectedMode,
                geometry = committedGeometry,
                color = selectedColor,
            )
            nextDrawingId += 1
        }
        activeStroke = emptyList()
        activeShapeRotationDegrees = null
        continuedDrawingSession = null
        isFreehandContinuationActive = false
        clearPathSnapAnchor()
        endFreehandHistoryGroup()
        clearActiveStrokeHistory()
    }

    fun updateFreehandContinuationActive(active: Boolean) {
        isFreehandContinuationActive = active
    }

    fun activePreviewPoints(): List<GeoPoint> = when (selectedMode) {
        DrawMode.RECTANGLE,
        DrawMode.ELLIPSE -> buildActiveDragShapeGeometry()?.renderPoints() ?: emptyList()

        DrawMode.POI -> emptyList()
        DrawMode.POLYGON -> activeStroke
        DrawMode.LINE -> activeStroke
        DrawMode.ERASER -> activeStroke
        DrawMode.HAND -> emptyList()
    }

    fun undo() {
        if (undoActiveStroke()) {
            return
        }

        clearActiveStroke()
        val previousSnapshot = undoHistory.lastOrNull() ?: return
        redoHistory = appendHistoryEntry(redoHistory, cloneDrawings(drawings))
        undoHistory = undoHistory.dropLast(1)
        applyDrawingSnapshot(previousSnapshot)
    }

    fun redo() {
        if (redoActiveStroke()) {
            return
        }

        clearActiveStroke()
        val nextSnapshot = redoHistory.lastOrNull() ?: return
        undoHistory = appendHistoryEntry(undoHistory, cloneDrawings(drawings))
        redoHistory = redoHistory.dropLast(1)
        applyDrawingSnapshot(nextSnapshot)
    }

    fun cancelActiveStroke() {
        endFreehandHistoryGroup()
        clearActiveStroke()
    }

    fun clear(resetHistory: Boolean = false) {
        clearSelectionState()
        endFreehandHistoryGroup()
        val hadDrawings = drawings.isNotEmpty()
        activeStroke = emptyList()
        activeShapeRotationDegrees = null
        if (resetHistory) {
            drawings = emptyList()
            nextDrawingId = 0L
            undoHistory = emptyList()
            redoHistory = emptyList()
            clearActiveStrokeHistory()
            return
        }

        if (!hadDrawings) {
            return
        }

        recordHistoryBeforeMutation()
        drawings = emptyList()
        nextDrawingId = 0L
    }

    fun resetToDefaults(resetHistory: Boolean = true) {
        selectedMode = DrawMode.HAND
        selectedColor = DrawingColor.Red
        clear(resetHistory = resetHistory)
    }

    fun loadCanvas(
        savedDrawings: List<MapDrawing>,
        historySnapshot: DrawingHistorySnapshot = DrawingHistorySnapshot(),
        mode: DrawMode = DrawMode.HAND,
    ) {
        selectedMode = mode
        drawings = cloneDrawings(savedDrawings)
        clearActiveStroke()
        clearSelectionState()
        nextDrawingId = (savedDrawings.maxOfOrNull(MapDrawing::id) ?: -1L) + 1L
        undoHistory = cloneHistory(historySnapshot.undoHistory)
        redoHistory = cloneHistory(historySnapshot.redoHistory)
    }

    fun snapshotDrawings(): List<MapDrawing> = cloneDrawings(drawings)
    fun snapshotHistory(): DrawingHistorySnapshot = DrawingHistorySnapshot(
        undoHistory = cloneHistory(undoHistory),
        redoHistory = cloneHistory(redoHistory),
    )

    fun selectDrawing(
        drawingId: Long,
        target: DrawingHitTarget = DrawingHitTarget.DrawingBody(drawingId)
    ) {
        val drawing = drawings.firstOrNull { it.id == drawingId }
        if (drawing == null) {
            clearSelectionState()
            return
        }
        selectedMode = DrawMode.HAND
        selectedColor = drawing.color
        selectedDrawingId = drawingId
        selectedHitTarget = target
        pendingContextualActionTarget = null
        activeEditTransaction = null
    }

    fun beginContinuation(target: DrawingHitTarget): Boolean {
        if (hasActiveStroke) return false

        val drawingId = when (target) {
            is DrawingHitTarget.Vertex -> target.drawingId
            is DrawingHitTarget.Endpoint -> target.drawingId
            else -> return false
        }
        val drawing = drawings.firstOrNull { it.id == drawingId } ?: return false
        if (selectedDrawingId != drawingId) {
            return false
        }

        val continuationMode = drawing.mode
        val resumedPoints = when {
            continuationMode == DrawMode.LINE &&
                    target is DrawingHitTarget.Endpoint -> {
                drawing.pointListGeometryOrNull()
                    ?.points
                    ?.takeIf { it.size >= 2 }
                    ?.let { points ->
                        if (target.endpointIndex == 0) points.reversed() else points
                    }
            }

            continuationMode == DrawMode.POLYGON &&
                    target is DrawingHitTarget.Vertex -> {
                drawing.pointListGeometryOrNull()
                    ?.points
                    ?.takeIf { it.size >= 3 && target.vertexIndex in it.indices }
                    ?.let { points ->
                        points.drop(target.vertexIndex + 1) + points.take(target.vertexIndex + 1)
                    }
            }

            else -> null
        } ?: return false

        clearActiveStrokeHistory()
        activeStroke = resumedPoints
        activeShapeRotationDegrees = null
        clearPathSnapAnchor()
        selectedMode = continuationMode
        selectedColor = drawing.color
        selectedDrawingId = null
        selectedHitTarget = null
        pendingContextualActionTarget = null
        activeEditTransaction = null
        continuedDrawingSession = ContinuedDrawingSession(sourceDrawingId = drawing.id)
        return true
    }

    fun beginEditTransaction(target: DrawingHitTarget) {
        val drawingId = when (target) {
            is DrawingHitTarget.DrawingBody -> target.drawingId
            is DrawingHitTarget.Vertex -> target.drawingId
            is DrawingHitTarget.Segment -> target.drawingId
            is DrawingHitTarget.Endpoint -> target.drawingId
            is DrawingHitTarget.RectangleCorner -> target.drawingId
            is DrawingHitTarget.EllipseCenter -> target.drawingId
            is DrawingHitTarget.EllipseAxisHandle -> target.drawingId
            is DrawingHitTarget.ShapeRotateHandle -> target.drawingId
            DrawingHitTarget.LocationPuck -> return
        }
        activeEditTransaction = ActiveEditTransaction(
            drawingId = drawingId,
            target = target,
            historyRecorded = false,
        )
    }

    fun endEditTransaction() {
        val transaction = activeEditTransaction
        if (transaction != null) {
            refreshMeasurementsForDrawing(transaction.drawingId)
        }
        activeEditTransaction = null
    }

    fun clearSelectionState() {
        selectedDrawingId = null
        selectedHitTarget = null
        pendingContextualActionTarget = null
        activeEditTransaction = null
    }

    fun clearSelectionIfDrawingMissing() {
        syncSelectionFromDrawings()
    }

    fun activeStrokeHighlightPoints(): Pair<GeoPoint?, GeoPoint?> {
        val start = activeStroke.firstOrNull()
        val latest = activeStroke.lastOrNull()
        return start to latest
    }

    fun updateActiveStrokeVertex(
        vertexIndex: Int,
        newPoint: GeoPoint,
    ) {
        if (selectedMode != DrawMode.LINE && selectedMode != DrawMode.POLYGON) {
            return
        }
        if (vertexIndex !in activeStroke.indices) {
            return
        }
        if (activeStroke[vertexIndex] == newPoint) {
            return
        }

        clearPathSnapAnchor()
        activeStroke = activeStroke.toMutableList().apply {
            this[vertexIndex] = newPoint
        }
    }

    fun updateDrawingVertex(
        drawingId: Long,
        vertexIndex: Int,
        newPoint: GeoPoint,
    ) {
        val drawing = drawings.firstOrNull { it.id == drawingId } ?: return
        val geometry = drawing.pointListGeometryOrNull() ?: return
        if (vertexIndex !in geometry.points.indices) return
        if (geometry.points[vertexIndex] == newPoint) return

        val refreshMeasurements = activeEditTransaction == null
        maybeRecordHistoryForEdit(
            target = DrawingHitTarget.Vertex(drawingId = drawingId, vertexIndex = vertexIndex),
        )
        drawings = drawings.map { current ->
            if (current.id != drawingId) {
                current
            } else {
                current.withUpdatedShape(
                    geometry = geometry.copy(
                        points = geometry.points.toMutableList().apply {
                            this[vertexIndex] = newPoint
                        },
                    ),
                    refreshMeasurements = refreshMeasurements,
                )
            }
        }
    }

    fun replaceDrawingPoints(
        drawingId: Long,
        target: DrawingHitTarget,
        newPoints: List<GeoPoint>,
    ) {
        val drawing = drawings.firstOrNull { it.id == drawingId } ?: return
        val geometry = drawing.pointListGeometryOrNull() ?: return
        if (geometry.points == newPoints) return
        if (newPoints.isEmpty()) return

        val refreshMeasurements = activeEditTransaction == null
        maybeRecordHistoryForEdit(target = target)
        drawings = drawings.map { current ->
            if (current.id != drawingId) {
                current
            } else {
                current.withUpdatedShape(
                    geometry = PointListGeometry(newPoints.toList()),
                    refreshMeasurements = refreshMeasurements,
                )
            }
        }
    }

    fun translateDrawing(
        drawingId: Long,
        target: DrawingHitTarget,
        deltaLatitude: Double,
        deltaLongitude: Double,
    ) {
        if (deltaLatitude == 0.0 && deltaLongitude == 0.0) return
        val drawing = drawings.firstOrNull { it.id == drawingId } ?: return
        val translatedGeometry = drawing.geometry.translateBy(deltaLatitude, deltaLongitude)
        if (drawing.geometry == translatedGeometry) return

        val refreshMeasurements = activeEditTransaction == null
        maybeRecordHistoryForEdit(target = target)
        drawings = drawings.map { current ->
            if (current.id != drawingId) {
                current
            } else {
                current.withUpdatedShape(
                    geometry = translatedGeometry,
                    refreshMeasurements = refreshMeasurements,
                )
            }
        }
    }

    fun updatePoiElevation(
        drawingId: Long,
        elevationMeters: Double?,
    ) {
        val drawing = drawings.firstOrNull { it.id == drawingId } ?: return
        if (drawing.mode != DrawMode.POI) {
            return
        }
        if (drawing.measurements.poiElevationMeters == elevationMeters) {
            return
        }

        drawings = drawings.map { current ->
            if (current.id == drawingId) {
                current.withPoiElevationMeters(elevationMeters)
            } else {
                current
            }
        }
    }

    fun updateDrawingInfo(
        drawingId: Long,
        title: String,
        notes: String,
    ) {
        val drawing = drawings.firstOrNull { it.id == drawingId } ?: return
        val updatedInfo = drawing.info.copy(
            title = title.trim().takeUnless(String::isEmpty),
            notes = notes,
        )
        if (drawing.info == updatedInfo) {
            return
        }

        recordHistoryBeforeMutation()
        drawings = drawings.map { current ->
            if (current.id == drawingId) {
                current.copy(info = updatedInfo)
            } else {
                current
            }
        }
        syncSelectionFromDrawings()
    }

    fun updateRectangleCorner(
        drawingId: Long,
        corner: RectangleCornerHandle,
        newPoint: GeoPoint,
    ) {
        val drawing = drawings.firstOrNull { it.id == drawingId } ?: return
        val geometry = drawing.geometry as? RectangleGeometry ?: return
        val updatedGeometry = geometry.moveCorner(corner, newPoint)
        if (geometry == updatedGeometry) return

        val refreshMeasurements = activeEditTransaction == null
        maybeRecordHistoryForEdit(
            target = DrawingHitTarget.RectangleCorner(drawingId = drawingId, corner = corner),
        )
        drawings = drawings.map { current ->
            if (current.id != drawingId) {
                current
            } else {
                current.withUpdatedShape(
                    geometry = updatedGeometry,
                    refreshMeasurements = refreshMeasurements,
                )
            }
        }
    }

    fun updateEllipseAxisHandle(
        drawingId: Long,
        axis: EllipseAxis,
        newPoint: GeoPoint,
    ) {
        val drawing = drawings.firstOrNull { it.id == drawingId } ?: return
        val geometry = drawing.geometry as? EllipseGeometry ?: return
        val updatedGeometry = geometry.moveAxisHandle(axis, newPoint)
        if (geometry == updatedGeometry) return

        val refreshMeasurements = activeEditTransaction == null
        maybeRecordHistoryForEdit(
            target = DrawingHitTarget.EllipseAxisHandle(drawingId = drawingId, axis = axis),
        )
        drawings = drawings.map { current ->
            if (current.id != drawingId) {
                current
            } else {
                current.withUpdatedShape(
                    geometry = updatedGeometry,
                    refreshMeasurements = refreshMeasurements,
                )
            }
        }
    }

    fun updateShapeRotation(
        drawingId: Long,
        newHandlePoint: GeoPoint,
    ) {
        val drawing = drawings.firstOrNull { it.id == drawingId } ?: return
        val updatedGeometry = when (val geometry = drawing.geometry) {
            is RectangleGeometry -> geometry.rotateTo(newHandlePoint)
            is EllipseGeometry -> geometry.rotateTo(newHandlePoint)
            is SinglePointGeometry -> return
            is PointListGeometry -> return
        }
        if (drawing.geometry == updatedGeometry) return

        val refreshMeasurements = activeEditTransaction == null
        maybeRecordHistoryForEdit(
            target = DrawingHitTarget.ShapeRotateHandle(drawingId = drawingId),
        )
        drawings = drawings.map { current ->
            if (current.id != drawingId) {
                current
            } else {
                current.withUpdatedShape(
                    geometry = updatedGeometry,
                    refreshMeasurements = refreshMeasurements,
                )
            }
        }
    }

    private fun maybeRecordHistoryForEdit(target: DrawingHitTarget) {
        val existing = activeEditTransaction
        if (existing == null) {
            recordHistoryBeforeMutation()
            return
        }

        if (existing.target != target) {
            beginEditTransaction(target)
        }

        if (activeEditTransaction?.historyRecorded == false) {
            recordHistoryBeforeMutation()
            activeEditTransaction = activeEditTransaction?.copy(historyRecorded = true)
        }
    }

    private fun buildCommittedShapeGeometry(): DrawingGeometry? = when (selectedMode) {
        DrawMode.HAND -> null
        DrawMode.POI -> activeStroke.firstOrNull()?.let(::SinglePointGeometry)
        DrawMode.LINE -> activeStroke.takeIf { it.size >= 2 }?.let(::PointListGeometry)
        DrawMode.POLYGON -> activeStroke.takeIf { it.size >= 3 }?.let(::PointListGeometry)
        DrawMode.RECTANGLE,
        DrawMode.ELLIPSE -> buildActiveDragShapeGeometry()

        DrawMode.ERASER -> activeStroke.takeIf { it.size >= 2 }?.let(::PointListGeometry)
    }

    private fun createPoiDrawing(point: GeoPoint) {
        endFreehandHistoryGroup()
        clearActiveStroke()
        clearActiveStrokeHistory()
        continuedDrawingSession = null
        isFreehandContinuationActive = false

        recordHistoryBeforeMutation()
        val drawingId = nextDrawingId
        drawings = drawings + MapDrawing(
            id = drawingId,
            mode = DrawMode.POI,
            geometry = SinglePointGeometry(point),
            color = selectedColor,
        )
        nextDrawingId += 1

        selectedMode = DrawMode.HAND
        selectedDrawingId = drawingId
        selectedHitTarget = DrawingHitTarget.DrawingBody(drawingId)
        pendingContextualActionTarget = null
        activeEditTransaction = null
    }

    private fun buildActiveDragShapeGeometry(): DrawingGeometry? {
        val points = activeStroke.takeIf { it.size >= 2 } ?: return null
        val rotationDegrees = activeShapeRotationDegrees ?: 0.0
        return when (selectedMode) {
            DrawMode.RECTANGLE -> RectangleGeometry.fromCorners(
                firstCorner = points.first(),
                secondCorner = points.last(),
                rotationDegrees = rotationDegrees,
            )

            DrawMode.ELLIPSE -> EllipseGeometry.fromCorners(
                firstCorner = points.first(),
                secondCorner = points.last(),
                rotationDegrees = rotationDegrees,
            )

            else -> null
        }
    }

    private fun eraseDrawingsAlongStroke(eraserStroke: List<GeoPoint>) {
        val remainingDrawings = drawings.filterNot { drawing ->
            drawingIntersectsEraserPath(drawing = drawing, eraserStroke = eraserStroke)
        }

        if (remainingDrawings.size == drawings.size) {
            return
        }

        recordHistoryBeforeMutation()
        drawings = remainingDrawings
        clearSelectionIfDrawingMissing()
    }

    private fun recordHistoryBeforeMutation() {
        undoHistory = appendHistoryEntry(undoHistory, cloneDrawings(drawings))
        redoHistory = emptyList()
    }

    private fun applyDrawingSnapshot(snapshot: List<MapDrawing>) {
        drawings = cloneDrawings(snapshot)
        nextDrawingId = (drawings.maxOfOrNull(MapDrawing::id) ?: -1L) + 1L
        syncSelectionFromDrawings()
    }

    private fun refreshMeasurementsForDrawing(drawingId: Long) {
        drawings = drawings.map { drawing ->
            if (drawing.id == drawingId) {
                drawing.recalculateMeasurements()
            } else {
                drawing
            }
        }
    }

    private fun syncSelectionFromDrawings() {
        val selectedId = selectedDrawingId ?: return
        val selectedDrawing = drawings.firstOrNull { it.id == selectedId } ?: run {
            clearSelectionState()
            return
        }
        selectedMode = DrawMode.HAND
        selectedColor = selectedDrawing.color
    }

    private fun appendHistoryEntry(
        history: List<List<MapDrawing>>,
        snapshot: List<MapDrawing>,
    ): List<List<MapDrawing>> = (history + listOf(snapshot)).takeLast(MAX_DRAWING_HISTORY_ENTRIES)

    private fun cloneDrawings(source: List<MapDrawing>): List<MapDrawing> =
        source.map(MapDrawing::deepCopy)

    private fun cloneHistory(source: List<List<MapDrawing>>): List<List<MapDrawing>> =
        source.map(::cloneDrawings)

    private fun undoActiveStroke(): Boolean {
        if (selectedMode != DrawMode.LINE && selectedMode != DrawMode.POLYGON) {
            return false
        }

        if (activeStrokeUndoHistory.isNotEmpty()) {
            activeStrokeRedoHistory =
                appendActiveStrokeHistoryEntry(activeStrokeRedoHistory, activeStroke.toList())
            activeStroke = activeStrokeUndoHistory.last()
            activeStrokeUndoHistory = activeStrokeUndoHistory.dropLast(1)
            clearPathSnapAnchor()
            return true
        }

        if (activeStroke.isEmpty()) {
            return false
        }

        activeStrokeRedoHistory =
            appendActiveStrokeHistoryEntry(activeStrokeRedoHistory, activeStroke.toList())
        activeStroke = emptyList()
        clearPathSnapAnchor()
        return true
    }

    private fun redoActiveStroke(): Boolean {
        if (selectedMode != DrawMode.LINE && selectedMode != DrawMode.POLYGON) {
            return false
        }

        val nextStroke = activeStrokeRedoHistory.lastOrNull() ?: return false
        if (activeStroke.isNotEmpty()) {
            activeStrokeUndoHistory =
                appendActiveStrokeHistoryEntry(activeStrokeUndoHistory, activeStroke.toList())
        }
        activeStrokeRedoHistory = activeStrokeRedoHistory.dropLast(1)
        activeStroke = nextStroke
        clearPathSnapAnchor()
        return true
    }

    private fun clearActiveStroke() {
        endFreehandHistoryGroup()
        activeStroke = emptyList()
        activeShapeRotationDegrees = null
        continuedDrawingSession = null
        isFreehandContinuationActive = false
        clearPathSnapAnchor()
        clearActiveStrokeHistory()
    }

    private fun canUndoActiveStroke(): Boolean =
        (selectedMode == DrawMode.LINE || selectedMode == DrawMode.POLYGON) &&
                activeStroke.isNotEmpty()

    private fun canRedoActiveStroke(): Boolean =
        (selectedMode == DrawMode.LINE || selectedMode == DrawMode.POLYGON) &&
                activeStrokeRedoHistory.isNotEmpty()

    private fun clearActiveStrokeHistory() {
        activeStrokeUndoHistory = emptyList()
        activeStrokeRedoHistory = emptyList()
    }

    private fun recordActiveStrokeHistoryBeforeMutation() {
        if (selectedMode != DrawMode.LINE && selectedMode != DrawMode.POLYGON) {
            return
        }

        if (isFreehandHistoryGroupActive && selectedMode == DrawMode.LINE) {
            if (!hasRecordedFreehandHistoryGroup) {
                activeStrokeUndoHistory =
                    appendActiveStrokeHistoryEntry(activeStrokeUndoHistory, activeStroke.toList())
                activeStrokeRedoHistory = emptyList()
                hasRecordedFreehandHistoryGroup = true
            }
            return
        }

        activeStrokeUndoHistory =
            appendActiveStrokeHistoryEntry(activeStrokeUndoHistory, activeStroke.toList())
        activeStrokeRedoHistory = emptyList()
    }

    private fun appendActiveStrokeHistoryEntry(
        history: List<List<GeoPoint>>,
        snapshot: List<GeoPoint>,
    ): List<List<GeoPoint>> =
        (history + listOf(snapshot)).takeLast(MAX_ACTIVE_STROKE_HISTORY_ENTRIES)
}

private fun distanceMeters(first: GeoPoint, second: GeoPoint): Double =
    segmentDistanceMeters(first, second)

private fun drawingIntersectsEraserPath(
    drawing: MapDrawing,
    eraserStroke: List<GeoPoint>,
): Boolean {
    if (drawing.points.isEmpty()) {
        return false
    }

    val drawingSegments = drawingSegments(drawing)
    val eraserSegments = eraserStroke.zipWithNext()

    if (
        drawing.mode != DrawMode.LINE &&
        drawing.mode != DrawMode.ERASER
    ) {
        if (eraserStroke.any { pointInPolygon(it, drawing.points) }) {
            return true
        }
    }

    return eraserSegments.any { eraserSegment ->
        drawingSegments.any { drawingSegment ->
            segmentsWithinDistance(
                aStart = eraserSegment.first,
                aEnd = eraserSegment.second,
                bStart = drawingSegment.first,
                bEnd = drawingSegment.second,
                hitRadiusMeters = ERASER_HIT_RADIUS_METERS,
            )
        }
    }
}

private fun drawingSegments(drawing: MapDrawing): List<Pair<GeoPoint, GeoPoint>> {
    val points = drawing.points
    if (points.size < 2) {
        return emptyList()
    }

    val isClosed = drawing.mode == DrawMode.POLYGON ||
            drawing.mode == DrawMode.RECTANGLE ||
            drawing.mode == DrawMode.ELLIPSE

    val edges = points.zipWithNext().toMutableList()
    if (isClosed) {
        edges += points.last() to points.first()
    }
    return edges
}

private fun pointInPolygon(point: GeoPoint, polygon: List<GeoPoint>): Boolean {
    if (polygon.size < 3) {
        return false
    }

    var inside = false
    var previous = polygon.last()
    polygon.forEach { current ->
        val intersects =
            ((current.latitude > point.latitude) != (previous.latitude > point.latitude)) &&
                    (point.longitude <
                            (previous.longitude - current.longitude) *
                            (point.latitude - current.latitude) /
                            (previous.latitude - current.latitude) +
                            current.longitude)
        if (intersects) {
            inside = !inside
        }
        previous = current
    }

    return inside
}

private fun segmentsWithinDistance(
    aStart: GeoPoint,
    aEnd: GeoPoint,
    bStart: GeoPoint,
    bEnd: GeoPoint,
    hitRadiusMeters: Double,
): Boolean {
    val localOrigin = aStart
    val a0 = localPoint(localOrigin, aStart)
    val a1 = localPoint(localOrigin, aEnd)
    val b0 = localPoint(localOrigin, bStart)
    val b1 = localPoint(localOrigin, bEnd)

    if (segmentsIntersect(a0, a1, b0, b1)) {
        return true
    }

    val thresholdSquared = hitRadiusMeters * hitRadiusMeters

    return minOf(
        pointToSegmentDistanceSquared(a0, b0, b1),
        pointToSegmentDistanceSquared(a1, b0, b1),
        pointToSegmentDistanceSquared(b0, a0, a1),
        pointToSegmentDistanceSquared(b1, a0, a1),
    ) <= thresholdSquared
}

private data class LocalPoint(val x: Double, val y: Double)

private fun localPoint(origin: GeoPoint, point: GeoPoint): LocalPoint {
    val avgLatitudeRadians = Math.toRadians((origin.latitude + point.latitude) / 2.0)
    val x = (point.longitude - origin.longitude) * 111_320.0 * cos(avgLatitudeRadians)
    val y = (point.latitude - origin.latitude) * 111_320.0
    return LocalPoint(x = x, y = y)
}

private fun segmentsIntersect(
    p1: LocalPoint,
    p2: LocalPoint,
    q1: LocalPoint,
    q2: LocalPoint,
): Boolean {
    val o1 = orientation(p1, p2, q1)
    val o2 = orientation(p1, p2, q2)
    val o3 = orientation(q1, q2, p1)
    val o4 = orientation(q1, q2, p2)

    if (o1 != o2 && o3 != o4) {
        return true
    }

    return (o1 == 0 && onSegment(p1, q1, p2)) ||
            (o2 == 0 && onSegment(p1, q2, p2)) ||
            (o3 == 0 && onSegment(q1, p1, q2)) ||
            (o4 == 0 && onSegment(q1, p2, q2))
}

private fun orientation(a: LocalPoint, b: LocalPoint, c: LocalPoint): Int {
    val value = (b.y - a.y) * (c.x - b.x) - (b.x - a.x) * (c.y - b.y)
    if (kotlin.math.abs(value) < 1e-9) {
        return 0
    }
    return if (value > 0.0) 1 else 2
}

private fun onSegment(a: LocalPoint, b: LocalPoint, c: LocalPoint): Boolean =
    b.x <= maxOf(a.x, c.x) + 1e-9 &&
            b.x + 1e-9 >= minOf(a.x, c.x) &&
            b.y <= maxOf(a.y, c.y) + 1e-9 &&
            b.y + 1e-9 >= minOf(a.y, c.y)

private fun pointToSegmentDistanceSquared(
    point: LocalPoint,
    segStart: LocalPoint,
    segEnd: LocalPoint,
): Double {
    val dx = segEnd.x - segStart.x
    val dy = segEnd.y - segStart.y
    if (dx == 0.0 && dy == 0.0) {
        val sx = point.x - segStart.x
        val sy = point.y - segStart.y
        return sx * sx + sy * sy
    }

    val t = ((point.x - segStart.x) * dx + (point.y - segStart.y) * dy) / (dx * dx + dy * dy)
    val clampedT = t.coerceIn(0.0, 1.0)
    val projectionX = segStart.x + clampedT * dx
    val projectionY = segStart.y + clampedT * dy
    val px = point.x - projectionX
    val py = point.y - projectionY
    return px * px + py * py
}
