package com.dmcdev.yama.offline

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PinnedOnlineRegionsTest {
    private val leaf = NavRegion(id = "tile-hakuba", name = "Hakuba", bounds = null)
    private val parent = NavRegion(
        id = "", name = "Nagano", bounds = null,
        subRegions = listOf(leaf),
    )
    private val providers = listOf(MapRegionProvider("japan", "Japan", listOf(parent)))

    @Test fun supportsParentsWithoutTileIdsAndDeepLeafPins() {
        val parentPin = createOnlineRegionPin(providers, parent)!!
        val leafPin = createOnlineRegionPin(providers, leaf)!!
        assertEquals(listOf("Nagano"), parentPin.pathNames)
        assertEquals("", parentPin.regionId)
        assertEquals(listOf("Nagano", "Hakuba"), leafPin.pathNames)
        assertEquals("tile-hakuba", leafPin.regionId)
        assertEquals(parent, resolveOnlineRegionPin(parentPin, providers)?.region)
        assertEquals(leaf, resolveOnlineRegionPin(leafPin, providers)?.region)
    }

    @Test fun equivalentRegionsInDifferentProvidersKeepIndependentPins() {
        // The same region object can appear in more than one provider.
        // A root row must pin the provider it belongs to, not the first match.
        val shared = NavRegion(id = "", name = "Alpine", bounds = null)
        val firstProvider = MapRegionProvider("one", "One", listOf(shared))
        val secondProvider = MapRegionProvider("two", "Two", listOf(shared))
        val firstPin = createOnlineRegionPin(listOf(firstProvider), shared)!!
        val secondPin = createOnlineRegionPin(listOf(secondProvider), shared)!!

        assertEquals("one", firstPin.providerId)
        assertEquals("two", secondPin.providerId)
        val pinned = toggleOnlineRegionPin(toggleOnlineRegionPin(emptyList(), firstPin), secondPin)
        assertEquals(listOf(firstPin, secondPin), pinned)
        assertEquals(listOf(secondPin), toggleOnlineRegionPin(pinned, firstPin))
    }

    @Test fun referenceMatchWinsOverEqualRegionInEarlierProvider() {
        val sameValues = NavRegion(id = "", name = "Alpine", bounds = null)
        val selected = sameValues.copy()
        val providers = listOf(
            MapRegionProvider("first", "First", listOf(sameValues)),
            MapRegionProvider("second", "Second", listOf(selected)),
        )
        assertEquals("second", createOnlineRegionPin(providers, selected)?.providerId)
    }

    @Test fun unavailableRegionsCannotBePinned() {
        val unavailable = NavRegion(
            id = "future", name = "Coming soon", bounds = null, available = false,
        )
        val unavailableParent = NavRegion(
            id = "", name = "Future parent", bounds = null, available = false,
            subRegions = listOf(leaf),
        )
        val withUnavailable = listOf(MapRegionProvider(
            "japan", "Japan", listOf(unavailable, unavailableParent),
        ))
        assertNull(createOnlineRegionPin(withUnavailable, unavailable))
        assertNull(createOnlineRegionPin(withUnavailable, unavailableParent))
        // An old pin remains removable even if its region is no longer available.
        assertEquals(
            unavailable,
            resolveOnlineRegionPin(PinnedOnlineRegion("japan", listOf("Coming soon"), "future"), withUnavailable)?.region,
        )
    }

    @Test fun pinnedRegionComposeKeysAreStableStringsAndUnique() {
        val leafPin = PinnedOnlineRegion("japan", listOf("Old", "Hakuba"), "hakuba")
        val movedLeaf = leafPin.copy(pathNames = listOf("New", "Hakuba"))
        val differentProvider = leafPin.copy(providerId = "other")
        val parent = PinnedOnlineRegion("japan", listOf("Old", "Hakuba"))

        assertEquals(leafPin.saveableKey(), movedLeaf.saveableKey())
        assertFalse(leafPin.saveableKey() == differentProvider.saveableKey())
        assertFalse(leafPin.saveableKey() == parent.saveableKey())
        assertFalse(parent.saveableKey() == parent.copy(pathNames = listOf("Old/Hakuba")).saveableKey())
    }

    @Test fun togglesWithoutDuplicatesAndPreservesOrder() {
        val first = createOnlineRegionPin(providers, parent)!!
        val second = createOnlineRegionPin(providers, leaf)!!
        val pinned = toggleOnlineRegionPin(toggleOnlineRegionPin(emptyList(), first), second)
        assertEquals(listOf(first, second), pinned)
        assertTrue(isOnlineRegionPinned(pinned, first))
        assertEquals(listOf(second), toggleOnlineRegionPin(pinned, first))
        assertEquals(emptyList<PinnedOnlineRegion>(), toggleOnlineRegionPin(listOf(first, first), first))
        assertFalse(isOnlineRegionPinned(listOf(second), first))
    }

    @Test fun movingPinsReordersAndRetainsStableIdentities() {
        val a = PinnedOnlineRegion("jp", listOf("A"))
        val b = PinnedOnlineRegion("jp", listOf("B"))
        val c = PinnedOnlineRegion("jp", listOf("C"))
        val initial = listOf(a, b, c)

        assertEquals(listOf(b, c, a), moveOnlineRegionPin(initial, 0, 2))
        assertEquals(listOf(c, a, b), moveOnlineRegionPin(initial, 2, 0))
        assertEquals(initial, moveOnlineRegionPin(initial, -1, 1))
        assertEquals(initial, moveOnlineRegionPin(initial, 1, 3))
        assertEquals(initial, moveOnlineRegionPin(initial, 1, 1))
    }

    @Test fun reorderingVisiblePinsPreservesUnresolvedCachedPins() {
        val a = createOnlineRegionPin(providers, parent)!!
        val b = createOnlineRegionPin(providers, leaf)!!
        val missing = PinnedOnlineRegion("missing-provider", listOf("Removed"))
        val saved = listOf(a, missing, b)

        assertEquals(listOf(b, missing, a), moveVisibleOnlineRegionPin(saved, providers, 0, 1))
        assertEquals(listOf(a, missing, b), moveVisibleOnlineRegionPin(saved, providers, 0, 9))
        assertEquals(saved, moveVisibleOnlineRegionPin(saved, emptyList(), 0, 1))
    }

    @Test fun removesMissingRegionsAndPreservesValidPins() {
        val parentPin = createOnlineRegionPin(providers, parent)!!
        val leafPin = createOnlineRegionPin(providers, leaf)!!
        val newProviders = listOf(MapRegionProvider("japan", "Japan", listOf(
            NavRegion(id = "", name = "Nagano", bounds = null)
        )))
        assertEquals(listOf(parentPin), reconcileOnlineRegionPins(
            listOf(parentPin, leafPin, leafPin), newProviders
        ))
        assertEquals(emptyList<PinnedOnlineRegion>(), reconcileOnlineRegionPins(
            listOf(parentPin), emptyList()
        ))
    }

    @Test fun leafPinSurvivesMoveWithinProvider() {
        val pin = createOnlineRegionPin(providers, leaf)!!
        val moved = listOf(MapRegionProvider("japan", "Japan", listOf(
            NavRegion(id = "", name = "New parent", bounds = null, subRegions = listOf(leaf))
        )))
        val resolved = resolveOnlineRegionPin(pin, moved)
        assertNotNull(resolved)
        assertEquals(listOf("New parent", "Hakuba"), resolved?.pin?.pathNames)
    }
}
