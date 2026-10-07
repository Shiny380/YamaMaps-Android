package com.dmcdev.yama.draw

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import com.dmcdev.yama.draw.cloud.CanvasPublishController
import com.dmcdev.yama.draw.cloud.GeoJsonPrivateDocumentListItem
import com.dmcdev.yama.draw.cloud.GeoJsonPublishedAuthor
import com.dmcdev.yama.draw.cloud.GeoJsonSharingCloudDataSource
import com.dmcdev.yama.draw.cloud.GeoJsonSharingProFeature
import com.dmcdev.yama.draw.cloud.canCopyOrExport
import com.dmcdev.yama.draw.cloud.canCopyOrExportCloudDocument
import com.dmcdev.yama.draw.cloud.canManageCloudPublication
import com.dmcdev.yama.draw.cloud.isLinkOnlyCloudAccess
import com.dmcdev.yama.draw.cloud.isSharedPlan
import com.dmcdev.yama.draw.cloud.isSharedWith
import com.dmcdev.yama.draw.savedplan.GeoJsonOwnerIdentityRow
import com.dmcdev.yama.draw.savedplan.GeoJsonSharingSection
import com.dmcdev.yama.draw.savedplan.LibraryCanvasPublishSection
import com.dmcdev.yama.draw.savedplan.LibraryCanvasSyncSection
import com.dmcdev.yama.draw.savedplan.PlanOwnershipFilter
import com.dmcdev.yama.draw.savedplan.PlanOwnershipFilterChips
import com.dmcdev.yama.draw.savedplan.SavedCanvasList
import com.dmcdev.yama.draw.savedplan.SharedPlanIndicator
import com.dmcdev.yama.draw.savedplan.buildLibraryCanvasSyncUiState
import com.dmcdev.yama.draw.savedplan.matchesPlanOwnershipFilter
import com.dmcdev.yama.ui.DialogStatItem
import com.dmcdev.yama.ui.DialogStatsGrid
import com.dmcdev.yama.ui.DialogStatsSection
import com.dmcdev.yama.ui.EntityInfoDialog
import com.dmcdev.yama.ui.EntityInfoDialogStrings
import com.dmcdev.yama.ui.EntityInfoSectionDivider
import com.dmcdev.yama.ui.LibrarySyncStatusChip
import com.dmcdev.yama.ui.LibrarySyncStatusChipStyle
import com.dmcdev.yama.ui.PublishedAuthorSummary
import com.dmcdev.yama.ui.entityInfoDisplayValue
import com.dmcdev.yama.ui.publishedAuthorUsername

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CanvasPickerSheet(
    canvases: List<SavedCanvas>,
    currentCanvasId: String?,
    regionName: String?,
    hasWipCanvas: Boolean,
    onDismiss: () -> Unit,
    onNewCanvas: () -> Unit,
    onOpenWipCanvas: () -> Unit,
    onCanvasSelected: (SavedCanvas) -> Unit,
    onCanvasImportRequested: () -> Unit,
    onCanvasExportRequested: (SavedCanvas) -> Unit,
    onCanvasCopyRequested: ((SavedCanvas) -> Unit)? = null,
    onCanvasInfoRequested: (SavedCanvas) -> Unit,
    onCanvasDeleteRequested: (SavedCanvas) -> Unit,
    modifier: Modifier = Modifier,
    cloudOnlyPlans: List<GeoJsonPrivateDocumentListItem> = emptyList(),
    restoringPlanIds: Set<String> = emptySet(),
    onCloudPlanOpenRequested: (GeoJsonPrivateDocumentListItem) -> Unit = {},
    onCloudPlanRestoreRequested: (GeoJsonPrivateDocumentListItem) -> Unit = {},
    currentUserId: String? = null,
) {
    var ownershipFilter by rememberSaveable { mutableStateOf(PlanOwnershipFilter.ALL) }
    val visibleCanvases = canvases.filter { it.matchesPlanOwnershipFilter(ownershipFilter) }
    val visibleCloudPlans = cloudOnlyPlans.filter {
        it.matchesPlanOwnershipFilter(ownershipFilter, currentUserId)
    }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = regionName?.let { "Plans for $it" } ?: "Plans",
                style = MaterialTheme.typography.titleLarge,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
            ) {
                if (hasWipCanvas) {
                    TextButton(onClick = onOpenWipCanvas) {
                        Text("Open current WIP")
                    }
                }
                TextButton(onClick = onCanvasImportRequested) {
                    Text("Import")
                }
                TextButton(onClick = onNewCanvas) {
                    Text("New canvas")
                }
            }
            PlanOwnershipFilterChips(
                selected = ownershipFilter,
                onSelected = { ownershipFilter = it },
            )
            SavedCanvasList(
                canvases = visibleCanvases,
                currentCanvasId = currentCanvasId,
                emptyMessage = when (ownershipFilter) {
                    PlanOwnershipFilter.ALL -> "No saved canvases for this region yet."
                    PlanOwnershipFilter.MINE -> "No plans owned by you in this region."
                    PlanOwnershipFilter.SHARED -> "No shared plans in this region."
                },
                onCanvasSelected = onCanvasSelected,
                onCanvasExportRequested = onCanvasExportRequested,
                onCanvasCopyRequested = onCanvasCopyRequested,
                onCanvasInfoRequested = onCanvasInfoRequested,
                onCanvasDeleteRequested = onCanvasDeleteRequested,
            )
            visibleCloudPlans.forEach { summary ->
                val isRestoring = summary.documentId in restoringPlanIds
                androidx.compose.material3.Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(
                            enabled = !isRestoring,
                            onClick = { onCloudPlanOpenRequested(summary) },
                        ),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(summary.name, style = MaterialTheme.typography.titleMedium)
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                LibrarySyncStatusChip("Cloud", LibrarySyncStatusChipStyle.CLOUD)
                                if (summary.isSharedWith(currentUserId)) {
                                    SharedPlanIndicator(permission = summary.permission)
                                }
                            }
                        }
                        TextButton(
                            enabled = !isRestoring,
                            onClick = { onCloudPlanRestoreRequested(summary) },
                        ) {
                            if (isRestoring) {
                                CircularProgressIndicator(modifier = Modifier.size(20.dp))
                            } else {
                                Text("Restore")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun CanvasSaveDialog(
    canvasName: String,
    onCanvasNameChange: (String) -> Unit,
    onDismiss: () -> Unit,
    onConfirm: (CloudOnlySaveDestination, Boolean) -> Unit,
    saveMode: CanvasSaveMode = CanvasSaveMode.STANDARD,
    canCreateCopy: Boolean = true,
) {
    val trimmedName = canvasName.trim()
    var canvasNameValue by remember {
        mutableStateOf(TextFieldValue(canvasName, selection = TextRange(canvasName.length)))
    }
    var cloudOnlySaveDestination by remember(saveMode) {
        mutableStateOf(
            saveMode.resolveDestination(CloudOnlySaveDestination.UPDATE_CLOUD_PLAN),
        )
    }
    var syncLocalCopy by remember { mutableStateOf(false) }
    LaunchedEffect(canvasName) {
        if (canvasNameValue.text != canvasName) {
            canvasNameValue = TextFieldValue(canvasName, selection = TextRange(canvasName.length))
        }
    }
    val nameFocusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        nameFocusRequester.requestFocus()
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Save canvas") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = canvasNameValue,
                    onValueChange = { value ->
                        canvasNameValue = value
                        onCanvasNameChange(value.text)
                    },
                    modifier = Modifier.focusRequester(nameFocusRequester),
                    singleLine = true,
                    label = { Text("Canvas name") },
                    supportingText = {
                        Text(
                            when {
                                saveMode.requiresCopy && !canCreateCopy ->
                                    "Copying/exporting is restricted for this shared plan."

                                !canCreateCopy ->
                                    "A name is required. This updates the shared plan; creating a copy is restricted."

                                saveMode.requiresCopy ->
                                    "A name is required. Saving creates a separate copy of this shared plan."

                                saveMode.showsCloudOptions &&
                                        cloudOnlySaveDestination ==
                                        CloudOnlySaveDestination.UPDATE_CLOUD_PLAN ->
                                    "A name is required. This updates the cloud plan, including its name."

                                else ->
                                    "A name is required."
                            },
                        )
                    },
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Sentences,
                    ),
                )
                if (saveMode.showsCloudOptions) {
                    Text("Save destination", style = MaterialTheme.typography.titleSmall)
                    if (!saveMode.requiresCopy) {
                        CanvasSaveDestinationRow(
                            selected = cloudOnlySaveDestination ==
                                    CloudOnlySaveDestination.UPDATE_CLOUD_PLAN,
                            label = "Update cloud plan",
                            description = "Apply these changes to original cloud plan.",
                            onClick = {
                                cloudOnlySaveDestination =
                                    CloudOnlySaveDestination.UPDATE_CLOUD_PLAN
                                syncLocalCopy = false
                            },
                        )
                    }
                    CanvasSaveDestinationRow(
                        selected = cloudOnlySaveDestination ==
                                CloudOnlySaveDestination.CREATE_LOCAL_COPY,
                        label = "Create local copy",
                        description = "Keep these changes as separate plan on device.",
                        enabled = canCreateCopy,
                        onClick = {
                            cloudOnlySaveDestination =
                                CloudOnlySaveDestination.CREATE_LOCAL_COPY
                        },
                    )
                    if (canCreateCopy &&
                        cloudOnlySaveDestination == CloudOnlySaveDestination.CREATE_LOCAL_COPY
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 24.dp)
                                .clickable { syncLocalCopy = !syncLocalCopy },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(
                                checked = syncLocalCopy,
                                onCheckedChange = { syncLocalCopy = it },
                            )
                            Column {
                                Text("Enable cloud sync")
                                Text(
                                    "Create separate cloud plan after saving.",
                                    style = MaterialTheme.typography.bodySmall,
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    onConfirm(
                        cloudOnlySaveDestination,
                        saveMode.showsCloudOptions && syncLocalCopy,
                    )
                },
                enabled = trimmedName.isNotEmpty() &&
                        !(saveMode.requiresCopy && !canCreateCopy),
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        },
    )
}

@Composable
fun CanvasCopyDialog(
    sourceName: String,
    onDismiss: () -> Unit,
    onConfirm: (name: String, enableSync: Boolean) -> Unit,
) {
    val initialName = remember(sourceName) { defaultCanvasCopyName(sourceName) }
    var nameValue by remember(sourceName) {
        mutableStateOf(
            TextFieldValue(
                initialName,
                selection = TextRange(0, initialName.length),
            ),
        )
    }
    var enableSync by remember { mutableStateOf(false) }
    val nameFocusRequester = remember { FocusRequester() }

    LaunchedEffect(sourceName) {
        nameFocusRequester.requestFocus()
        nameValue = TextFieldValue(
            initialName,
            selection = TextRange(0, initialName.length),
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Create Copy") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = nameValue,
                    onValueChange = { nameValue = it },
                    modifier = Modifier.focusRequester(nameFocusRequester),
                    singleLine = true,
                    label = { Text("Plan name") },
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Sentences,
                    ),
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { enableSync = !enableSync },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(
                        checked = enableSync,
                        onCheckedChange = { enableSync = it },
                    )
                    Column {
                        Text("Enable Sync")
                        Text(
                            "Create a separate cloud plan after creation.",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = nameValue.text.trim().isNotEmpty(),
                onClick = { onConfirm(nameValue.text.trim(), enableSync) },
            ) {
                Text("Create Copy")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        },
    )
}

@Composable
private fun CanvasSaveDestinationRow(
    selected: Boolean,
    label: String,
    description: String,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val primaryColor = MaterialTheme.colorScheme.onSurface.copy(
        alpha = if (enabled) 1f else 0.38f,
    )
    val secondaryColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(
        alpha = if (enabled) 1f else 0.38f,
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled, onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, enabled = enabled, onClick = null)
        Column {
            Text(label, color = primaryColor)
            Text(
                description,
                style = MaterialTheme.typography.bodySmall,
                color = secondaryColor,
            )
        }
    }
}

@Composable
fun CanvasExportDialog(
    exportScope: ExportScope,
    availableScopes: List<ExportScope>,
    hasSelectedDrawing: Boolean,
    showFormatOptions: Boolean,
    hasActiveStroke: Boolean,
    exportFormat: DrawingExportFormat,
    exportFileName: String,
    onExportScopeChange: (ExportScope) -> Unit,
    onExportFormatChange: (DrawingExportFormat) -> Unit,
    onExportFileNameChange: (String) -> Unit,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    val trimmedFileName = exportFileName.trim()
    var exportFileNameValue by remember {
        mutableStateOf(TextFieldValue(exportFileName, selection = TextRange(exportFileName.length)))
    }
    LaunchedEffect(exportFileName) {
        if (exportFileNameValue.text != exportFileName) {
            exportFileNameValue =
                TextFieldValue(exportFileName, selection = TextRange(exportFileName.length))
        }
    }
    val fileNameFocusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        fileNameFocusRequester.requestFocus()
    }
    val canConfirm = trimmedFileName.isNotEmpty() &&
            exportScope in availableScopes &&
            !hasActiveStroke &&
            (exportScope != ExportScope.SelectedDrawing || hasSelectedDrawing)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Export drawing") },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = "Choose what to export and confirm the file name before picking a destination.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                availableScopes.forEach { scope ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onExportScopeChange(scope) },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(
                            selected = exportScope == scope,
                            onClick = { onExportScopeChange(scope) },
                        )
                        Text(text = scope.label)
                    }
                }
                if (showFormatOptions) {
                    DrawingExportFormat.entries.forEach { format ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onExportFormatChange(format) },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(
                                selected = exportFormat == format,
                                onClick = { onExportFormatChange(format) },
                            )
                            Text(text = format.label)
                        }
                    }
                }
                OutlinedTextField(
                    value = exportFileNameValue,
                    onValueChange = { value ->
                        exportFileNameValue = value
                        onExportFileNameChange(value.text)
                    },
                    modifier = Modifier.focusRequester(fileNameFocusRequester),
                    singleLine = true,
                    label = { Text("File name") },
                    supportingText = {
                        Text("The Android document picker will open after you tap Save.")
                    },
                )
                if (exportScope == ExportScope.SelectedDrawing && !hasSelectedDrawing) {
                    Text(
                        text = "Select a drawing first, or switch to Entire canvas.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                if (hasActiveStroke) {
                    Text(
                        text = "Finish or cancel the active stroke before exporting committed drawings.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onConfirm,
                enabled = canConfirm,
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        },
    )
}

@Composable
internal fun CanvasInfoDialog(
    title: String,
    notes: String,
    confirmLabel: String,
    requireNonBlankTitle: Boolean,
    stats: CanvasDrawingStats,
    savedCanvas: SavedCanvas? = null,
    isSyncActionRunning: Boolean = false,
    publishController: CanvasPublishController? = null,
    onSavedCanvasUpdated: ((SavedCanvas) -> Unit)? = null,
    onRestoreCloudOnlyPlan: (() -> Unit)? = null,
    onSaveCommunityPlan: (() -> Unit)? = null,
    onCreateSavedPlanCopy: (() -> Unit)? = null,
    onSaveSharedPlanCopy: (() -> Unit)? = null,
    cloudOnlyPlan: GeoJsonPrivateDocumentListItem? = null,
    currentUserId: String? = null,
    sharingDataSource: GeoJsonSharingCloudDataSource? = null,
    currentUserHasActivePro: Boolean = false,
    onSharingProFeatureRequired: (GeoJsonSharingProFeature) -> Unit = {},
    onLeftSharedPlan: () -> Unit = {},
    onEnableSyncRequested: (() -> Unit)? = null,
    onDisableSyncRequested: (() -> Unit)? = null,
    onRetrySyncRequested: (() -> Unit)? = null,
    onResolveSyncRequested: (() -> Unit)? = null,
    canEdit: Boolean = true,
    onTitleChange: (String) -> Unit,
    onNotesChange: (String) -> Unit,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
    publishedAuthor: GeoJsonPublishedAuthor? = null,
    avatarUrlForPath: (String?) -> String? = { null },
) {
    EntityInfoDialog(
        title = title,
        notes = notes,
        confirmLabel = confirmLabel,
        requireNonBlankTitle = requireNonBlankTitle,
        strings = EntityInfoDialogStrings(
            dialogTitle = "Canvas info",
            titleLabel = "Title",
            notesLabel = "Notes",
            emptyTitleLabel = "No title",
            emptyNotesLabel = "No notes",
            requiredTitleMessage = "Title is required for saved canvases.",
            editContentDescription = "Edit canvas info",
            stopEditingContentDescription = "Stop editing canvas info",
        ),
        canEdit = canEdit,
        exitEditModeAfterConfirm = true,
        topContent = if (onSaveCommunityPlan != null) {
            {
                PublishedAuthorSummary(
                    displayName = publishedAuthor?.displayName,
                    username = publishedAuthor?.username,
                    avatarModel = avatarUrlForPath(publishedAuthor?.avatarPath),
                    secondaryText = publishedAuthorUsername(publishedAuthor?.username),
                    avatarSize = 44.dp,
                    profileUserId = publishedAuthor?.userId,
                )
                EntityInfoSectionDivider()
            }
        } else {
            null
        },
        footerContent = {
            DialogStatsSection(title = "Stats") {
                DialogStatsGrid(
                    items = buildList {
                        addAll(
                            stats.typeCounts.map { typeCount ->
                                DialogStatItem(
                                    label = typeCount.type.label,
                                    value = typeCount.count.toString(),
                                )
                            },
                        )
                        add(
                            DialogStatItem(
                                label = "Total drawings",
                                value = stats.totalDrawings.toString(),
                            ),
                        )
                    },
                    columns = 3,
                )
            }
            if (savedCanvas == null && onRestoreCloudOnlyPlan != null) {
                EntityInfoSectionDivider()
                TextButton(onClick = onRestoreCloudOnlyPlan) {
                    Text("Restore plan")
                }
            }
            if (savedCanvas != null && onCreateSavedPlanCopy != null) {
                EntityInfoSectionDivider()
                TextButton(
                    enabled = savedCanvas.canCopyOrExportCloudDocument(),
                    onClick = onCreateSavedPlanCopy,
                ) {
                    Text("Create Copy")
                }
            }
            if (savedCanvas == null &&
                onSaveSharedPlanCopy != null &&
                cloudOnlyPlan?.isSharedWith(currentUserId) == true
            ) {
                TextButton(
                    enabled = cloudOnlyPlan.canCopyOrExport(),
                    onClick = onSaveSharedPlanCopy,
                ) {
                    Text("Save a copy")
                }
            }
            if (savedCanvas == null && onSaveCommunityPlan != null) {
                EntityInfoSectionDivider()
                TextButton(onClick = onSaveCommunityPlan) {
                    Text("Save plan")
                }
            }
            savedCanvas?.let { persistedCanvas ->
                EntityInfoSectionDivider()
                LibraryCanvasSyncSection(
                    canvas = persistedCanvas,
                    sync = buildLibraryCanvasSyncUiState(persistedCanvas),
                    isActionRunning = isSyncActionRunning,
                    onEnableSyncRequested = onEnableSyncRequested,
                    onDisableSyncRequested = onDisableSyncRequested,
                    onRetrySyncRequested = onRetrySyncRequested,
                    onResolveSyncRequested = onResolveSyncRequested,
                )
                val sharingDocumentId = persistedCanvas.cloud.cloudDocumentId
                if (sharingDocumentId != null && currentUserId != null && sharingDataSource != null) {
                    EntityInfoSectionDivider()
                    if (persistedCanvas.isLinkOnlyCloudAccess()) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("Sharing", style = MaterialTheme.typography.titleMedium)
                            persistedCanvas.cloud.owner?.let { owner ->
                                GeoJsonOwnerIdentityRow(
                                    owner = owner,
                                    avatarUrlForPath = avatarUrlForPath,
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text("Access", style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    "Shared via link",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text("Permission", style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    persistedCanvas.cloud.permission.label,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    } else {
                        GeoJsonSharingSection(
                            documentId = sharingDocumentId,
                            currentUserId = currentUserId,
                            dataSource = sharingDataSource,
                            avatarUrlForPath = avatarUrlForPath,
                            currentUserHasActivePro = currentUserHasActivePro,
                            onProFeatureRequired = onSharingProFeatureRequired,
                            onLeftPlan = onLeftSharedPlan,
                        )
                    }
                }
                if (persistedCanvas.canManageCloudPublication()) {
                    publishController?.let { controller ->
                        onSavedCanvasUpdated?.let { updateCallback ->
                            LibraryCanvasPublishSection(
                                canvas = persistedCanvas,
                                publishController = controller,
                                onCanvasUpdated = updateCallback,
                            )
                        }
                    }
                }
            }
            val transientSharingDocumentId =
                if (savedCanvas == null) cloudOnlyPlan?.documentId else null
            if (transientSharingDocumentId != null && currentUserId != null && sharingDataSource != null) {
                EntityInfoSectionDivider()
                GeoJsonSharingSection(
                    documentId = transientSharingDocumentId,
                    currentUserId = currentUserId,
                    dataSource = sharingDataSource,
                    avatarUrlForPath = avatarUrlForPath,
                    currentUserHasActivePro = currentUserHasActivePro,
                    onProFeatureRequired = onSharingProFeatureRequired,
                    onLeftPlan = onLeftSharedPlan,
                )
            }
        },
        onTitleChange = onTitleChange,
        onNotesChange = onNotesChange,
        onDismiss = onDismiss,
        onConfirm = onConfirm,
    )
}

internal fun canvasInfoDisplayValue(
    value: String,
    emptyLabel: String,
): String = entityInfoDisplayValue(value, emptyLabel)
