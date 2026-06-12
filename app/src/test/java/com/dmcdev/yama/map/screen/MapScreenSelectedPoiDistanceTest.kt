package com.dmcdev.yama.map.screen

import com.dmcdev.yama.draw.DrawingFeatureType
import com.dmcdev.yama.draw.GeoPoint
import com.dmcdev.yama.draw.MapDrawing
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MapScreenSelectedPoiDistanceTest {
    @Test
    fun resolveSelectedPoiDistanceDisplay_usesFreshCurrentLocation() {
        val nowElapsedRealtimeNanos = 5_000_000_000L
        val currentLocation = testLocationFix(
            latitude = 0.0,
            longitude = 0.0,
            elapsedRealtimeNanos = nowElapsedRealtimeNanos - 1_000_000_000L,
        )

        val display = resolveSelectedPoiDistanceDisplay(
            poiPoint = GeoPoint(latitude = 0.0, longitude = 0.001),
            currentUserLocation = currentLocation,
            fallbackLastKnownLocation = testLocationFix(
                latitude = 10.0,
                longitude = 10.0,
                elapsedRealtimeNanos = nowElapsedRealtimeNanos - 1_000_000_000L,
            ),
            nowElapsedRealtimeNanos = nowElapsedRealtimeNanos,
        )

        assertEquals("111 m", display)
    }

    @Test
    fun resolveSelectedPoiDistanceDisplay_fallsBackToFreshLastKnownLocation() {
        val nowElapsedRealtimeNanos = 5_000_000_000L
        val currentLocation = testLocationFix(
            latitude = 0.0,
            longitude = 0.0,
            elapsedRealtimeNanos = nowElapsedRealtimeNanos - 20_000_000_000L,
        )

        val display = resolveSelectedPoiDistanceDisplay(
            poiPoint = GeoPoint(latitude = 0.0, longitude = 0.001),
            currentUserLocation = currentLocation,
            fallbackLastKnownLocation = testLocationFix(
                latitude = 0.0,
                longitude = 0.0,
                elapsedRealtimeNanos = nowElapsedRealtimeNanos - 1_000_000_000L,
            ),
            nowElapsedRealtimeNanos = nowElapsedRealtimeNanos,
        )

        assertEquals("111 m", display)
    }

    @Test
    fun resolveSelectedPoiDistanceDisplay_returnsFallbackWhenLocationsUnavailableOrStale() {
        val nowElapsedRealtimeNanos = 5_000_000_000L
        val currentLocation = testLocationFix(
            latitude = 0.0,
            longitude = 0.0,
            elapsedRealtimeNanos = nowElapsedRealtimeNanos - 20_000_000_000L,
        )

        val display = resolveSelectedPoiDistanceDisplay(
            poiPoint = GeoPoint(latitude = 0.0, longitude = 0.001),
            currentUserLocation = currentLocation,
            fallbackLastKnownLocation = testLocationFix(
                latitude = 0.0,
                longitude = 0.0,
                elapsedRealtimeNanos = nowElapsedRealtimeNanos - 20_000_000_000L,
            ),
            nowElapsedRealtimeNanos = nowElapsedRealtimeNanos,
        )

        assertEquals("--", display)
    }

    @Test
    fun selectedPoiPointOrNull_returnsPointOnlyForPoiDrawings() {
        val poiPoint = GeoPoint(latitude = -36.0, longitude = 148.0)
        val poiDrawing =
            MapDrawing(id = "1", featureType = DrawingFeatureType.POI, points = listOf(poiPoint))
        val lineDrawing = MapDrawing(
            id = "2",
            featureType = DrawingFeatureType.LINE,
            points = listOf(poiPoint, GeoPoint(latitude = -36.1, longitude = 148.1)),
        )

        assertEquals(poiPoint, poiDrawing.selectedPoiPointOrNull())
        assertNull(lineDrawing.selectedPoiPointOrNull())
    }

    private fun testLocationFix(
        latitude: Double,
        longitude: Double,
        elapsedRealtimeNanos: Long,
        accuracyMeters: Float = 8f,
    ): PoiDistanceLocationFix = PoiDistanceLocationFix(
        latitude = latitude,
        longitude = longitude,
        provider = "gps",
        hasAccuracy = true,
        accuracyMeters = accuracyMeters,
        elapsedRealtimeNanos = elapsedRealtimeNanos,
    )
}
