package com.dmcdev.yama.utils

import com.dmcdev.yama.offline.PinnedOnlineRegion
import org.junit.Assert.assertEquals
import org.junit.Test

class MapSessionStorePinnedRegionsTest {
    @Test fun pinnedRegionsRoundTripInOrder() {
        val pins = listOf(
            PinnedOnlineRegion("jp", listOf("Nagano")),
            PinnedOnlineRegion("jp", listOf("Nagano", "Hakuba"), "hakuba-id"),
        )
        assertEquals(
            pins,
            MapSessionStore.decodePinnedOnlineRegions(MapSessionStore.encodePinnedOnlineRegions(pins)),
        )
    }

    @Test fun duplicateStoredPinIdsAreRemovedBeforeRendering() {
        val pins = listOf(
            PinnedOnlineRegion("jp", listOf("Old", "Hakuba"), "hakuba"),
            PinnedOnlineRegion("jp", listOf("New", "Hakuba"), "hakuba"),
            PinnedOnlineRegion("jp", listOf("Nagano")),
        )
        assertEquals(
            listOf(pins[0], pins[2]),
            MapSessionStore.decodePinnedOnlineRegions(MapSessionStore.encodePinnedOnlineRegions(pins)),
        )
    }

    @Test fun malformedPinsAndMissingFieldsAreIgnored() {
        assertEquals(emptyList<PinnedOnlineRegion>(), MapSessionStore.decodePinnedOnlineRegions("invalid"))
        assertEquals(emptyList<PinnedOnlineRegion>(), MapSessionStore.decodePinnedOnlineRegions("[]"))
        assertEquals(
            listOf(PinnedOnlineRegion("jp", listOf("Nagano"))),
            MapSessionStore.decodePinnedOnlineRegions(
                """[{"providerId":"","pathNames":[""]},{"providerId":"jp","pathNames":["Nagano"]}]"""
            ),
        )
    }
}
