package com.dmcdev.yama

import android.util.Log
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.dmcdev.yama.offline.MapRegionProvider
import com.dmcdev.yama.offline.NavRegion
import com.dmcdev.yama.offline.OfflineRegionItem
import com.dmcdev.yama.offline.PinnedOnlineRegion
import com.dmcdev.yama.offline.RegionInfoDialog
import com.dmcdev.yama.offline.RegionNavigationList
import com.dmcdev.yama.offline.SavedRegionsScreen
import com.dmcdev.yama.subscriptions.EntitlementPolicy
import com.dmcdev.yama.subscriptions.UserEntitlements
import com.dmcdev.yama.tutorial.MapTutorials
import com.dmcdev.yama.tutorial.tutorialTarget
import com.dmcdev.yama.ui.TextTabOption
import com.dmcdev.yama.ui.TextTabbedSwitch
import com.dmcdev.yama.ui.resolveSavedEnumEntry
import kotlinx.coroutines.launch

internal enum class RegionsTab(val label: String) {
    Online("Online"),
    Offline("Offline"),
}

internal fun resolveRegionsTab(savedKey: String?): RegionsTab =
    resolveSavedEnumEntry(savedKey, RegionsTab.Online)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun RegionsScreen(
    selectedTab: RegionsTab,
    onSelectedTabChange: (RegionsTab) -> Unit,
    currentRegion: NavRegion?,
    regionHistoryCount: Int,
    regionProviders: List<MapRegionProvider>,
    pinnedOnlineRegions: List<PinnedOnlineRegion>,
    onPinClick: (PinnedOnlineRegion) -> Unit,
    onPinnedRegionClick: (PinnedOnlineRegion) -> Unit,
    onUnpinClick: (PinnedOnlineRegion) -> Unit,
    onReorderPins: (Int, Int) -> Unit,
    rootNavRegion: NavRegion?,
    offlineRegions: List<OfflineRegionItem>,
    hasServerConnectionIssue: Boolean,
    isLoadingInitial: Boolean,
    isEntitlementsLoading: Boolean,
    entitlements: UserEntitlements,
    isRefreshingRegions: Boolean,
    onRefreshPulled: suspend () -> Unit,
    onOnlineRegionClicked: (NavRegion) -> Unit,
    onRootProviderRegionClicked: (String, NavRegion) -> Unit,
    onOfflineRegionClicked: (OfflineRegionItem) -> Unit,
    onRenameOfflineRegion: suspend (OfflineRegionItem, String) -> Unit,
    onDeleteOfflineRegion: (OfflineRegionItem) -> Unit,
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val coroutineScope = rememberCoroutineScope()
    var pendingOfflineRegionRename by remember {
        mutableStateOf<OfflineRegionItem?>(null)
    }
    var renameOfflineRegionName by rememberSaveable { mutableStateOf("") }
    var selectedRegionInfo by rememberSaveable { mutableStateOf<NavRegion?>(null) }

    Column(
        modifier = modifier.fillMaxSize(),
    ) {
        TopAppBar(
            title = { Text("Regions") },
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = MaterialTheme.colorScheme.surface,
            ),
        )
        TextTabbedSwitch(
            selectedValue = selectedTab,
            options = RegionsTab.entries.map { tab ->
                TextTabOption(value = tab, label = tab.label)
            },
            onValueSelected = onSelectedTabChange,
        )
        if (isEntitlementsLoading) {
            Text(
                text = "Verifying subscription…",
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                style = MaterialTheme.typography.bodySmall,
            )
        }

        when (selectedTab) {
            RegionsTab.Online -> {
                RegionNavigationList(
                    modifier = Modifier
                        .weight(1f)
                        .tutorialTarget(MapTutorials.mainMenuRegionsListTarget),
                    currentRegion = currentRegion,
                    regionHistoryCount = regionHistoryCount,
                    hasServerConnectionIssue = hasServerConnectionIssue,
                    isLoadingInitial = isLoadingInitial,
                    isRefreshing = isRefreshingRegions,
                    regionProviders = regionProviders,
                    rootNavRegion = rootNavRegion,
                    onRefreshPulled = onRefreshPulled,
                    onRegionClick = onOnlineRegionClicked,
                    onRootProviderRegionClick = onRootProviderRegionClicked,
                    onInfoClick = { selectedRegionInfo = it },
                    pinnedOnlineRegions = pinnedOnlineRegions,
                    onPinClick = onPinClick,
                    onPinnedRegionClick = onPinnedRegionClick,
                    onUnpinClick = onUnpinClick,
                    onReorderPins = onReorderPins,
                    onBackClick = onBackClick,
                    isRegionEnabled = { region ->
                        isEntitlementsLoading || EntitlementPolicy.canOpenRegion(
                            region,
                            entitlements
                        )
                    },
                    isRegionLocked = { region ->
                        !isEntitlementsLoading && EntitlementPolicy.isRegionLocked(
                            region,
                            entitlements
                        )
                    },
                    showTopBar = false,
                )
                selectedRegionInfo?.let { region ->
                    RegionInfoDialog(
                        region = region,
                        onDismiss = { selectedRegionInfo = null },
                    )
                }
            }

            RegionsTab.Offline -> {
                SavedRegionsScreen(
                    regions = offlineRegions,
                    modifier = Modifier.weight(1f),
                    onRegionClicked = onOfflineRegionClicked,
                    onRegionRenameRequested = { region ->
                        pendingOfflineRegionRename = region
                        renameOfflineRegionName = region.userLabel
                    },
                    pendingRegionRename = pendingOfflineRegionRename,
                    renameRegionName = renameOfflineRegionName,
                    onRenameRegionNameChange = { renameOfflineRegionName = it },
                    onDismissRegionRename = {
                        pendingOfflineRegionRename = null
                        renameOfflineRegionName = ""
                    },
                    onConfirmRegionRename = {
                        val region = pendingOfflineRegionRename
                        val trimmedName = renameOfflineRegionName.trim()
                        if (region != null && trimmedName.isNotEmpty()) {
                            coroutineScope.launch {
                                val renameResult = runCatching {
                                    onRenameOfflineRegion(region, trimmedName)
                                }
                                renameResult.onSuccess {
                                    pendingOfflineRegionRename = null
                                    renameOfflineRegionName = ""
                                }
                                renameResult.onFailure { exception ->
                                    Log.e(
                                        MAP_SCREEN_TAG,
                                        "Failed to rename offline region ${region.id}",
                                        exception,
                                    )
                                }
                            }
                        }
                    },
                    onRegionDeleted = onDeleteOfflineRegion,
                    showTopBar = false,
                )
            }
        }
    }
}
