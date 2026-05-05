package com.dmcdev.yama.offline
import com.dmcdev.yama.*
import com.dmcdev.yama.R
import com.dmcdev.yama.BuildConfig


import android.content.Context
import kotlinx.coroutines.flow.StateFlow
import org.maplibre.android.geometry.LatLngBounds

class OfflineRegionsRepository(private val appContext: Context) {
    private val offlineRegionManager: OfflineRegionManager by lazy {
        OfflineRegionManager(appContext)
    }
    val offlineRegions: StateFlow<List<OfflineRegionItem>>
        get() = offlineRegionManager.regions

    @Volatile
    private var initialized = false

    fun initializeIfNeeded() {
        if (initialized) return
        synchronized(this) {
            if (initialized) return
            offlineRegionManager.initOfflineRegions()
            initialized = true
        }
    }

    fun createRegion(
        region: RegionSelection,
        regionId: String,
        sourceRegionName: String,
        styleUri: String,
        onlineStyleUri: String,
        sourceRegionBounds: LatLngBounds,
        defaultRegionMinZoom: Double,
        styleId: String?,
        selectedSourceIds: List<String>,
        onError: (String) -> Unit = {},
    ) {
        initializeIfNeeded()
        offlineRegionManager.createOfflineRegion(
            region = region,
            regionId = regionId,
            sourceRegionName = sourceRegionName,
            styleUri = styleUri,
            onlineStyleUri = onlineStyleUri,
            sourceRegionBounds = sourceRegionBounds,
            defaultRegionMinZoom = defaultRegionMinZoom,
            styleId = styleId,
            context = appContext,
            selectedSourceIds = selectedSourceIds,
            onError = onError,
        )
    }

    fun deleteRegion(region: OfflineRegionItem) {
        initializeIfNeeded()
        offlineRegionManager.deleteOfflineRegion(region)
    }

    suspend fun renameRegion(region: OfflineRegionItem, requestedName: String) {
        initializeIfNeeded()
        offlineRegionManager.renameOfflineRegion(region, requestedName)
    }
}
