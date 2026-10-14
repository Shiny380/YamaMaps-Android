package com.dmcdev.yama.library

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.dmcdev.yama.draw.cloud.GeoJsonPrivateDocumentListItem
import com.dmcdev.yama.draw.savedplan.PlanOwnershipFilter
import com.dmcdev.yama.draw.savedplan.PlanOwnershipFilterChips
import com.dmcdev.yama.draw.savedplan.matchesPlanOwnershipFilter
import com.dmcdev.yama.record.cloud.ActivityCloudSummary
import com.dmcdev.yama.ui.TextTabOption
import com.dmcdev.yama.ui.TextTabbedSwitch
import com.dmcdev.yama.ui.resolveSavedEnumEntry

internal enum class LibraryTab(val label: String) {
    Canvases("Plans"),
    Activities("Activities"),
}

internal const val LIBRARY_EMPTY_STATE_TEST_TAG = "library_empty_state"

internal fun resolveLibraryTab(savedKey: String?): LibraryTab =
    resolveSavedEnumEntry(savedKey, LibraryTab.Canvases)

internal data class LibraryScreenState(
    val selectedTab: LibraryTab,
    val currentUserId: String? = null,
    val canImport: Boolean,
    val isLoading: Boolean,
    val isRefreshing: Boolean,
    val emptyMessage: String,
    val signedOutMessage: String? = null,
    val recordingGroups: List<LibraryRegionGroup<LibraryRecordingRow>> = emptyList(),
    val cloudOnlyActivities: List<ActivityCloudSummary> = emptyList(),
    val canvasGroups: List<LibraryRegionGroup<LibraryCanvasRow>> = emptyList(),
    val cloudOnlyPlans: List<GeoJsonPrivateDocumentListItem> = emptyList(),
    val restoringPlanIds: Set<String> = emptySet(),
    val openingPlanIds: Set<String> = emptySet(),
    val restoringActivityIds: Set<String> = emptySet(),
    val openingActivityIds: Set<String> = emptySet(),
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LibraryScreen(
    state: LibraryScreenState,
    onTabSelected: (LibraryTab) -> Unit,
    onImportClick: () -> Unit,
    onCanvasOpenRequested: (LibraryCanvasRow) -> Unit,
    onCanvasExportRequested: (LibraryCanvasRow) -> Unit,
    onCanvasCopyRequested: ((LibraryCanvasRow) -> Unit)? = null,
    onCanvasInfoRequested: (LibraryCanvasRow) -> Unit,
    onCanvasDeleteRequested: (LibraryCanvasRow) -> Unit,
    onCloudPlanOpenRequested: (GeoJsonPrivateDocumentListItem) -> Unit,
    onCloudPlanRestoreRequested: (GeoJsonPrivateDocumentListItem) -> Unit,
    onRecordingOpenRequested: (LibraryRecordingRow) -> Unit,
    onRecordingTrackRequested: (LibraryRecordingRow) -> Unit,
    onRecordingExportRequested: (LibraryRecordingRow) -> Unit,
    onRecordingInfoRequested: (LibraryRecordingRow) -> Unit,
    onRecordingDeleteRequested: (LibraryRecordingRow) -> Unit,
    onCloudActivityOpenRequested: (ActivityCloudSummary) -> Unit,
    onCloudActivityRestoreRequested: (ActivityCloudSummary) -> Unit,
    onRefreshRequested: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val pullRefreshState = rememberPullToRefreshState()
    var planOwnershipFilter by rememberSaveable { mutableStateOf(PlanOwnershipFilter.ALL) }
    val visibleCanvasGroups = state.canvasGroups
        .map { group ->
            group.copy(items = group.items.filter {
                it.canvas.matchesPlanOwnershipFilter(
                    planOwnershipFilter
                )
            })
        }
        .filter { it.items.isNotEmpty() }
    val visibleCloudOnlyPlans = state.cloudOnlyPlans.filter {
        it.matchesPlanOwnershipFilter(planOwnershipFilter, state.currentUserId)
    }

    Column(
        modifier = modifier.fillMaxSize(),
    ) {
        TopAppBar(
            title = { Text("Library") },
            actions = {
                TextButton(
                    onClick = onImportClick,
                    enabled = state.canImport,
                ) {
                    Text("Import")
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = MaterialTheme.colorScheme.surface,
            ),
        )
        TextTabbedSwitch(
            selectedValue = state.selectedTab,
            options = LibraryTab.entries.map { tab ->
                TextTabOption(value = tab, label = tab.label)
            },
            onValueSelected = onTabSelected,
        )
        if (state.selectedTab == LibraryTab.Canvases) {
            PlanOwnershipFilterChips(
                selected = planOwnershipFilter,
                onSelected = { planOwnershipFilter = it },
                modifier = Modifier.padding(horizontal = 16.dp),
            )
        }
        PullToRefreshBox(
            modifier = Modifier
                .fillMaxSize()
                .weight(1f),
            state = pullRefreshState,
            isRefreshing = state.isRefreshing,
            onRefresh = onRefreshRequested,
        ) {
            when {
                state.signedOutMessage != null -> {
                    LibraryEmptyState(
                        message = state.signedOutMessage,
                        modifier = Modifier.fillMaxSize(),
                    )
                }

                state.isLoading -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator()
                    }
                }

                state.selectedTab == LibraryTab.Activities &&
                        (state.recordingGroups.isNotEmpty() || state.cloudOnlyActivities.isNotEmpty()) -> {
                    LibraryRecordingGroupList(
                        groups = state.recordingGroups,
                        onRecordingSelected = onRecordingOpenRequested,
                        onRecordingTrackRequested = onRecordingTrackRequested,
                        onRecordingExportRequested = onRecordingExportRequested,
                        onRecordingInfoRequested = onRecordingInfoRequested,
                        onRecordingDeleteRequested = onRecordingDeleteRequested,
                        cloudOnlyActivities = state.cloudOnlyActivities,
                        onCloudActivityOpenRequested = onCloudActivityOpenRequested,
                        onCloudActivityRestoreRequested = onCloudActivityRestoreRequested,
                        restoringActivityIds = state.restoringActivityIds,
                        openingActivityIds = state.openingActivityIds,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 16.dp),
                    )
                }

                state.selectedTab == LibraryTab.Canvases &&
                        (visibleCanvasGroups.isNotEmpty() || visibleCloudOnlyPlans.isNotEmpty()) -> {
                    LibraryCanvasGroupList(
                        groups = visibleCanvasGroups,
                        cloudOnlyPlans = visibleCloudOnlyPlans,
                        currentUserId = state.currentUserId,
                        onCloudPlanOpenRequested = onCloudPlanOpenRequested,
                        onCloudPlanRestoreRequested = onCloudPlanRestoreRequested,
                        restoringPlanIds = state.restoringPlanIds,
                        openingPlanIds = state.openingPlanIds,
                        onCanvasSelected = onCanvasOpenRequested,
                        onCanvasExportRequested = onCanvasExportRequested,
                        onCanvasCopyRequested = onCanvasCopyRequested,
                        onCanvasInfoRequested = onCanvasInfoRequested,
                        onCanvasDeleteRequested = onCanvasDeleteRequested,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 16.dp),
                    )
                }

                else -> {
                    LibraryEmptyState(
                        message = if (state.selectedTab == LibraryTab.Canvases &&
                            planOwnershipFilter != PlanOwnershipFilter.ALL
                        ) {
                            if (planOwnershipFilter == PlanOwnershipFilter.SHARED) {
                                "No shared plans yet."
                            } else {
                                "No plans owned by you yet."
                            }
                        } else state.emptyMessage,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }
    }
}

@Composable
private fun LibraryEmptyState(
    message: String,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag(LIBRARY_EMPTY_STATE_TEST_TAG),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        item {
            Text(
                text = message,
                modifier = Modifier.padding(horizontal = 32.dp),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    }
}
