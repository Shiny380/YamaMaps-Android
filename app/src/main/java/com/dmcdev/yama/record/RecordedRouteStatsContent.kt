package com.dmcdev.yama.record

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.dmcdev.yama.elevation.ElevationProfile
import com.dmcdev.yama.elevation.ElevationProfileContent

@Composable
fun RecordedRouteStatsContent(
    recordedDurationMillis: Long?,
    stats: RecordedRouteStats,
    elevationProfile: ElevationProfile?,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        RouteStatsGrid(
            recordedDurationMillis = recordedDurationMillis,
            stats = stats,
        )
        ElevationProfileContent(profile = elevationProfile)
    }
}
