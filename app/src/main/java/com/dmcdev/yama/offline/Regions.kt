package com.dmcdev.yama.offline
import com.dmcdev.yama.*
import com.dmcdev.yama.R
import com.dmcdev.yama.BuildConfig


import android.os.Parcelable
import android.util.Log
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBackIosNew
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import kotlinx.parcelize.Parcelize
import org.json.JSONObject
import org.maplibre.android.geometry.LatLngBounds

@Parcelize
data class NavRegion(
    val id: String,
    val name: String,
    val bounds: LatLngBounds,
    val subRegions: List<NavRegion> = emptyList()
) : Parcelable

// Helper function to flatten the region hierarchy for save/restore
fun flattenRegions(region: NavRegion): List<NavRegion> {
    return listOf(region) + region.subRegions.flatMap { flattenRegions(it) }
}

fun parseNavRegion(json: JSONObject): NavRegion? {
    // tile_id is optional; hierarchy navigation uses names.
    val id = json.optString("tile_id")
    val name = json.optString("name")
    if (name.isEmpty()) {
        Log.e("MapScreen", "Region name is missing in JSON object")
        return null
    }
    val boundsObject = json.optJSONObject("bounds")
    if (boundsObject == null) {
        Log.e("MapScreen", "Region bounds are missing for '$name'")
        return null
    }
    val bounds = LatLngBounds.from(
        boundsObject.optDouble("north", 0.0),
        boundsObject.optDouble("east", 0.0),
        boundsObject.optDouble("south", 0.0),
        boundsObject.optDouble("west", 0.0)
    )
    val subRegionsArray = json.optJSONArray("subRegions")
    val subRegions = mutableListOf<NavRegion>()
    if (subRegionsArray != null) {
        for (i in 0 until subRegionsArray.length()) {
            parseNavRegion(subRegionsArray.getJSONObject(i))?.let {
                subRegions.add(it)
            }
        }
    }
    return NavRegion(id, name, bounds, subRegions)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RegionNavigationList(
    modifier: Modifier = Modifier,
    currentRegion: NavRegion?,
    regionHistoryCount: Int,
    rootNavRegion: NavRegion? = null,
    hasServerConnectionIssue: Boolean = false,
    isLoadingInitial: Boolean = false,
    isRefreshing: Boolean = false,
    onRefreshPulled: suspend () -> Unit = {},
    onRegionClick: (NavRegion) -> Unit = {},
    onOpenInMap: (NavRegion) -> Unit = {},
    onBackClick: () -> Unit = {},
) {
    var refreshTrigger by remember { mutableIntStateOf(0) }
    val displayRegion = currentRegion ?: rootNavRegion
    val visibleRegions = displayRegion?.subRegions ?: emptyList()

    LaunchedEffect(refreshTrigger) {
        if (refreshTrigger > 0) {
            onRefreshPulled()
        }
    }

    BackHandler(enabled = regionHistoryCount > 1) {
        onBackClick()
    }
    Scaffold(
        modifier = modifier, topBar = {
            TopAppBar(title = { Text(displayRegion?.name ?: "") }, navigationIcon = {
                if (regionHistoryCount > 1) {
                    IconButton(onClick = onBackClick) {
                        Icon(Icons.Default.ArrowBackIosNew, contentDescription = "Back")
                    }
                }
            })
        }) { padding ->
        val pullRefreshState = rememberPullToRefreshState()

        Box(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
        ) {
            if (isLoadingInitial && rootNavRegion == null) {
                Box(
                    modifier = Modifier
                        .fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator()
                }
            } else if (rootNavRegion == null) {
                PullToRefreshBox(
                    modifier = Modifier
                        .fillMaxSize(),
                    state = pullRefreshState,
                    isRefreshing = isRefreshing,
                    onRefresh = { refreshTrigger++ },
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        if (hasServerConnectionIssue) {
                            ConnectionStatusBanner(
                                translucent = false,
                                modifier = Modifier.fillMaxWidth(),
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                        }
                        Spacer(modifier = Modifier.weight(1f))
                        Text("Error loading map configuration.")
                        Spacer(modifier = Modifier.height(8.dp))
                        Text("Pull down to refresh")
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            } else {
                PullToRefreshBox(
                    modifier = Modifier
                        .fillMaxSize(),
                    state = pullRefreshState,
                    isRefreshing = isRefreshing,
                    onRefresh = { refreshTrigger++ },
                ) {
                    Box(
                        modifier = Modifier
                            .background(Color.DarkGray)
                            .clickable(
                                interactionSource = null, indication = null, onClick = {})
                    ) {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            if (hasServerConnectionIssue) {
                                item {
                                    ConnectionStatusBanner(
                                        translucent = false,
                                        modifier = Modifier.padding(bottom = 4.dp),
                                    )
                                }
                            }
                            items(visibleRegions) { region ->
                                NavRegionItem(
                                    region, onClick = onRegionClick, onOpenIn = onOpenInMap
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun NavRegionItem(
    region: NavRegion, onClick: (NavRegion) -> Unit, onOpenIn: (NavRegion) -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick(region) },
        elevation = CardDefaults.cardElevation(4.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier.padding(16.dp)
            ) {
                Text(region.name, style = MaterialTheme.typography.titleMedium)
            }
            Spacer(modifier = Modifier.weight(1f))
            if (region.subRegions.isNotEmpty()) {
                IconButton(onClick = { onOpenIn(region) }) {
                    Icon(
                        painter = painterResource(id = R.drawable.iconopenin),
                        contentDescription = "Open in map",
                        modifier = Modifier.requiredSize(24.dp)
                    )
                }
            }
        }
    }
}
