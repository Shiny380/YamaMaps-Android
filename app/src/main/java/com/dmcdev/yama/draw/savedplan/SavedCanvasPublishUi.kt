package com.dmcdev.yama.draw.savedplan

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.dmcdev.yama.draw.SavedCanvas
import com.dmcdev.yama.draw.SavedCanvasPublishState
import com.dmcdev.yama.draw.cloud.CanvasPublishController
import com.dmcdev.yama.draw.cloud.GeoJsonPublishMetadataPatchRequest
import com.dmcdev.yama.draw.cloud.GeoJsonPublishUpsertRequest
import com.dmcdev.yama.draw.cloud.GeoJsonPublishedVisibility
import com.dmcdev.yama.ui.EntityInfoSectionDivider
import com.dmcdev.yama.utils.formatDocumentSize
import kotlinx.coroutines.launch

private enum class PublishAction {
    LOAD,
    PUBLISH,
    APPLY_METADATA,
    REBUILD,
    UNPUBLISH,
}

private enum class PublishSectionState {
    UNAVAILABLE,
    LOADING,
    READY,
    ERROR,
}

private const val DEFAULT_PUBLISH_LOAD_ERROR = "Couldn't load publish status right now."
private const val DEFAULT_PUBLISH_UPDATE_ERROR = "Couldn't update published metadata right now."
private const val DEFAULT_PUBLISH_REBUILD_ERROR =
    "Couldn't republish the new version right now."
private const val DEFAULT_PUBLISH_UNPUBLISH_ERROR = "Couldn't unpublish this plan right now."
private const val DEFAULT_PUBLISH_CREATE_ERROR = "Couldn't publish this plan right now."

@Composable
fun LibraryCanvasPublishSection(
    canvas: SavedCanvas,
    publishController: CanvasPublishController?,
    onCanvasUpdated: (SavedCanvas) -> Unit,
) {
    val coroutineScope = rememberCoroutineScope()
    val canManagePublish = canvas.syncEnabled ||
            canvas.cloud.canRestoreDeletedCloudDocument ||
            canvas.publish.isPublished
    val shouldAutoRefreshPublishState = shouldAutoRefreshPublishState(canvas)
    var sectionState by remember(canvas.id, publishController) {
        mutableStateOf(
            when {
                publishController == null -> PublishSectionState.UNAVAILABLE
                !canManagePublish -> PublishSectionState.UNAVAILABLE
                shouldAutoRefreshPublishState -> PublishSectionState.LOADING
                else -> PublishSectionState.READY
            },
        )
    }
    var activeAction by remember(canvas.id) { mutableStateOf<PublishAction?>(null) }
    var errorMessage by remember(canvas.id) { mutableStateOf<String?>(null) }
    var showPublishDialog by remember(canvas.id) { mutableStateOf(false) }

    fun setUnavailable() {
        sectionState = PublishSectionState.UNAVAILABLE
        errorMessage = null
    }

    fun handlePublishSuccess(updatedCanvas: SavedCanvas) {
        onCanvasUpdated(updatedCanvas)
        sectionState = PublishSectionState.READY
    }

    fun handlePublishFailure(error: Throwable, fallbackMessage: String) {
        sectionState = PublishSectionState.ERROR
        errorMessage = error.message ?: fallbackMessage
    }

    fun launchPublishAction(
        action: PublishAction,
        fallbackMessage: String,
        onSuccess: (SavedCanvas) -> Unit = ::handlePublishSuccess,
        operation: suspend (CanvasPublishController) -> SavedCanvas,
    ) {
        val controller = publishController ?: return
        coroutineScope.launch {
            activeAction = action
            if (action == PublishAction.LOAD) {
                sectionState = PublishSectionState.LOADING
            }
            errorMessage = null
            runCatching { operation(controller) }
                .onSuccess(onSuccess)
                .onFailure { error -> handlePublishFailure(error, fallbackMessage) }
            activeAction = null
        }
    }

    LaunchedEffect(
        canvas.id,
        canvas.syncEnabled,
        canvas.cloud.cloudDocumentId,
        canvas.cloud.restorableCloudDocumentId,
        canvas.publish.publishedDocumentId,
        canvas.publish.publishedSlug,
        publishController,
    ) {
        when {
            publishController == null -> setUnavailable()
            !canManagePublish -> setUnavailable()
            !shouldAutoRefreshPublishState -> {
                sectionState = PublishSectionState.READY
                errorMessage = null
            }

            else -> launchPublishAction(
                action = PublishAction.LOAD,
                fallbackMessage = DEFAULT_PUBLISH_LOAD_ERROR,
            ) { controller ->
                controller.refreshPublishState(canvas)
            }
        }
    }

    val publishState = canvas.publish
    val publishMetadataKey = remember(publishState) {
        listOf(
            publishState.publishedTitle.orEmpty(),
            publishState.publishedDescription.orEmpty(),
            publishState.publishedVisibility.orEmpty(),
            publishState.publishedUpdatedAt.orEmpty(),
            publishState.publishedSourceVersion?.toString().orEmpty(),
            publishState.publishedModerationStatus.orEmpty(),
        ).joinToString("|")
    }
    var isEditingPublishedMetadata by rememberSaveable(publishMetadataKey) { mutableStateOf(false) }
    val sectionMessage = buildPublishSectionMessage(
        sectionState = sectionState,
        canvas = canvas,
        errorMessage = errorMessage,
    )

    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        EntityInfoSectionDivider()
        sectionMessage?.let { message ->
            PublishSectionStatus(
                message = message,
                isLoading = activeAction == PublishAction.LOAD,
            )
        }
        when {
            sectionState == PublishSectionState.UNAVAILABLE -> Unit
            sectionState == PublishSectionState.ERROR -> {
                PublishActionButton(
                    label = "Retry publish status",
                    enabled = activeAction == null && publishController != null,
                    onClick = {
                        launchPublishAction(
                            action = PublishAction.LOAD,
                            fallbackMessage = DEFAULT_PUBLISH_LOAD_ERROR,
                        ) { controller ->
                            controller.refreshPublishState(canvas)
                        }
                    },
                )
            }

            !publishState.isPublished -> {
                PublishActionButton(
                    label = "Publish",
                    enabled = activeAction == null,
                    onClick = { showPublishDialog = true },
                )
            }

            else -> {
                EditablePublishMetadataSection(
                    publishState = publishState,
                    localCloudVersion = canvas.cloud.cloudVersion,
                    actionsEnabled = activeAction == null,
                    isEditing = isEditingPublishedMetadata,
                    onApplyMetadata = { patchRequest ->
                        launchPublishAction(
                            action = PublishAction.APPLY_METADATA,
                            fallbackMessage = DEFAULT_PUBLISH_UPDATE_ERROR,
                        ) { controller ->
                            controller.patchPublishMetadata(canvas, patchRequest)
                        }
                    },
                    onEditingChange = { isEditingPublishedMetadata = it },
                )
                PublishActionButton(
                    label = "Republish new version",
                    enabled = activeAction == null && canRebuildPublishedSnapshot(canvas),
                    onClick = {
                        launchPublishAction(
                            action = PublishAction.REBUILD,
                            fallbackMessage = DEFAULT_PUBLISH_REBUILD_ERROR,
                        ) { controller ->
                            controller.rebuildPublishedSnapshot(canvas)
                        }
                    },
                )
                PublishActionButton(
                    label = "Unpublish",
                    enabled = activeAction == null,
                    destructive = true,
                    onClick = {
                        launchPublishAction(
                            action = PublishAction.UNPUBLISH,
                            fallbackMessage = DEFAULT_PUBLISH_UNPUBLISH_ERROR,
                        ) { controller ->
                            controller.unpublishDocument(canvas)
                        }
                    },
                )
            }
        }
        activeAction
            ?.takeIf { it != PublishAction.LOAD }
            ?.let { action ->
                Text(
                    text = actionProgressMessage(action),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
    }

    if (showPublishDialog) {
        InitialPublishDialog(
            initialTitle = canvas.name,
            initialDescription = canvas.notes,
            enabled = activeAction == null,
            onDismiss = { showPublishDialog = false },
            onConfirm = { title, description, visibility ->
                launchPublishAction(
                    action = PublishAction.PUBLISH,
                    fallbackMessage = DEFAULT_PUBLISH_CREATE_ERROR,
                    onSuccess = { updatedCanvas ->
                        handlePublishSuccess(updatedCanvas)
                        showPublishDialog = false
                    },
                ) { controller ->
                    controller.publishDocument(
                        savedCanvas = canvas,
                        request = GeoJsonPublishUpsertRequest(
                            title = title,
                            description = description,
                            visibility = visibility,
                        ),
                    )
                }
            },
        )
    }
}

@Composable
private fun PublishSectionStatus(
    message: String,
    isLoading: Boolean,
) {
    if (isLoading) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CircularProgressIndicator(strokeWidth = 2.dp)
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    } else {
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

internal fun shouldAutoRefreshPublishState(canvas: SavedCanvas): Boolean =
    canvas.publish.isPublished || canvas.cloud.canRestoreDeletedCloudDocument

private fun buildPublishSectionMessage(
    sectionState: PublishSectionState,
    canvas: SavedCanvas,
    errorMessage: String?,
): String? = when (sectionState) {
    PublishSectionState.UNAVAILABLE -> "Enable private sync before publishing this plan."
    PublishSectionState.LOADING -> "Loading publish status..."
    PublishSectionState.READY -> when {
        !canvas.publish.isPublished -> null
        canvas.syncEnabled -> null
        else -> null
    }

    PublishSectionState.ERROR -> errorMessage ?: DEFAULT_PUBLISH_LOAD_ERROR
}

@Composable
private fun EditablePublishMetadataSection(
    publishState: SavedCanvasPublishState,
    localCloudVersion: Int?,
    actionsEnabled: Boolean,
    isEditing: Boolean,
    onApplyMetadata: (GeoJsonPublishMetadataPatchRequest) -> Unit,
    onEditingChange: (Boolean) -> Unit,
) {
    val metadataKey = remember(publishState) {
        listOf(
            publishState.publishedTitle.orEmpty(),
            publishState.publishedDescription.orEmpty(),
            publishState.publishedVisibility.orEmpty(),
            publishState.publishedUpdatedAt.orEmpty(),
            publishState.publishedSourceVersion?.toString().orEmpty(),
            publishState.publishedModerationStatus.orEmpty(),
        ).joinToString("|")
    }
    var title by rememberSaveable(metadataKey) {
        mutableStateOf(publishState.publishedTitle.orEmpty())
    }
    var description by rememberSaveable(metadataKey) {
        mutableStateOf(publishState.publishedDescription.orEmpty())
    }
    var visibility by rememberSaveable(metadataKey) {
        mutableStateOf(publishState.publishedVisibility.toPublishVisibilityOrDefault())
    }
    val trimmedTitle = title.trim()
    val metadataChanged = trimmedTitle != publishState.publishedTitle.orEmpty() ||
            description != publishState.publishedDescription.orEmpty() ||
            visibility.wireValue != publishState.publishedVisibility.orEmpty()
    val canApplyMetadata =
        isEditing && actionsEnabled && metadataChanged && trimmedTitle.isNotEmpty()
    var titleFieldValue by remember {
        mutableStateOf(TextFieldValue(title, selection = TextRange(title.length)))
    }
    LaunchedEffect(title) {
        if (titleFieldValue.text != title) {
            titleFieldValue = TextFieldValue(title, selection = TextRange(title.length))
        }
    }
    val titleFocusRequester = remember { FocusRequester() }
    LaunchedEffect(isEditing) {
        if (isEditing) {
            titleFieldValue =
                titleFieldValue.copy(selection = TextRange(titleFieldValue.text.length))
            titleFocusRequester.requestFocus()
        }
    }

    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        PublishedSectionHeader(
            isEditing = isEditing,
            canApply = canApplyMetadata,
            actionsEnabled = actionsEnabled,
            onApply = {
                onApplyMetadata(
                    GeoJsonPublishMetadataPatchRequest(
                        title = trimmedTitle,
                        description = description,
                        visibility = visibility,
                    ),
                )
            },
            onToggleEditing = { onEditingChange(!isEditing) },
        )
        if (isEditing) {
            OutlinedTextField(
                value = titleFieldValue,
                onValueChange = { value ->
                    titleFieldValue = value
                    title = value.text
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(titleFocusRequester),
                enabled = actionsEnabled,
                singleLine = true,
                label = { Text("Published title") },
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Sentences,
                ),
            )
            OutlinedTextField(
                value = description,
                onValueChange = { description = it },
                modifier = Modifier.fillMaxWidth(),
                enabled = actionsEnabled,
                minLines = 3,
                label = { Text("Published description") },
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Sentences,
                ),
            )
        } else {
            PublishSummaryDisplay(
                label = "Title",
                value = publishState.publishedTitle,
                emptyLabel = "No title",
            )
            PublishSummaryDisplay(
                label = "Description",
                value = publishState.publishedDescription,
                emptyLabel = "No description",
            )
        }
        PublishModerationVisibilityRow(
            moderation = publishState.publishedModerationStatus,
            visibilityValue = publishState.publishedVisibility,
            selectedVisibility = visibility,
            isEditing = isEditing,
            actionsEnabled = actionsEnabled,
            onVisibilitySelected = { visibility = it },
        )
        buildPublishedVersionSummary(
            sourceVersion = publishState.publishedSourceVersion,
            localCloudVersion = localCloudVersion,
        )?.let { summary ->
            PublishSummaryLine(
                label = "Snapshot",
                value = summary,
            )
        }
        PublishSummaryLine(
            label = "Size",
            value = formatDocumentSize(publishState.publishedSizeBytes),
        )
        PublishSummaryLine(
            label = "Updated",
            value = publishState.publishedUpdatedAt?.toDialogDateTime(),
        )
    }
}

@Composable
private fun InitialPublishDialog(
    initialTitle: String,
    initialDescription: String,
    enabled: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (title: String, description: String, visibility: GeoJsonPublishedVisibility) -> Unit,
) {
    var title by rememberSaveable { mutableStateOf(initialTitle) }
    var description by rememberSaveable { mutableStateOf(initialDescription) }
    var visibility by rememberSaveable {
        mutableStateOf(GeoJsonPublishedVisibility.PUBLIC)
    }
    val trimmedTitle = title.trim()
    val canConfirm = enabled && trimmedTitle.isNotEmpty()
    var titleFieldValue by remember {
        mutableStateOf(TextFieldValue(title, selection = TextRange(title.length)))
    }
    val titleFocusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        titleFieldValue = titleFieldValue.copy(selection = TextRange(titleFieldValue.text.length))
        titleFocusRequester.requestFocus()
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Publish plan") },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                OutlinedTextField(
                    value = titleFieldValue,
                    onValueChange = { value ->
                        titleFieldValue = value
                        title = value.text
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(titleFocusRequester),
                    enabled = enabled,
                    singleLine = true,
                    label = { Text("Title") },
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Sentences,
                    ),
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    modifier = Modifier.fillMaxWidth(),
                    enabled = enabled,
                    minLines = 3,
                    label = { Text("Description") },
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Sentences,
                    ),
                )
                Text(
                    text = "Visibility",
                    style = MaterialTheme.typography.labelLarge,
                )
                PublishVisibilitySelector(
                    selectedVisibility = visibility,
                    enabled = enabled,
                    onVisibilitySelected = { visibility = it },
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(trimmedTitle, description, visibility) },
                enabled = canConfirm,
            ) {
                Text("Publish")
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
private fun PublishVisibilitySelector(
    selectedVisibility: GeoJsonPublishedVisibility,
    enabled: Boolean,
    onVisibilitySelected: (GeoJsonPublishedVisibility) -> Unit,
) {
    Column(
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        GeoJsonPublishedVisibility.entries.forEach { visibility ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(enabled = enabled) { onVisibilitySelected(visibility) },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RadioButton(
                    selected = selectedVisibility == visibility,
                    onClick = if (enabled) {
                        { onVisibilitySelected(visibility) }
                    } else {
                        null
                    },
                )
                Column {
                    Text(visibility.label)
                    Text(
                        text = visibility.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun PublishActionButton(
    label: String,
    enabled: Boolean,
    destructive: Boolean = false,
    onClick: () -> Unit,
) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.fillMaxWidth(),
        colors = if (destructive) {
            ButtonDefaults.outlinedButtonColors(
                containerColor = MaterialTheme.colorScheme.errorContainer,
                contentColor = MaterialTheme.colorScheme.onErrorContainer,
                disabledContainerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.4f),
                disabledContentColor = MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.6f),
            )
        } else {
            ButtonDefaults.outlinedButtonColors()
        },
    ) {
        Text(label)
    }
}

@Composable
private fun PublishSummaryLine(
    label: String,
    value: String?,
    modifier: Modifier = Modifier,
) {
    value?.takeIf(String::isNotBlank)?.let { resolvedValue ->
        Column(
            modifier = modifier,
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
            )
            Text(
                text = resolvedValue,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun PublishSummaryDisplay(
    label: String,
    value: String?,
    emptyLabel: String,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
        )
        Text(
            text = value?.takeIf(String::isNotBlank) ?: emptyLabel,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun PublishedSectionHeader(
    isEditing: Boolean,
    canApply: Boolean,
    actionsEnabled: Boolean,
    onApply: () -> Unit,
    onToggleEditing: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "Published copy",
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.titleMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (isEditing) {
                TextButton(
                    onClick = onApply,
                    enabled = canApply,
                ) {
                    Text("Apply")
                }
            }
            IconButton(
                onClick = onToggleEditing,
                enabled = actionsEnabled,
            ) {
                Icon(
                    imageVector = Icons.Default.Edit,
                    contentDescription = if (isEditing) {
                        "Stop editing published metadata"
                    } else {
                        "Edit published metadata"
                    },
                )
            }
        }
    }
}

@Composable
private fun PublishModerationVisibilityRow(
    moderation: String?,
    visibilityValue: String?,
    selectedVisibility: GeoJsonPublishedVisibility,
    isEditing: Boolean,
    actionsEnabled: Boolean,
    onVisibilitySelected: (GeoJsonPublishedVisibility) -> Unit,
) {
    if (moderation.isNullOrBlank() && visibilityValue.isNullOrBlank() && !isEditing) return

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        PublishSummaryDisplay(
            label = "Moderation",
            value = moderation,
            emptyLabel = "Unknown",
            modifier = Modifier.weight(1f),
        )
        if (isEditing) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = "Visibility",
                    style = MaterialTheme.typography.labelMedium,
                )
                PublishVisibilitySelector(
                    selectedVisibility = selectedVisibility,
                    enabled = actionsEnabled,
                    onVisibilitySelected = onVisibilitySelected,
                )
            }
        } else {
            PublishSummaryDisplay(
                label = "Visibility",
                value = visibilityValue,
                emptyLabel = "Unknown",
                modifier = Modifier.weight(1f),
            )
        }
    }
}

private fun canRebuildPublishedSnapshot(canvas: SavedCanvas): Boolean =
    canvas.publish.publishedSourceVersion != null &&
            canvas.cloud.cloudVersion != null &&
            canvas.publish.publishedSourceVersion != canvas.cloud.cloudVersion

private fun actionProgressMessage(action: PublishAction): String = when (action) {
    PublishAction.LOAD -> "Loading publish status..."
    PublishAction.PUBLISH -> "Publishing this plan..."
    PublishAction.APPLY_METADATA -> "Applying published metadata..."
    PublishAction.REBUILD -> "Republishing new version..."
    PublishAction.UNPUBLISH -> "Removing the published copy..."
}

private fun buildPublishedVersionSummary(
    sourceVersion: Int?,
    localCloudVersion: Int?,
): String? = when {
    sourceVersion != null && localCloudVersion != null ->
        "Published v$sourceVersion • local v$localCloudVersion"

    sourceVersion != null -> "Published v$sourceVersion"
    else -> null
}

private fun String?.toDialogDateTime(): String? = this?.toSavedCanvasDateTime()

private fun String?.toPublishVisibilityOrDefault(): GeoJsonPublishedVisibility = when (this) {
    GeoJsonPublishedVisibility.UNLISTED.wireValue -> GeoJsonPublishedVisibility.UNLISTED
    else -> GeoJsonPublishedVisibility.PUBLIC
}

private val GeoJsonPublishedVisibility.label: String
    get() = when (this) {
        GeoJsonPublishedVisibility.PUBLIC -> "Public"
        GeoJsonPublishedVisibility.UNLISTED -> "Unlisted"
    }

private val GeoJsonPublishedVisibility.description: String
    get() = when (this) {
        GeoJsonPublishedVisibility.PUBLIC -> "Visible in Community."
        GeoJsonPublishedVisibility.UNLISTED -> "Hidden from Community lists."
    }
