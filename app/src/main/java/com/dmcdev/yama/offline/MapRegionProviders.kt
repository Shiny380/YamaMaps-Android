package com.dmcdev.yama.offline

import android.util.Log
import org.json.JSONObject

private const val MAP_REGION_PROVIDERS_LOG_TAG = "MapRegionProviders"
private const val AVAILABLE_REGIONS_ROOT_ID = "__available_regions_root__"
private const val PROVIDER_REGION_PREFIX = "__provider__"

fun providerRegionId(providerId: String): String = "$PROVIDER_REGION_PREFIX$providerId"

data class MapRegionProvider(
    val id: String,
    val name: String,
    val navRegions: List<NavRegion> = emptyList(),
)

fun parseMapRegionProviders(json: JSONObject): List<MapRegionProvider> {
    val providers = mutableListOf<MapRegionProvider>()
    val keys = json.keys()
    while (keys.hasNext()) {
        val providerId = keys.next()
        val providerJson = json.optJSONObject(providerId)
        if (providerJson == null) {
            Log.w(MAP_REGION_PROVIDERS_LOG_TAG, "Skipping non-object provider entry: $providerId")
            continue
        }
        val providerName = providerJson.optString("name").trim().ifEmpty { providerId }
        val navRegionsArray = providerJson.optJSONArray("nav_regions")
        val navRegions = buildList {
            if (navRegionsArray != null) {
                for (index in 0 until navRegionsArray.length()) {
                    navRegionsArray.optJSONObject(index)?.let(::parseNavRegion)?.let(::add)
                }
            }
        }
        providers += MapRegionProvider(
            id = providerId,
            name = providerName,
            navRegions = navRegions,
        )
    }
    return providers
}

fun buildAvailableRegionsRoot(providers: List<MapRegionProvider>): NavRegion = NavRegion(
    id = AVAILABLE_REGIONS_ROOT_ID,
    name = "Regions",
    bounds = null,
    subRegions = providers.map { provider ->
        NavRegion(
            id = providerRegionId(provider.id),
            name = provider.name,
            bounds = null,
            subRegions = provider.navRegions,
        )
    },
)
