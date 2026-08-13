package com.dmcdev.yama.map.screen

import android.annotation.SuppressLint
import android.location.Location
import android.os.SystemClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import com.dmcdev.yama.draw.DrawingFeatureType
import com.dmcdev.yama.draw.GeoPoint
import com.dmcdev.yama.draw.MapDrawing
import com.dmcdev.yama.draw.formatMeasurementDistance
import com.dmcdev.yama.draw.segmentDistanceMeters
import com.dmcdev.yama.map.location.isFreshResolvedUserLocation
import com.dmcdev.yama.utils.AppLocationClient
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

internal data class PoiDistanceLocationFix(
    val latitude: Double,
    val longitude: Double,
    val provider: String?,
    val hasAccuracy: Boolean,
    val accuracyMeters: Float,
    val elapsedRealtimeNanos: Long,
)

@Composable
internal fun MapScreenSelectedPoiDistanceEffect(
    selectedDrawing: MapDrawing?,
    currentUserLocation: Location,
    locationClient: AppLocationClient,
    selectedPoiDistanceDisplay: MutableState<String?>,
) {
    val selectedPoiPoint = selectedDrawing?.selectedPoiPointOrNull()
    LaunchedEffect(selectedDrawing?.id, selectedPoiPoint) {
        if (selectedPoiPoint == null) {
            selectedPoiDistanceDisplay.value = null
            return@LaunchedEffect
        }

        selectedPoiDistanceDisplay.value = resolveSelectedPoiDistanceDisplay(
            poiPoint = selectedPoiPoint,
            currentUserLocation = currentUserLocation,
            locationClient = locationClient,
        )
    }
}

internal suspend fun resolveSelectedPoiDistanceDisplay(
    poiPoint: GeoPoint,
    currentUserLocation: Location,
    locationClient: AppLocationClient,
    nowElapsedRealtimeNanos: Long = SystemClock.elapsedRealtimeNanos(),
): String {
    return resolveSelectedPoiDistanceDisplay(
        poiPoint = poiPoint,
        currentUserLocation = currentUserLocation.toPoiDistanceLocationFix(),
        fallbackLastKnownLocation = awaitLastKnownLocationFix(
            locationClient = locationClient,
        ),
        nowElapsedRealtimeNanos = nowElapsedRealtimeNanos,
    )
}

@SuppressLint("MissingPermission")
internal suspend fun awaitLastKnownLocationFix(
    locationClient: AppLocationClient,
): PoiDistanceLocationFix? = suspendCancellableCoroutine { continuation ->
    locationClient.getLastKnownLocation(
        onSuccess = { location ->
            if (continuation.isActive) {
                continuation.resume(location?.toPoiDistanceLocationFix())
            }
        },
        onFailure = {
            if (continuation.isActive) {
                continuation.resume(null)
            }
        },
    )
}

internal fun resolveSelectedPoiDistanceDisplay(
    poiPoint: GeoPoint,
    currentUserLocation: PoiDistanceLocationFix?,
    fallbackLastKnownLocation: PoiDistanceLocationFix?,
    nowElapsedRealtimeNanos: Long,
): String {
    val resolvedLocation = currentUserLocation
        ?.takeIf { location -> location.isFresh(nowElapsedRealtimeNanos) }
        ?: fallbackLastKnownLocation?.takeIf { location -> location.isFresh(nowElapsedRealtimeNanos) }
    val distanceMeters = resolvedLocation?.let { location ->
        segmentDistanceMeters(
            first = GeoPoint(latitude = location.latitude, longitude = location.longitude),
            second = poiPoint,
        )
    }
    return distanceMeters?.let(::formatMeasurementDistance) ?: "--"
}

internal fun MapDrawing.selectedPoiPointOrNull(): GeoPoint? =
    takeIf { featureType == DrawingFeatureType.POI }?.points?.firstOrNull()

internal fun PoiDistanceLocationFix.isFresh(nowElapsedRealtimeNanos: Long): Boolean =
    isFreshResolvedUserLocation(
        locationProvider = provider,
        hasAccuracy = hasAccuracy,
        accuracyMeters = accuracyMeters,
        locationElapsedRealtimeNanos = elapsedRealtimeNanos,
        nowElapsedRealtimeNanos = nowElapsedRealtimeNanos,
    )

private fun Location.toPoiDistanceLocationFix(): PoiDistanceLocationFix = PoiDistanceLocationFix(
    latitude = latitude,
    longitude = longitude,
    provider = provider,
    hasAccuracy = hasAccuracy(),
    accuracyMeters = accuracy,
    elapsedRealtimeNanos = elapsedRealtimeNanos,
)
