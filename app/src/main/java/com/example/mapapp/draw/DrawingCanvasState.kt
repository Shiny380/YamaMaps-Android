package com.example.mapapp.draw

import android.os.Parcelable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.Saver
import kotlinx.parcelize.Parcelize
import org.maplibre.android.geometry.LatLng

private const val MIN_POINT_DISTANCE_METERS = 3.0

@Parcelize
data class GeoPoint(
    val latitude: Double,
    val longitude: Double,
) : Parcelable {
    fun toLatLng(): LatLng = LatLng(latitude, longitude)

    companion object {
        fun fromLatLng(latLng: LatLng): GeoPoint = GeoPoint(latLng.latitude, latLng.longitude)
    }
}

enum class DrawMode {
    POLYLINE,
}

@Parcelize
data class PolylineDrawing(
    val id: Long,
    val points: List<GeoPoint>,
) : Parcelable

@Parcelize
data class DrawingCanvasSnapshot(
    val selectedMode: DrawMode = DrawMode.POLYLINE,
    val drawings: List<PolylineDrawing> = emptyList(),
    val activeStroke: List<GeoPoint> = emptyList(),
    val nextDrawingId: Long = 0,
) : Parcelable

class DrawingCanvasState(initialSnapshot: DrawingCanvasSnapshot = DrawingCanvasSnapshot()) {
    var selectedMode by mutableStateOf(initialSnapshot.selectedMode)
        private set

    var drawings by mutableStateOf(initialSnapshot.drawings)
        private set

    var activeStroke by mutableStateOf(initialSnapshot.activeStroke)
        private set

    private var nextDrawingId by mutableStateOf(initialSnapshot.nextDrawingId)

    val hasActiveStroke: Boolean
        get() = activeStroke.isNotEmpty()

    val hasDrawings: Boolean
        get() = drawings.isNotEmpty()

    val hasCanvasContent: Boolean
        get() = hasDrawings || hasActiveStroke

    fun setMode(mode: DrawMode) {
        selectedMode = mode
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

        drawings = drawings + PolylineDrawing(
            id = nextDrawingId,
            points = activeStroke,
        )
        nextDrawingId += 1
        activeStroke = emptyList()
    }

    fun cancelActiveStroke() {
        activeStroke = emptyList()
    }

    fun clear() {
        drawings = emptyList()
        activeStroke = emptyList()
    }

    fun toSnapshot(): DrawingCanvasSnapshot = DrawingCanvasSnapshot(
        selectedMode = selectedMode,
        drawings = drawings,
        activeStroke = activeStroke,
        nextDrawingId = nextDrawingId,
    )

    companion object {
        val Saver: Saver<DrawingCanvasState, DrawingCanvasSnapshot> = Saver(
            save = { it.toSnapshot() },
            restore = { DrawingCanvasState(it) },
        )
    }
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
