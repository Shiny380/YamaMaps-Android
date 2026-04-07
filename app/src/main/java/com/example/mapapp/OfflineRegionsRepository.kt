package com.example.mapapp

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class OfflineRegionsRepository(private val appContext: Context) {
    private val offlineRegionManager: OfflineRegionManager by lazy {
        OfflineRegionManager(appContext)
    }

    private val _offlineRegions = MutableStateFlow<List<OfflineRegionItem>>(emptyList())
    val offlineRegions: StateFlow<List<OfflineRegionItem>> = _offlineRegions.asStateFlow()

    @Volatile
    private var initialized = false

    fun initializeIfNeeded() {
        if (initialized) return
        synchronized(this) {
            if (initialized) return
            offlineRegionManager.initOfflineRegions { loaded ->
                _offlineRegions.value = loaded.toList()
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
                _offlineRegions.value = offlineRegionManager.regions.toList()
            },
            onError = onError,
        )
        _offlineRegions.value = offlineRegionManager.regions.toList()
    }

    fun deleteRegion(region: OfflineRegionItem) {
        initializeIfNeeded()
        offlineRegionManager.deleteOfflineRegion(region)
        _offlineRegions.value = offlineRegionManager.regions.toList()
    }
}
