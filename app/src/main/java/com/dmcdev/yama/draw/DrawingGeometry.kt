package com.dmcdev.yama.draw

import com.google.gson.JsonDeserializationContext
import com.google.gson.JsonDeserializer
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParseException
import com.google.gson.JsonSerializationContext
import com.google.gson.JsonSerializer
import java.lang.reflect.Type
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

private const val DRAWING_GEOMETRY_TYPE_KEY = "type"
private const val DRAWING_GEOMETRY_POINT_LIST = "point_list"
private const val DRAWING_GEOMETRY_SINGLE_POINT = "single_point"
private const val DRAWING_GEOMETRY_RECTANGLE = "rectangle"
private const val DRAWING_GEOMETRY_ELLIPSE = "ellipse"
private const val ELLIPSE_SEGMENTS = 48
private const val METERS_PER_DEGREE_LATITUDE = 111_320.0
private const val MIN_ELLIPSE_RADIUS_METERS = 1e-6
private const val MIN_ROTATE_HANDLE_OFFSET_METERS = 48.0
private const val ROTATE_HANDLE_OFFSET_SCALE = 0.35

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

data class SinglePointGeometry(
    val point: GeoPoint,
) : DrawingGeometry {
    override fun renderPoints(): List<GeoPoint> = listOf(point)

    override fun translateBy(deltaLatitude: Double, deltaLongitude: Double): DrawingGeometry =
        copy(point = point.translatedBy(deltaLatitude, deltaLongitude))

    override fun deepCopy(): DrawingGeometry = copy(point = point.copy())
}

data class RectangleGeometry(
    val center: GeoPoint,
    val halfWidthMeters: Double,
    val halfHeightMeters: Double,
    val rotationDegrees: Double,
) : DrawingGeometry {
    override fun renderPoints(): List<GeoPoint> = listOf(
        pointFor(RectangleCornerHandle.SOUTH_WEST),
        pointFor(RectangleCornerHandle.SOUTH_EAST),
        pointFor(RectangleCornerHandle.NORTH_EAST),
        pointFor(RectangleCornerHandle.NORTH_WEST),
    )

    override fun translateBy(deltaLatitude: Double, deltaLongitude: Double): DrawingGeometry =
        copy(center = center.translatedBy(deltaLatitude, deltaLongitude))

    override fun deepCopy(): DrawingGeometry = copy(center = center.copy())

    fun topAnchorPoint(): GeoPoint = localPointToGeoPoint(
        center = center,
        localPoint = rotateLocalPoint(
            localPoint = ShapeLocalPoint(xMeters = 0.0, yMeters = halfHeightMeters),
            rotationDegrees = rotationDegrees,
        ),
    )

    fun rotateHandlePoint(): GeoPoint = localPointToGeoPoint(
        center = center,
        localPoint = rotateLocalPoint(
            localPoint = ShapeLocalPoint(
                xMeters = 0.0,
                yMeters = halfHeightMeters + rotateHandleOffsetMeters(),
            ),
            rotationDegrees = rotationDegrees,
        ),
    )

    fun pointFor(corner: RectangleCornerHandle): GeoPoint = when (corner) {
        RectangleCornerHandle.SOUTH_WEST -> localPointToGeoPoint(
            center = center,
            localPoint = rotateLocalPoint(
                localPoint = ShapeLocalPoint(
                    xMeters = -halfWidthMeters,
                    yMeters = -halfHeightMeters
                ),
                rotationDegrees = rotationDegrees,
            ),
        )

        RectangleCornerHandle.SOUTH_EAST -> localPointToGeoPoint(
            center = center,
            localPoint = rotateLocalPoint(
                localPoint = ShapeLocalPoint(
                    xMeters = halfWidthMeters,
                    yMeters = -halfHeightMeters
                ),
                rotationDegrees = rotationDegrees,
            ),
        )

        RectangleCornerHandle.NORTH_EAST -> localPointToGeoPoint(
            center = center,
            localPoint = rotateLocalPoint(
                localPoint = ShapeLocalPoint(xMeters = halfWidthMeters, yMeters = halfHeightMeters),
                rotationDegrees = rotationDegrees,
            ),
        )

        RectangleCornerHandle.NORTH_WEST -> localPointToGeoPoint(
            center = center,
            localPoint = rotateLocalPoint(
                localPoint = ShapeLocalPoint(
                    xMeters = -halfWidthMeters,
                    yMeters = halfHeightMeters
                ),
                rotationDegrees = rotationDegrees,
            ),
        )
    }

    fun moveCorner(corner: RectangleCornerHandle, newPoint: GeoPoint): RectangleGeometry =
        fromCorners(
            firstCorner = pointFor(corner.opposite()),
            secondCorner = newPoint,
            rotationDegrees = rotationDegrees,
        )

    fun rotateTo(handlePoint: GeoPoint): RectangleGeometry {
        val updatedRotation =
            rotationDegreesForTopHandle(center = center, handlePoint = handlePoint)
                ?: return this
        return if (updatedRotation == rotationDegrees) this else copy(rotationDegrees = updatedRotation)
    }

    private fun rotateHandleOffsetMeters(): Double =
        max(
            max(halfWidthMeters, halfHeightMeters) * ROTATE_HANDLE_OFFSET_SCALE,
            MIN_ROTATE_HANDLE_OFFSET_METERS,
        )

    companion object {
        fun fromCorners(
            firstCorner: GeoPoint,
            secondCorner: GeoPoint,
            rotationDegrees: Double = 0.0,
        ): RectangleGeometry {
            val center = midpoint(firstCorner, secondCorner)
            val normalizedRotation = normalizeRotationDegrees(rotationDegrees)
            val firstLocal = rotateLocalPoint(
                localPoint = geoPointToLocalPoint(point = firstCorner, center = center),
                rotationDegrees = -normalizedRotation,
            )
            val secondLocal = rotateLocalPoint(
                localPoint = geoPointToLocalPoint(point = secondCorner, center = center),
                rotationDegrees = -normalizedRotation,
            )

            return RectangleGeometry(
                center = center,
                halfWidthMeters = max(abs(firstLocal.xMeters), abs(secondLocal.xMeters)),
                halfHeightMeters = max(abs(firstLocal.yMeters), abs(secondLocal.yMeters)),
                rotationDegrees = normalizedRotation,
            )
        }

        fun fromRenderPoints(points: List<GeoPoint>): RectangleGeometry =
            if (points.isEmpty()) {
                RectangleGeometry(
                    center = GeoPoint(0.0, 0.0),
                    halfWidthMeters = 0.0,
                    halfHeightMeters = 0.0,
                    rotationDegrees = 0.0,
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

data class EllipseGeometry(
    val center: GeoPoint,
    val radiusXMeters: Double,
    val radiusYMeters: Double,
    val rotationDegrees: Double,
) : DrawingGeometry {
    override fun renderPoints(): List<GeoPoint> {
        if (radiusXMeters <= 0.0 || radiusYMeters <= 0.0) {
            return emptyList()
        }

        return (0 until ELLIPSE_SEGMENTS).map { index ->
            val theta = (2.0 * Math.PI * index) / ELLIPSE_SEGMENTS
            localPointToGeoPoint(
                center = center,
                localPoint = rotateLocalPoint(
                    localPoint = ShapeLocalPoint(
                        xMeters = radiusXMeters * cos(theta),
                        yMeters = radiusYMeters * sin(theta),
                    ),
                    rotationDegrees = rotationDegrees,
                ),
            )
        }
    }

    override fun translateBy(deltaLatitude: Double, deltaLongitude: Double): DrawingGeometry =
        copy(center = center.translatedBy(deltaLatitude, deltaLongitude))

    override fun deepCopy(): DrawingGeometry = copy(center = center.copy())

    fun topAnchorPoint(): GeoPoint = pointFor(EllipseAxis.NORTH)

    fun rotateHandlePoint(): GeoPoint = localPointToGeoPoint(
        center = center,
        localPoint = rotateLocalPoint(
            localPoint = ShapeLocalPoint(
                xMeters = 0.0,
                yMeters = radiusYMeters + rotateHandleOffsetMeters(),
            ),
            rotationDegrees = rotationDegrees,
        ),
    )

    fun pointFor(handle: EllipseAxis): GeoPoint = when (handle) {
        EllipseAxis.NORTH -> localPointToGeoPoint(
            center = center,
            localPoint = rotateLocalPoint(
                localPoint = ShapeLocalPoint(xMeters = 0.0, yMeters = radiusYMeters),
                rotationDegrees = rotationDegrees,
            ),
        )

        EllipseAxis.SOUTH -> localPointToGeoPoint(
            center = center,
            localPoint = rotateLocalPoint(
                localPoint = ShapeLocalPoint(xMeters = 0.0, yMeters = -radiusYMeters),
                rotationDegrees = rotationDegrees,
            ),
        )

        EllipseAxis.EAST -> localPointToGeoPoint(
            center = center,
            localPoint = rotateLocalPoint(
                localPoint = ShapeLocalPoint(xMeters = radiusXMeters, yMeters = 0.0),
                rotationDegrees = rotationDegrees,
            ),
        )

        EllipseAxis.WEST -> localPointToGeoPoint(
            center = center,
            localPoint = rotateLocalPoint(
                localPoint = ShapeLocalPoint(xMeters = -radiusXMeters, yMeters = 0.0),
                rotationDegrees = rotationDegrees,
            ),
        )
    }

    fun moveAxisHandle(handle: EllipseAxis, newPoint: GeoPoint): EllipseGeometry {
        val localPoint = rotateLocalPoint(
            localPoint = geoPointToLocalPoint(point = newPoint, center = center),
            rotationDegrees = -rotationDegrees,
        )

        return when (handle) {
            EllipseAxis.NORTH,
            EllipseAxis.SOUTH -> copy(
                radiusYMeters = max(abs(localPoint.yMeters), MIN_ELLIPSE_RADIUS_METERS),
            )

            EllipseAxis.EAST,
            EllipseAxis.WEST -> copy(
                radiusXMeters = max(abs(localPoint.xMeters), MIN_ELLIPSE_RADIUS_METERS),
            )
        }
    }

    fun rotateTo(handlePoint: GeoPoint): EllipseGeometry {
        val updatedRotation =
            rotationDegreesForTopHandle(center = center, handlePoint = handlePoint)
                ?: return this
        return if (updatedRotation == rotationDegrees) this else copy(rotationDegrees = updatedRotation)
    }

    private fun rotateHandleOffsetMeters(): Double =
        max(
            max(radiusXMeters, radiusYMeters) * ROTATE_HANDLE_OFFSET_SCALE,
            MIN_ROTATE_HANDLE_OFFSET_METERS,
        )

    companion object {
        fun fromCorners(
            firstCorner: GeoPoint,
            secondCorner: GeoPoint,
            rotationDegrees: Double = 0.0,
        ): EllipseGeometry {
            val center = midpoint(firstCorner, secondCorner)
            val normalizedRotation = normalizeRotationDegrees(rotationDegrees)
            val firstLocal = rotateLocalPoint(
                localPoint = geoPointToLocalPoint(point = firstCorner, center = center),
                rotationDegrees = -normalizedRotation,
            )
            val secondLocal = rotateLocalPoint(
                localPoint = geoPointToLocalPoint(point = secondCorner, center = center),
                rotationDegrees = -normalizedRotation,
            )

            return EllipseGeometry(
                center = center,
                radiusXMeters = max(abs(firstLocal.xMeters), abs(secondLocal.xMeters)),
                radiusYMeters = max(abs(firstLocal.yMeters), abs(secondLocal.yMeters)),
                rotationDegrees = normalizedRotation,
            )
        }

        fun fromRenderPoints(points: List<GeoPoint>): EllipseGeometry =
            if (points.isEmpty()) {
                EllipseGeometry(
                    center = GeoPoint(0.0, 0.0),
                    radiusXMeters = 0.0,
                    radiusYMeters = 0.0,
                    rotationDegrees = 0.0,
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

fun drawingGeometryForFeatureType(
    featureType: DrawingFeatureType,
    points: List<GeoPoint>,
): DrawingGeometry = when (featureType) {
    DrawingFeatureType.POI -> SinglePointGeometry(points.first())
    DrawingFeatureType.RECTANGLE -> RectangleGeometry.fromRenderPoints(points)
    DrawingFeatureType.ELLIPSE -> EllipseGeometry.fromRenderPoints(points)
    DrawingFeatureType.LINE,
    DrawingFeatureType.POLYGON -> PointListGeometry(points.toList())
}

fun MapDrawing.deepCopy(): MapDrawing = copy(
    geometry = geometry.deepCopy(),
    info = info.normalized(),
    measurements = measurements.copy(),
)

internal fun CanvasInfo?.normalized(): CanvasInfo = this ?: CanvasInfo()

fun MapDrawing.parametricEditHandles(): List<DrawingEditHandle> =
    when (val currentGeometry = geometry) {
        is RectangleGeometry -> RectangleCornerHandle.values().map { corner ->
            DrawingEditHandle(
                target = DrawingHitTarget.RectangleCorner(drawingId = id, corner = corner),
                point = currentGeometry.pointFor(corner),
            )
        } + DrawingEditHandle(
            target = DrawingHitTarget.ShapeRotateHandle(drawingId = id),
            point = currentGeometry.rotateHandlePoint(),
        )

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
        } + DrawingEditHandle(
            target = DrawingHitTarget.ShapeRotateHandle(drawingId = id),
            point = currentGeometry.rotateHandlePoint(),
        )

        is SinglePointGeometry -> emptyList()
        is PointListGeometry -> emptyList()
    }

fun MapDrawing.parametricRotationConnector(): Pair<GeoPoint, GeoPoint>? =
    when (val currentGeometry = geometry) {
        is RectangleGeometry -> currentGeometry.topAnchorPoint() to currentGeometry.rotateHandlePoint()
        is EllipseGeometry -> currentGeometry.topAnchorPoint() to currentGeometry.rotateHandlePoint()
        is SinglePointGeometry -> null
        is PointListGeometry -> null
    }

fun MapDrawing.pointListGeometryOrNull(): PointListGeometry? = geometry as? PointListGeometry

fun MapDrawing.isParametricShape(): Boolean =
    geometry is RectangleGeometry || geometry is EllipseGeometry

private data class ShapeLocalPoint(
    val xMeters: Double,
    val yMeters: Double,
)

private fun GeoPoint.translatedBy(deltaLatitude: Double, deltaLongitude: Double): GeoPoint =
    copy(
        latitude = latitude + deltaLatitude,
        longitude = longitude + deltaLongitude,
    )

private fun midpoint(first: GeoPoint, second: GeoPoint): GeoPoint = GeoPoint(
    latitude = (first.latitude + second.latitude) / 2.0,
    longitude = (first.longitude + second.longitude) / 2.0,
)

private fun geoPointToLocalPoint(point: GeoPoint, center: GeoPoint): ShapeLocalPoint =
    ShapeLocalPoint(
        xMeters = (point.longitude - center.longitude) * metersPerDegreeLongitude(center.latitude),
        yMeters = (point.latitude - center.latitude) * METERS_PER_DEGREE_LATITUDE,
    )

private fun localPointToGeoPoint(center: GeoPoint, localPoint: ShapeLocalPoint): GeoPoint =
    GeoPoint(
        latitude = center.latitude + (localPoint.yMeters / METERS_PER_DEGREE_LATITUDE),
        longitude = center.longitude + (localPoint.xMeters / metersPerDegreeLongitude(center.latitude)),
    )

private fun rotateLocalPoint(
    localPoint: ShapeLocalPoint,
    rotationDegrees: Double
): ShapeLocalPoint {
    val theta = Math.toRadians(rotationDegrees)
    return ShapeLocalPoint(
        xMeters = (localPoint.xMeters * cos(theta)) - (localPoint.yMeters * sin(theta)),
        yMeters = (localPoint.xMeters * sin(theta)) + (localPoint.yMeters * cos(theta)),
    )
}

private fun metersPerDegreeLongitude(latitude: Double): Double =
    METERS_PER_DEGREE_LATITUDE * cos(Math.toRadians(latitude))

private fun normalizeRotationDegrees(rotationDegrees: Double): Double {
    val normalized = rotationDegrees % 360.0
    return if (normalized < 0.0) normalized + 360.0 else normalized
}

private fun rotationDegreesForTopHandle(center: GeoPoint, handlePoint: GeoPoint): Double? {
    val localPoint = geoPointToLocalPoint(point = handlePoint, center = center)
    if (abs(localPoint.xMeters) <= MIN_ELLIPSE_RADIUS_METERS &&
        abs(localPoint.yMeters) <= MIN_ELLIPSE_RADIUS_METERS
    ) {
        return null
    }

    val vectorAngleDegrees = Math.toDegrees(atan2(localPoint.yMeters, localPoint.xMeters))
    return normalizeRotationDegrees(vectorAngleDegrees - 90.0)
}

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
            is SinglePointGeometry -> {
                addProperty(DRAWING_GEOMETRY_TYPE_KEY, DRAWING_GEOMETRY_SINGLE_POINT)
                add("point", context.serialize(src.point))
            }

            is PointListGeometry -> {
                addProperty(DRAWING_GEOMETRY_TYPE_KEY, DRAWING_GEOMETRY_POINT_LIST)
                add("points", context.serialize(src.points))
            }

            is RectangleGeometry -> {
                addProperty(DRAWING_GEOMETRY_TYPE_KEY, DRAWING_GEOMETRY_RECTANGLE)
                add("center", context.serialize(src.center))
                addProperty("halfWidthMeters", src.halfWidthMeters)
                addProperty("halfHeightMeters", src.halfHeightMeters)
                addProperty("rotationDegrees", src.rotationDegrees)
            }

            is EllipseGeometry -> {
                addProperty(DRAWING_GEOMETRY_TYPE_KEY, DRAWING_GEOMETRY_ELLIPSE)
                add("center", context.serialize(src.center))
                addProperty("radiusXMeters", src.radiusXMeters)
                addProperty("radiusYMeters", src.radiusYMeters)
                addProperty("rotationDegrees", src.rotationDegrees)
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
            DRAWING_GEOMETRY_SINGLE_POINT -> SinglePointGeometry(
                point = context.deserialize(payload.require("point"), GeoPoint::class.java),
            )

            DRAWING_GEOMETRY_POINT_LIST -> PointListGeometry(
                points = context.deserialize(payload.require("points"), pointListType()),
            )

            DRAWING_GEOMETRY_RECTANGLE -> RectangleGeometry(
                center = context.deserialize(payload.require("center"), GeoPoint::class.java),
                halfWidthMeters = payload.requireDouble("halfWidthMeters"),
                halfHeightMeters = payload.requireDouble("halfHeightMeters"),
                rotationDegrees = payload.requireDouble("rotationDegrees"),
            )

            DRAWING_GEOMETRY_ELLIPSE -> EllipseGeometry(
                center = context.deserialize(payload.require("center"), GeoPoint::class.java),
                radiusXMeters = payload.requireDouble("radiusXMeters"),
                radiusYMeters = payload.requireDouble("radiusYMeters"),
                rotationDegrees = payload.requireDouble("rotationDegrees"),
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
