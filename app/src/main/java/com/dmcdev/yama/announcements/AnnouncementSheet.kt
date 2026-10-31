package com.dmcdev.yama.announcements

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.mikepenz.markdown.coil3.Coil3ImageTransformerImpl
import com.mikepenz.markdown.m3.Markdown

/** Unread announcements keep their Next/Done acknowledgement action. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AnnouncementSheet(
    coordinator: AnnouncementCoordinator,
    onAcknowledge: () -> Unit,
) {
    val item = coordinator.current ?: return
    AnnouncementDetailSheet(
        item = item,
        onDismiss = coordinator::dismiss,
        primaryLabel = if (coordinator.hasNext) "Next" else "Done",
        onPrimaryAction = onAcknowledge,
        isSaving = coordinator.isAcknowledging,
        errorMessage = coordinator.errorMessage,
    )
}

/** Shared native sheet. History mode closes without reading/acknowledging anything. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AnnouncementDetailSheet(
    item: Announcement,
    onDismiss: () -> Unit,
    primaryLabel: String = "Close",
    onPrimaryAction: () -> Unit = onDismiss,
    isSaving: Boolean = false,
    errorMessage: String? = null,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.weight(1f).padding(top = 6.dp),
                )
                IconButton(onClick = onDismiss, enabled = !isSaving) {
                    Icon(Icons.Default.Close, contentDescription = "Dismiss announcement")
                }
            }
            HorizontalDivider()
            key(item.id) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 480.dp)
                        .verticalScroll(rememberScrollState()),
                ) {
                    Markdown(
                        content = item.bodyMarkdown ?: item.summary,
                        modifier = Modifier.fillMaxWidth(),
                        imageTransformer = Coil3ImageTransformerImpl,
                        error = { modifier -> Text(item.summary, modifier = modifier) },
                    )
                }
            }
            errorMessage?.let { message ->
                Text(message, color = MaterialTheme.colorScheme.error)
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
            ) {
                Button(
                    onClick = onPrimaryAction,
                    enabled = !isSaving,
                ) {
                    Text(primaryLabel)
                }
            }
        }
    }
}
