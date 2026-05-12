package com.dmcdev.yama.ui

import android.util.TypedValue
import android.view.View
import android.widget.ScrollView
import android.widget.TextView
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView

private val EntityInfoNotesMaxHeight = 180.dp

data class EntityInfoDialogStrings(
    val dialogTitle: String,
    val titleLabel: String,
    val notesLabel: String,
    val emptyTitleLabel: String,
    val emptyNotesLabel: String,
    val requiredTitleMessage: String,
    val editContentDescription: String,
    val stopEditingContentDescription: String,
)

@Composable
fun EntityInfoDialog(
    title: String,
    notes: String,
    confirmLabel: String,
    requireNonBlankTitle: Boolean,
    strings: EntityInfoDialogStrings,
    footerContent: (@Composable () -> Unit)? = null,
    onTitleChange: (String) -> Unit,
    onNotesChange: (String) -> Unit,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    val isEditing = rememberSaveable { mutableStateOf(false) }
    val titleError = requireNonBlankTitle && title.trim().isEmpty()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(text = strings.dialogTitle)
                IconButton(
                    onClick = { isEditing.value = !isEditing.value },
                ) {
                    Icon(
                        imageVector = Icons.Default.Edit,
                        contentDescription = if (isEditing.value) {
                            strings.stopEditingContentDescription
                        } else {
                            strings.editContentDescription
                        },
                    )
                }
            }
        },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (isEditing.value) {
                    OutlinedTextField(
                        value = title,
                        onValueChange = onTitleChange,
                        singleLine = true,
                        label = { Text(strings.titleLabel) },
                        isError = titleError,
                    )
                } else {
                    EntityInfoReadOnlySection(
                        heading = strings.titleLabel,
                        value = entityInfoDisplayValue(
                            value = title,
                            emptyLabel = strings.emptyTitleLabel,
                        ),
                    )
                }
                if (titleError) {
                    Text(
                        text = strings.requiredTitleMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                HorizontalDivider(
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                )
                if (isEditing.value) {
                    OutlinedTextField(
                        value = notes,
                        onValueChange = onNotesChange,
                        modifier = Modifier.heightIn(max = EntityInfoNotesMaxHeight),
                        label = { Text(strings.notesLabel) },
                        minLines = 4,
                        maxLines = 6,
                    )
                } else {
                    EntityInfoReadOnlySection(
                        heading = strings.notesLabel,
                        value = entityInfoDisplayValue(
                            value = notes,
                            emptyLabel = strings.emptyNotesLabel,
                        ),
                        scrollable = true,
                    )
                }
                footerContent?.let { footer ->
                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                    )
                    footer()
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onConfirm,
                enabled = !titleError,
            ) {
                Text(confirmLabel)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        },
    )
}

fun entityInfoDisplayValue(
    value: String,
    emptyLabel: String,
): String = value.trim().ifEmpty { emptyLabel }

@Composable
private fun EntityInfoReadOnlySection(
    heading: String,
    value: String,
    scrollable: Boolean = false,
) {
    Column(
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = heading,
            style = MaterialTheme.typography.titleSmall,
        )
        if (scrollable) {
            NativeScrollableReadOnlyText(
                value = value,
                modifier = Modifier.heightIn(max = EntityInfoNotesMaxHeight),
            )
        } else {
            Text(
                text = value,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun NativeScrollableReadOnlyText(
    value: String,
    modifier: Modifier = Modifier,
) {
    val textColor = MaterialTheme.colorScheme.onSurfaceVariant.toArgb()
    val textSizeSp = MaterialTheme.typography.bodyMedium.fontSize.value

    AndroidView(
        modifier = modifier.fillMaxWidth(),
        factory = { context ->
            ScrollView(context).apply {
                isVerticalScrollBarEnabled = true
                scrollBarStyle = View.SCROLLBARS_INSIDE_INSET
                isScrollbarFadingEnabled = false
                addView(
                    TextView(context).apply {
                        setTextColor(textColor)
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, textSizeSp)
                        setLineSpacing(0f, 1.2f)
                    }
                )
            }
        },
        update = { view ->
            (view.getChildAt(0) as? TextView)?.text = value
        },
    )
}
