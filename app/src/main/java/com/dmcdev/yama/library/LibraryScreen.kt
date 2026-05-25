package com.dmcdev.yama.library

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.dmcdev.yama.ui.TextTabOption
import com.dmcdev.yama.ui.TextTabbedSwitch
import com.dmcdev.yama.ui.resolveSavedEnumEntry

internal enum class LibraryTab(val label: String) {
    Activities("Activities"),
    Canvases("Canvases"),
}

internal fun resolveLibraryTab(savedKey: String?): LibraryTab =
    resolveSavedEnumEntry(savedKey, LibraryTab.Activities)

internal data class LibraryScreenState(
    val selectedTab: LibraryTab,
    val canImport: Boolean,
    val isLoading: Boolean,
    val emptyMessage: String,
    val signedOutMessage: String? = null,
    val recordingGroups: List<LibraryRegionGroup<LibraryRecordingRow>> = emptyList(),
    val canvasGroups: List<LibraryRegionGroup<LibraryCanvasRow>> = emptyList(),
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LibraryScreen(
    state: LibraryScreenState,
    onTabSelected: (LibraryTab) -> Unit,
    onImportClick: () -> Unit,
    onCanvasOpenRequested: (LibraryCanvasRow) -> Unit,
    onCanvasExportRequested: (LibraryCanvasRow) -> Unit,
    onCanvasInfoRequested: (LibraryCanvasRow) -> Unit,
    onCanvasDeleteRequested: (LibraryCanvasRow) -> Unit,
    onRecordingOpenRequested: (LibraryRecordingRow) -> Unit,
    onRecordingTrackRequested: (LibraryRecordingRow) -> Unit,
    onRecordingExportRequested: (LibraryRecordingRow) -> Unit,
    onRecordingInfoRequested: (LibraryRecordingRow) -> Unit,
    onRecordingDeleteRequested: (LibraryRecordingRow) -> Unit,
    modifier: Modifier = Modifier,
) {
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
        when {
            state.signedOutMessage != null -> {
                LibraryEmptyState(
                    message = state.signedOutMessage,
                    modifier = Modifier.weight(1f),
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
                    state.recordingGroups.isNotEmpty() -> {
                LibraryRecordingGroupList(
                    groups = state.recordingGroups,
                    onRecordingSelected = onRecordingOpenRequested,
                    onRecordingTrackRequested = onRecordingTrackRequested,
                    onRecordingExportRequested = onRecordingExportRequested,
                    onRecordingInfoRequested = onRecordingInfoRequested,
                    onRecordingDeleteRequested = onRecordingDeleteRequested,
                    modifier = Modifier.weight(1f),
                )
            }

            state.selectedTab == LibraryTab.Canvases &&
                    state.canvasGroups.isNotEmpty() -> {
                LibraryCanvasGroupList(
                    groups = state.canvasGroups,
                    onCanvasSelected = onCanvasOpenRequested,
                    onCanvasExportRequested = onCanvasExportRequested,
                    onCanvasInfoRequested = onCanvasInfoRequested,
                    onCanvasDeleteRequested = onCanvasDeleteRequested,
                    modifier = Modifier.weight(1f),
                )
            }

            else -> {
                LibraryEmptyState(
                    message = state.emptyMessage,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun LibraryEmptyState(
    message: String,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 32.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}
