package com.example.mapapp

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.maplibre.android.offline.OfflineRegion

class OfflineRegionsRepository(private val appContext: Context) {
    private val offlineRegionManager: OfflineRegionManager by lazy {
        OfflineRegionManager(appContext)
    }

    private val _groupedRegions = MutableStateFlow<List<OfflineRegionLayerGroup>>(emptyList())
    val groupedRegions: StateFlow<List<OfflineRegionLayerGroup>> = _groupedRegions.asStateFlow()

    @Volatile
    private var initialized = false

    fun initializeIfNeeded() {
        if (initialized) return
        synchronized(this) {
            if (initialized) return
            offlineRegionManager.initOfflineRegions { loaded ->
                _groupedRegions.value = loaded.toList()
            }
            initialized = true
        }
    }

    fun createRegion(
        region: RegionSelection,
        regionId: String,
        styleUri: String,
        styleId: String?,
        selectedSourceIds: List<String>,
        onError: (String) -> Unit = {},
    ) {
        initializeIfNeeded()
        offlineRegionManager.createOfflineRegion(
            region = region,
            regionId = regionId,
            styleUri = styleUri,
            styleId = styleId,
            context = appContext,
            selectedSourceIds = selectedSourceIds,
            onCreate = {
                _groupedRegions.value = offlineRegionManager.regions.toList()
            },
            onError = onError,
        )
        _groupedRegions.value = offlineRegionManager.regions.toList()
    }

    fun deleteRegionGroup(regionGroup: OfflineRegionLayerGroup) {
        initializeIfNeeded()
        offlineRegionManager.deleteOfflineRegionGroup(regionGroup)
        _groupedRegions.value = offlineRegionManager.regions.toList()
    }

    fun deleteRegionLayer(layer: OfflineRegion, regionGroup: OfflineRegionLayerGroup) {
        initializeIfNeeded()
        offlineRegionManager.deleteOfflineRegionLayer(layer, regionGroup)
        _groupedRegions.value = offlineRegionManager.regions.toList()
    }
}
