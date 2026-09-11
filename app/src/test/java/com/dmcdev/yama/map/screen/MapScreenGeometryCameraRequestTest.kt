package com.dmcdev.yama.map.screen

import com.dmcdev.yama.map.location.resolveGeometryCameraTarget
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.maplibre.android.geometry.LatLng

class MapScreenGeometryCameraRequestTest {
    @Test
    fun consumeGeometryCameraRequest_keepsNewerRequest() {
        val target = requireNotNull(resolveGeometryCameraTarget(listOf(LatLng(-35.0, 149.0))))
        val request = GeometryCameraRequest(requestToken = 2, target = target)

        assertEquals(request, consumeGeometryCameraRequest(request, requestToken = 1))
    }

    @Test
    fun consumeGeometryCameraRequest_clearsMatchingRequest() {
        val target = requireNotNull(resolveGeometryCameraTarget(listOf(LatLng(-35.0, 149.0))))
        val request = GeometryCameraRequest(requestToken = 2, target = target)

        assertNull(consumeGeometryCameraRequest(request, requestToken = 2))
    }
}
