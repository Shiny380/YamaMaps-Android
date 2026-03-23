package com.example.mapapp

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
import androidx.compose.runtime.mutableStateOf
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
    // id can be empty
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
    regionHistory: MutableList<NavRegion>?,
    rootNavRegion: NavRegion? = null,
    onRefreshPulled: suspend () -> Unit = {},
    onRegionClick: (NavRegion) -> Unit = {},
    onOpenInMap: (NavRegion) -> Unit = {},
    onBackClick: () -> Unit = {},
) {
    var isLoadingData by remember { mutableStateOf(true) }
    var refreshTrigger by remember { mutableIntStateOf(0) }

    LaunchedEffect(refreshTrigger) {
        isLoadingData = true
        onRefreshPulled()
        isLoadingData = false
    }

    regionHistory?.let {
        BackHandler(enabled = regionHistory.size > 1) {
            onBackClick()
        }
    }
    Scaffold(
        modifier = modifier, topBar = {
            TopAppBar(title = { Text(currentRegion?.name ?: "") }, navigationIcon = {
                regionHistory?.size?.let {
                    if (it > 1) { // Show back button only if not at root
                        IconButton(onClick = onBackClick) {
                            Icon(Icons.Default.ArrowBackIosNew, contentDescription = "Back")
                        }
                    }
                }
            })
        }) { padding ->

        if (isLoadingData && rootNavRegion == null) {
            Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        } else if (rootNavRegion == null) {
            val pullRefreshState = rememberPullToRefreshState()
            PullToRefreshBox(
                state = pullRefreshState,
                isRefreshing = isLoadingData,
                onRefresh = { refreshTrigger++ },
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text("Error loading map configuration.")
                    Spacer(modifier = Modifier.height(8.dp))
                    Text("Pull down to refresh")
                }
            }
        } else {
            Box(
                modifier = Modifier
                    .padding(padding)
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
                    items(currentRegion?.subRegions ?: emptyList()) { region ->
                        NavRegionItem(
                            region, onClick = onRegionClick, onOpenIn = onOpenInMap
                        )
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
