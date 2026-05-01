package com.example.mapapp.utils

import com.example.mapapp.TilesetEnabled
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import kotlin.math.PI
import kotlin.math.asin
import kotlin.math.asinh
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

private const val EARTH_RADIUS = 6371000.0 // meters

fun validCoordinates(
    latitudeNorth: Double, longitudeEast: Double, latitudeSouth: Double, longitudeWest: Double
): Boolean {
    if (latitudeNorth < -90 || latitudeNorth > 90) {
        return false
    } else if (longitudeEast < -180 || longitudeEast > 180) {
        return false
    } else if (latitudeSouth < -90 || latitudeSouth > 90) {
        return false
    } else if (longitudeWest < -180 || longitudeWest > 180) {
        return false
    }
    return true
}

fun createNewPolygon(center: LatLng, zoom: Double): List<LatLng> {
    // Scale halfSize by zoom (smaller at higher zooms, bigger at low zooms)
    // 360 degrees / 2^zoom ≈ degrees per tile
    val degreesPerTile = 360.0 / 2.0.pow(zoom)

    val halfSize = degreesPerTile / 4.0 // quarter of a tile in each direction

    return listOf(
        LatLng(
            center.latitude + halfSize, center.longitude - halfSize
        ), // NW
        LatLng(
            center.latitude + halfSize, center.longitude + halfSize
        ), // NE
        LatLng(
            center.latitude - halfSize, center.longitude + halfSize
        ), // SE
        LatLng(
            center.latitude - halfSize, center.longitude - halfSize
        ), // SW
    )
}

fun rotatePolygon(
    vertices: List<LatLng>, center: LatLng, azimuthDeltaRad: Float
): List<LatLng> {
    return vertices.map { v ->
        // Step 1: distance and bearing from center to vertex
        val (dist, bearing) = distanceAndBearing(center, v)

        // Step 2: rotate bearing
        val newBearing = bearing + azimuthDeltaRad

        // Step 3: compute new LatLng
        destinationPoint(center, dist, newBearing)
    }
}

fun distanceAndBearing(from: LatLng, to: LatLng): Pair<Double, Double> {
    val lat1 = Math.toRadians(from.latitude)
    val lon1 = Math.toRadians(from.longitude)
    val lat2 = Math.toRadians(to.latitude)
    val lon2 = Math.toRadians(to.longitude)

    val dLon = lon2 - lon1

    val y = sin(dLon) * cos(lat2)
    val x = cos(lat1) * sin(lat2) - sin(lat1) * cos(lat2) * cos(dLon)
    val bearing = atan2(y, x)

    val dLat = lat2 - lat1
    val a = sin(dLat / 2).pow(2.0) + cos(lat1) * cos(lat2) * sin(dLon / 2).pow(2.0)
    val c = 2 * atan2(sqrt(a), sqrt(1 - a))
    val dist = EARTH_RADIUS * c

    return dist to bearing
}

fun destinationPoint(start: LatLng, distance: Double, bearing: Double): LatLng {
    val lat1 = Math.toRadians(start.latitude)
    val lon1 = Math.toRadians(start.longitude)

    val dr = distance / EARTH_RADIUS

    val lat2 = asin(
        sin(lat1) * cos(dr) + cos(lat1) * sin(dr) * cos(bearing)
    )
    val lon2 = lon1 + atan2(
        sin(bearing) * sin(dr) * cos(lat1), cos(dr) - sin(lat1) * sin(lat2)
    )

    return LatLng(Math.toDegrees(lat2), Math.toDegrees(lon2))
}

fun calculateTileCount(
    bounds: LatLngBounds,
    minZoom: Int,
    maxZoom: Int,
    tilesSelected: List<TilesetEnabled>
): Int {
    var totalTiles = 0

    // Iterate through each zoom level
    for (zoom in minZoom..maxZoom) {
        // Convert lat/lon to tile coordinates
        val n = 1 shl zoom // 2^zoom
        val northWest = latLngToTile(bounds.latitudeNorth, bounds.longitudeWest, zoom, n)
        val southEast = latLngToTile(bounds.latitudeSouth, bounds.longitudeEast, zoom, n)

        // Calculate number of tiles in x and y directions
        val tileXCount = (southEast.first - northWest.first + 1)
        val tileYCount = (southEast.second - northWest.second + 1)

        // Total tiles for this zoom level
        totalTiles += tileXCount * tileYCount
    }

    val sourcesCount = tilesSelected.count { it.enabled } + 1
    totalTiles *= sourcesCount

    return totalTiles
}

fun isOfflineRegionTileCountOverLimit(
    tileCount: Int,
    maxOfflineRegionTileCount: Int,
): Boolean = tileCount > maxOfflineRegionTileCount

// Convert latitude/longitude to tile coordinates
fun latLngToTile(lat: Double, lon: Double, zoom: Int, n: Int): Pair<Int, Int> {
    val x = ((lon + 180.0) / 360.0 * n).toInt()
    val latRad = Math.toRadians(lat)
    val y = ((1.0 - asinh(tan(latRad)) / PI) / 2.0 * n).toInt()
    return Pair(x, y)
}

fun verticesToBounds(vertices: List<LatLng>): LatLngBounds {
    return LatLngBounds.from(
        latNorth = vertices.maxOf { it.latitude },
        lonEast = vertices.maxOf { it.longitude },
        latSouth = vertices.minOf { it.latitude },
        lonWest = vertices.minOf { it.longitude })
}

fun isCoordinateInsideBounds(
    latitude: Double,
    longitude: Double,
    bounds: LatLngBounds
): Boolean {
    val isLatitudeInside = latitude in bounds.latitudeSouth..bounds.latitudeNorth
    if (!isLatitudeInside) {
        return false
    }

    val west = bounds.longitudeWest
    val east = bounds.longitudeEast
    val spansAntiMeridian = west > east || (east - west) > 180.0
    return if (!spansAntiMeridian) {
        longitude in west..east
    } else if (west > east) {
        longitude >= west || longitude <= east
    } else {
        longitude >= east || longitude <= west
    }
}
