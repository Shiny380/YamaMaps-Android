package com.dmcdev.yama.library

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.unit.dp
import com.dmcdev.yama.draw.SavedCanvas
import com.dmcdev.yama.draw.SavedCanvasPublishState
import com.dmcdev.yama.draw.cloud.CanvasPublishController
import com.dmcdev.yama.draw.cloud.GeoJsonPublishMetadataPatchRequest
import com.dmcdev.yama.draw.cloud.GeoJsonPublishUpsertRequest
import com.dmcdev.yama.draw.cloud.GeoJsonPublishedVisibility
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.time.Instant
import java.util.Date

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
    "Couldn't rebuild the published snapshot right now."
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
    var sectionState by remember(canvas.id, canvas.publish, publishController) {
        mutableStateOf(
            when {
                publishController == null -> PublishSectionState.UNAVAILABLE
                canManagePublish -> PublishSectionState.LOADING
                else -> PublishSectionState.UNAVAILABLE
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
        publishController,
    ) {
        when {
            publishController == null -> setUnavailable()
            !canManagePublish -> setUnavailable()
            else -> launchPublishAction(
                action = PublishAction.LOAD,
                fallbackMessage = DEFAULT_PUBLISH_LOAD_ERROR,
            ) { controller ->
                controller.refreshPublishState(canvas)
            }
        }
    }

    val publishState = canvas.publish
    val sectionMessage = buildPublishSectionMessage(
        sectionState = sectionState,
        canvas = canvas,
        errorMessage = errorMessage,
    )

    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        HorizontalDivider()
        Text(
            text = "Published copy",
            style = MaterialTheme.typography.titleMedium,
        )
        PublishSectionStatus(
            message = sectionMessage,
            isLoading = activeAction == PublishAction.LOAD,
        )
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
                    onApplyMetadata = { patchRequest ->
                        launchPublishAction(
                            action = PublishAction.APPLY_METADATA,
                            fallbackMessage = DEFAULT_PUBLISH_UPDATE_ERROR,
                        ) { controller ->
                            controller.patchPublishMetadata(canvas, patchRequest)
                        }
                    },
                )
                PublishActionButton(
                    label = rebuildActionLabel(canvas),
                    enabled = activeAction == null,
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

private fun buildPublishSectionMessage(
    sectionState: PublishSectionState,
    canvas: SavedCanvas,
    errorMessage: String?,
): String = when (sectionState) {
    PublishSectionState.UNAVAILABLE -> "Enable private sync before publishing this plan."
    PublishSectionState.LOADING -> "Loading publish status..."
    PublishSectionState.READY -> when {
        !canvas.publish.isPublished ->
            "This plan is not published yet. Publishing creates a public or unlisted snapshot from the current private plan."

        canvas.syncEnabled ->
            "Published metadata is editable here. Apply updates metadata only, or rebuild the published snapshot from the current private plan."

        else ->
            "Private sync is off, but this published copy can still be managed here while the server keeps it available."
    }

    PublishSectionState.ERROR -> errorMessage ?: DEFAULT_PUBLISH_LOAD_ERROR
}

@Composable
private fun EditablePublishMetadataSection(
    publishState: SavedCanvasPublishState,
    localCloudVersion: Int?,
    actionsEnabled: Boolean,
    onApplyMetadata: (GeoJsonPublishMetadataPatchRequest) -> Unit,
) {
    val metadataKey = remember(publishState) {
        listOf(
            publishState.publishedTitle.orEmpty(),
            publishState.publishedDescription.orEmpty(),
            publishState.publishedVisibility.orEmpty(),
            publishState.publishedSlug.orEmpty(),
            publishState.publishedUpdatedAt.orEmpty(),
            publishState.publishedSourceVersion?.toString().orEmpty(),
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

    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        PublishSummaryLine(
            label = "Slug",
            value = publishState.publishedSlug,
        )
        PublishSummaryLine(
            label = "Moderation",
            value = publishState.publishedModerationStatus,
        )
        PublishSummaryLine(
            label = "Visibility",
            value = publishState.publishedVisibility,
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
            label = "Updated",
            value = publishState.publishedUpdatedAt?.toDialogDateTime(),
        )
        OutlinedTextField(
            value = title,
            onValueChange = { title = it },
            modifier = Modifier.fillMaxWidth(),
            enabled = actionsEnabled,
            singleLine = true,
            label = { Text("Published title") },
        )
        OutlinedTextField(
            value = description,
            onValueChange = { description = it },
            modifier = Modifier.fillMaxWidth(),
            enabled = actionsEnabled,
            minLines = 3,
            label = { Text("Published description") },
        )
        Text(
            text = "Visibility",
            style = MaterialTheme.typography.labelLarge,
        )
        PublishVisibilitySelector(
            selectedVisibility = visibility,
            enabled = actionsEnabled,
            onVisibilitySelected = { visibility = it },
        )
        Text(
            text = "Apply updates metadata only. It does not rebuild the published GeoJSON snapshot.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        PublishActionButton(
            label = "Apply metadata",
            enabled = actionsEnabled && metadataChanged && trimmedTitle.isNotEmpty(),
            onClick = {
                onApplyMetadata(
                    GeoJsonPublishMetadataPatchRequest(
                        title = trimmedTitle,
                        description = description,
                        visibility = visibility,
                    ),
                )
            },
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

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Publish plan") },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    modifier = Modifier.fillMaxWidth(),
                    enabled = enabled,
                    singleLine = true,
                    label = { Text("Title") },
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    modifier = Modifier.fillMaxWidth(),
                    enabled = enabled,
                    minLines = 3,
                    label = { Text("Description") },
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
    onClick: () -> Unit,
) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(label)
    }
}

@Composable
private fun PublishSummaryLine(
    label: String,
    value: String?,
) {
    value?.takeIf(String::isNotBlank)?.let { resolvedValue ->
        Column(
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

private fun rebuildActionLabel(canvas: SavedCanvas): String = if (
    canvas.publish.publishedSourceVersion != null &&
    canvas.cloud.cloudVersion != null &&
    canvas.publish.publishedSourceVersion != canvas.cloud.cloudVersion
) {
    "Republish current snapshot"
} else {
    "Rebuild published snapshot"
}

private fun actionProgressMessage(action: PublishAction): String = when (action) {
    PublishAction.LOAD -> "Loading publish status..."
    PublishAction.PUBLISH -> "Publishing this plan..."
    PublishAction.APPLY_METADATA -> "Applying published metadata..."
    PublishAction.REBUILD -> "Rebuilding the published snapshot..."
    PublishAction.UNPUBLISH -> "Removing the published copy..."
}

private fun buildPublishedVersionSummary(
    sourceVersion: Int?,
    localCloudVersion: Int?,
): String? = when {
    sourceVersion != null && localCloudVersion != null ->
        "Published from cloud v$sourceVersion • local cloud v$localCloudVersion"

    sourceVersion != null -> "Published from cloud v$sourceVersion"
    else -> null
}

private fun String?.toDialogDateTime(): String? = this?.let { value ->
    runCatching {
        DateFormat.getDateTimeInstance().format(Date(Instant.parse(value).toEpochMilli()))
    }.getOrElse { value }
}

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
