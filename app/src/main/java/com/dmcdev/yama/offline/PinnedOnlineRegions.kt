package com.dmcdev.yama.offline

/** An online region pin. Parent regions may not have a tile ID, so retain their full path. */
data class PinnedOnlineRegion(
    val providerId: String,
    val pathNames: List<String>,
    val regionId: String = "",
)

/**
 * LazyColumn keys must be Bundle-saveable. Encode the same pin identity as a String,
 * rather than passing the PinnedOnlineRegion object into the lazy item key.
 */
fun PinnedOnlineRegion.saveableKey(): String = buildString {
    append(providerId.length).append(':').append(providerId)
    if (regionId.isNotBlank()) {
        append(":id:").append(regionId)
    } else {
        append(":path:")
        pathNames.forEach { name -> append(name.length).append(':').append(name) }
    }
}

data class ResolvedPinnedOnlineRegion(
    val pin: PinnedOnlineRegion,
    val region: NavRegion,
    val path: List<NavRegion>,
)

private fun findRegionPath(
    regions: List<NavRegion>,
    matches: (NavRegion) -> Boolean,
): List<NavRegion>? {
    for (region in regions) {
        if (matches(region)) return listOf(region)
        val childPath = findRegionPath(region.subRegions, matches)
        if (childPath != null) return listOf(region) + childPath
    }
    return null
}

fun createOnlineRegionPin(
    providers: List<MapRegionProvider>,
    region: NavRegion,
): PinnedOnlineRegion? {
    if (!region.available) return null
    // Search every provider by reference before using structural equality:
    // two providers can contain equal-valued, but distinct, region objects.
    val match = providers.firstNotNullOfOrNull { provider ->
        findRegionPath(provider.navRegions) { it === region }?.let { provider to it }
    } ?: providers.firstNotNullOfOrNull { provider ->
        findRegionPath(provider.navRegions) { it == region }?.let { provider to it }
    }
    return match?.let { (provider, path) ->
        PinnedOnlineRegion(provider.id, path.map { it.name }, region.id)
    }
}

fun resolveOnlineRegionPin(
    pin: PinnedOnlineRegion,
    providers: List<MapRegionProvider>,
): ResolvedPinnedOnlineRegion? {
    val provider = providers.firstOrNull { it.id == pin.providerId } ?: return null
    val path = if (pin.regionId.isNotBlank()) {
        findRegionPath(provider.navRegions) { it.id == pin.regionId }
    } else {
        var nodes = provider.navRegions
        val resolved = mutableListOf<NavRegion>()
        for (name in pin.pathNames) {
            val node = nodes.firstOrNull { it.name == name } ?: return null
            resolved += node
            nodes = node.subRegions
        }
        resolved.takeIf { it.isNotEmpty() }
    } ?: return null
    val resolvedPin = pin.copy(pathNames = path.map { it.name })
    return ResolvedPinnedOnlineRegion(resolvedPin, path.last(), path)
}

/** Tile IDs identify leaf regions; parents without IDs use their full provider-relative path. */
fun sameOnlineRegionPin(a: PinnedOnlineRegion, b: PinnedOnlineRegion): Boolean =
    a.providerId == b.providerId && if (a.regionId.isNotBlank() || b.regionId.isNotBlank()) {
        a.regionId.isNotBlank() && a.regionId == b.regionId
    } else {
        a.pathNames == b.pathNames
    }

/** Preserve pin order while dropping equivalent identities, including old duplicate saves. */
fun distinctOnlineRegionPins(pins: List<PinnedOnlineRegion>): List<PinnedOnlineRegion> = buildList {
    pins.forEach { pin ->
        if (none { sameOnlineRegionPin(it, pin) }) add(pin)
    }
}

fun reconcileOnlineRegionPins(
    pins: List<PinnedOnlineRegion>,
    providers: List<MapRegionProvider>,
): List<PinnedOnlineRegion> =
    distinctOnlineRegionPins(pins.mapNotNull { resolveOnlineRegionPin(it, providers)?.pin })

fun toggleOnlineRegionPin(
    pins: List<PinnedOnlineRegion>,
    pin: PinnedOnlineRegion,
): List<PinnedOnlineRegion> =
    if (pins.any { sameOnlineRegionPin(it, pin) }) {
        pins.filterNot { sameOnlineRegionPin(it, pin) }
    } else {
        pins + pin
    }

fun isOnlineRegionPinned(pins: List<PinnedOnlineRegion>, pin: PinnedOnlineRegion): Boolean =
    pins.any { sameOnlineRegionPin(it, pin) }

/** Moves one pin while preserving all other pinned-region identities and order. */
fun moveOnlineRegionPin(
    pins: List<PinnedOnlineRegion>,
    fromIndex: Int,
    toIndex: Int,
): List<PinnedOnlineRegion> {
    if (fromIndex !in pins.indices || toIndex !in pins.indices || fromIndex == toIndex) {
        return pins
    }
    return pins.toMutableList().apply {
        add(toIndex, removeAt(fromIndex))
    }
}

/** Reorder only currently resolved pins. Unresolved cached pins stay persisted until refresh. */
fun moveVisibleOnlineRegionPin(
    pins: List<PinnedOnlineRegion>,
    providers: List<MapRegionProvider>,
    fromIndex: Int,
    toIndex: Int,
): List<PinnedOnlineRegion> {
    val visibleIndices = pins.indices.filter { resolveOnlineRegionPin(pins[it], providers) != null }
    val visiblePins = visibleIndices.map(pins::get)
    val reordered = moveOnlineRegionPin(visiblePins, fromIndex, toIndex)
    if (reordered == visiblePins) return pins
    return pins.toMutableList().apply {
        visibleIndices.forEachIndexed { position, index -> this[index] = reordered[position] }
    }
}
