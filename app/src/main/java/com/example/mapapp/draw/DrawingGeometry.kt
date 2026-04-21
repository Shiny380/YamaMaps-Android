package com.example.mapapp.draw

import com.google.gson.JsonDeserializationContext
import com.google.gson.JsonDeserializer
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParseException
import com.google.gson.JsonSerializationContext
import com.google.gson.JsonSerializer
import java.lang.reflect.Type
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

private const val DRAWING_GEOMETRY_TYPE_KEY = "type"
private const val DRAWING_GEOMETRY_POINT_LIST = "point_list"
private const val DRAWING_GEOMETRY_RECTANGLE = "rectangle"
private const val DRAWING_GEOMETRY_ELLIPSE = "ellipse"
private const val ELLIPSE_SEGMENTS = 48
private const val MIN_ELLIPSE_RADIUS = 1e-6

enum class RectangleCornerHandle {
    SOUTH_WEST,
    SOUTH_EAST,
    NORTH_EAST,
    NORTH_WEST,
}

enum class EllipseAxis {
    NORTH,
    SOUTH,
    EAST,
    WEST,
}

sealed interface DrawingGeometry {
    fun renderPoints(): List<GeoPoint>
    fun translateBy(deltaLatitude: Double, deltaLongitude: Double): DrawingGeometry
    fun deepCopy(): DrawingGeometry
}

data class PointListGeometry(
    val points: List<GeoPoint>,
) : DrawingGeometry {
    override fun renderPoints(): List<GeoPoint> = points

    override fun translateBy(deltaLatitude: Double, deltaLongitude: Double): DrawingGeometry =
        copy(points = points.map { it.translatedBy(deltaLatitude, deltaLongitude) })

    override fun deepCopy(): DrawingGeometry = copy(points = points.toList())
}

data class RectangleGeometry(
    val minLatitude: Double,
    val maxLatitude: Double,
    val minLongitude: Double,
    val maxLongitude: Double,
) : DrawingGeometry {
    override fun renderPoints(): List<GeoPoint> = listOf(
        GeoPoint(latitude = minLatitude, longitude = minLongitude),
        GeoPoint(latitude = minLatitude, longitude = maxLongitude),
        GeoPoint(latitude = maxLatitude, longitude = maxLongitude),
        GeoPoint(latitude = maxLatitude, longitude = minLongitude),
    )

    override fun translateBy(deltaLatitude: Double, deltaLongitude: Double): DrawingGeometry =
        copy(
            minLatitude = minLatitude + deltaLatitude,
            maxLatitude = maxLatitude + deltaLatitude,
            minLongitude = minLongitude + deltaLongitude,
            maxLongitude = maxLongitude + deltaLongitude,
        )

    override fun deepCopy(): DrawingGeometry = copy()

    fun pointFor(corner: RectangleCornerHandle): GeoPoint = when (corner) {
        RectangleCornerHandle.SOUTH_WEST -> GeoPoint(minLatitude, minLongitude)
        RectangleCornerHandle.SOUTH_EAST -> GeoPoint(minLatitude, maxLongitude)
        RectangleCornerHandle.NORTH_EAST -> GeoPoint(maxLatitude, maxLongitude)
        RectangleCornerHandle.NORTH_WEST -> GeoPoint(maxLatitude, minLongitude)
    }

    fun moveCorner(corner: RectangleCornerHandle, newPoint: GeoPoint): RectangleGeometry =
        fromCorners(pointFor(corner.opposite()), newPoint)

    companion object {
        fun fromCorners(firstCorner: GeoPoint, secondCorner: GeoPoint): RectangleGeometry =
            RectangleGeometry(
                minLatitude = minOf(firstCorner.latitude, secondCorner.latitude),
                maxLatitude = maxOf(firstCorner.latitude, secondCorner.latitude),
                minLongitude = minOf(firstCorner.longitude, secondCorner.longitude),
                maxLongitude = maxOf(firstCorner.longitude, secondCorner.longitude),
            )

        fun fromRenderPoints(points: List<GeoPoint>): RectangleGeometry =
            if (points.isEmpty()) {
                RectangleGeometry(0.0, 0.0, 0.0, 0.0)
            } else {
                RectangleGeometry(
                    minLatitude = points.minOf(GeoPoint::latitude),
                    maxLatitude = points.maxOf(GeoPoint::latitude),
                    minLongitude = points.minOf(GeoPoint::longitude),
                    maxLongitude = points.maxOf(GeoPoint::longitude),
                )
            }
    }
}

data class EllipseGeometry(
    val center: GeoPoint,
    val radiusLatitude: Double,
    val radiusLongitude: Double,
) : DrawingGeometry {
    override fun renderPoints(): List<GeoPoint> {
        if (radiusLatitude <= 0.0 || radiusLongitude <= 0.0) {
            return emptyList()
        }

        return (0 until ELLIPSE_SEGMENTS).map { index ->
            val theta = (2.0 * Math.PI * index) / ELLIPSE_SEGMENTS
            GeoPoint(
                latitude = center.latitude + (radiusLatitude * sin(theta)),
                longitude = center.longitude + (radiusLongitude * cos(theta)),
            )
        }
    }

    override fun translateBy(deltaLatitude: Double, deltaLongitude: Double): DrawingGeometry =
        copy(center = center.translatedBy(deltaLatitude, deltaLongitude))

    override fun deepCopy(): DrawingGeometry = copy(center = center.copy())

    fun pointFor(handle: EllipseAxis): GeoPoint = when (handle) {
        EllipseAxis.NORTH ->
            center.copy(latitude = center.latitude + radiusLatitude)

        EllipseAxis.SOUTH ->
            center.copy(latitude = center.latitude - radiusLatitude)

        EllipseAxis.EAST ->
            center.copy(longitude = center.longitude + radiusLongitude)

        EllipseAxis.WEST ->
            center.copy(longitude = center.longitude - radiusLongitude)
    }

    fun moveAxisHandle(handle: EllipseAxis, newPoint: GeoPoint): EllipseGeometry = when (handle) {
        EllipseAxis.NORTH, EllipseAxis.SOUTH -> copy(
            radiusLatitude = max(abs(newPoint.latitude - center.latitude), MIN_ELLIPSE_RADIUS),
        )

        EllipseAxis.EAST, EllipseAxis.WEST -> copy(
            radiusLongitude = max(abs(newPoint.longitude - center.longitude), MIN_ELLIPSE_RADIUS),
        )
    }

    companion object {
        fun fromCorners(firstCorner: GeoPoint, secondCorner: GeoPoint): EllipseGeometry =
            EllipseGeometry(
                center = GeoPoint(
                    latitude = (firstCorner.latitude + secondCorner.latitude) / 2.0,
                    longitude = (firstCorner.longitude + secondCorner.longitude) / 2.0,
                ),
                radiusLatitude = abs(secondCorner.latitude - firstCorner.latitude) / 2.0,
                radiusLongitude = abs(secondCorner.longitude - firstCorner.longitude) / 2.0,
            )

        fun fromRenderPoints(points: List<GeoPoint>): EllipseGeometry =
            if (points.isEmpty()) {
                EllipseGeometry(
                    center = GeoPoint(0.0, 0.0),
                    radiusLatitude = 0.0,
                    radiusLongitude = 0.0
                )
            } else {
                fromCorners(
                    firstCorner = GeoPoint(
                        latitude = points.minOf(GeoPoint::latitude),
                        longitude = points.minOf(GeoPoint::longitude),
                    ),
                    secondCorner = GeoPoint(
                        latitude = points.maxOf(GeoPoint::latitude),
                        longitude = points.maxOf(GeoPoint::longitude),
                    ),
                )
            }
    }
}

data class DrawingEditHandle(
    val target: DrawingHitTarget,
    val point: GeoPoint,
)

fun drawingGeometryForMode(
    mode: DrawMode,
    points: List<GeoPoint>,
): DrawingGeometry = when (mode) {
    DrawMode.RECTANGLE -> RectangleGeometry.fromRenderPoints(points)
    DrawMode.ELLIPSE -> EllipseGeometry.fromRenderPoints(points)
    DrawMode.HAND, DrawMode.LINE, DrawMode.POLYGON, DrawMode.ERASER ->
        PointListGeometry(points.toList())
}

fun MapDrawing.deepCopy(): MapDrawing = copy(geometry = geometry.deepCopy())

fun MapDrawing.parametricEditHandles(): List<DrawingEditHandle> =
    when (val currentGeometry = geometry) {
        is RectangleGeometry -> RectangleCornerHandle.values().map { corner ->
            DrawingEditHandle(
                target = DrawingHitTarget.RectangleCorner(drawingId = id, corner = corner),
                point = currentGeometry.pointFor(corner),
            )
        }

        is EllipseGeometry -> listOf(
            DrawingEditHandle(
                target = DrawingHitTarget.EllipseCenter(drawingId = id),
                point = currentGeometry.center,
            )
        ) + EllipseAxis.values().map { axis ->
            DrawingEditHandle(
                target = DrawingHitTarget.EllipseAxisHandle(drawingId = id, axis = axis),
                point = currentGeometry.pointFor(axis),
            )
        }

        is PointListGeometry -> emptyList()
    }

fun MapDrawing.pointListGeometryOrNull(): PointListGeometry? = geometry as? PointListGeometry

fun MapDrawing.isParametricShape(): Boolean =
    geometry is RectangleGeometry || geometry is EllipseGeometry

private fun GeoPoint.translatedBy(deltaLatitude: Double, deltaLongitude: Double): GeoPoint =
    copy(
        latitude = latitude + deltaLatitude,
        longitude = longitude + deltaLongitude,
    )

private fun RectangleCornerHandle.opposite(): RectangleCornerHandle = when (this) {
    RectangleCornerHandle.SOUTH_WEST -> RectangleCornerHandle.NORTH_EAST
    RectangleCornerHandle.SOUTH_EAST -> RectangleCornerHandle.NORTH_WEST
    RectangleCornerHandle.NORTH_EAST -> RectangleCornerHandle.SOUTH_WEST
    RectangleCornerHandle.NORTH_WEST -> RectangleCornerHandle.SOUTH_EAST
}

class DrawingGeometryTypeAdapter : JsonSerializer<DrawingGeometry>,
    JsonDeserializer<DrawingGeometry> {
    override fun serialize(
        src: DrawingGeometry,
        typeOfSrc: Type,
        context: JsonSerializationContext,
    ): JsonElement = JsonObject().apply {
        when (src) {
            is PointListGeometry -> {
                addProperty(DRAWING_GEOMETRY_TYPE_KEY, DRAWING_GEOMETRY_POINT_LIST)
                add("points", context.serialize(src.points))
            }

            is RectangleGeometry -> {
                addProperty(DRAWING_GEOMETRY_TYPE_KEY, DRAWING_GEOMETRY_RECTANGLE)
                addProperty("minLatitude", src.minLatitude)
                addProperty("maxLatitude", src.maxLatitude)
                addProperty("minLongitude", src.minLongitude)
                addProperty("maxLongitude", src.maxLongitude)
            }

            is EllipseGeometry -> {
                addProperty(DRAWING_GEOMETRY_TYPE_KEY, DRAWING_GEOMETRY_ELLIPSE)
                add("center", context.serialize(src.center))
                addProperty("radiusLatitude", src.radiusLatitude)
                addProperty("radiusLongitude", src.radiusLongitude)
            }
        }
    }

    override fun deserialize(
        json: JsonElement,
        typeOfT: Type,
        context: JsonDeserializationContext,
    ): DrawingGeometry {
        val payload = json.asJsonObject
        return when (payload.requireString(DRAWING_GEOMETRY_TYPE_KEY)) {
            DRAWING_GEOMETRY_POINT_LIST -> PointListGeometry(
                points = context.deserialize(payload.require("points"), pointListType()),
            )

            DRAWING_GEOMETRY_RECTANGLE -> RectangleGeometry(
                minLatitude = payload.requireDouble("minLatitude"),
                maxLatitude = payload.requireDouble("maxLatitude"),
                minLongitude = payload.requireDouble("minLongitude"),
                maxLongitude = payload.requireDouble("maxLongitude"),
            )

            DRAWING_GEOMETRY_ELLIPSE -> EllipseGeometry(
                center = context.deserialize(payload.require("center"), GeoPoint::class.java),
                radiusLatitude = payload.requireDouble("radiusLatitude"),
                radiusLongitude = payload.requireDouble("radiusLongitude"),
            )

            else -> throw JsonParseException("Unknown drawing geometry type.")
        }
    }
}

private fun pointListType(): Type =
    object : com.google.gson.reflect.TypeToken<List<GeoPoint>>() {}.type

private fun JsonObject.require(name: String): JsonElement =
    get(name) ?: throw JsonParseException("Missing required field '$name'.")

private fun JsonObject.requireString(name: String): String = require(name).asString

private fun JsonObject.requireDouble(name: String): Double = require(name).asDouble
