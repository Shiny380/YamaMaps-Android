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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView

private val EntityInfoNotesMaxHeight = 180.dp
private val EntityInfoSheetHorizontalPadding = 16.dp
private val EntityInfoSheetVerticalPadding = 8.dp
private val EntityInfoSectionDividerVerticalPadding = 8.dp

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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EntityInfoSheet(
    title: String,
    notes: String,
    confirmLabel: String,
    requireNonBlankTitle: Boolean,
    strings: EntityInfoDialogStrings,
    canEdit: Boolean = true,
    initiallyEditing: Boolean = false,
    focusTitleWhenEditing: Boolean = false,
    exitEditModeAfterConfirm: Boolean = false,
    footerContent: (@Composable () -> Unit)? = null,
    onTitleChange: (String) -> Unit,
    onNotesChange: (String) -> Unit,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
    topContent: (@Composable () -> Unit)? = null,
) {
    val isEditing = rememberSaveable { mutableStateOf(initiallyEditing) }
    val titleFocusRequester = remember { FocusRequester() }
    val titleValue =
        remember { mutableStateOf(TextFieldValue(title, selection = TextRange(title.length))) }
    LaunchedEffect(title) {
        if (titleValue.value.text != title) {
            titleValue.value = TextFieldValue(title, selection = TextRange(title.length))
        }
    }
    val titleError = requireNonBlankTitle && title.trim().isEmpty()
    LaunchedEffect(isEditing.value, focusTitleWhenEditing) {
        if (isEditing.value && focusTitleWhenEditing) {
            titleFocusRequester.requestFocus()
        }
    }
    val focusManager = LocalFocusManager.current
    val dismissWithFocusClear = {
        focusManager.clearFocus(force = true)
        onDismiss()
    }
    val confirmWithFocusClear = {
        focusManager.clearFocus(force = true)
        onConfirm()
    }
    LaunchedEffect(confirmLabel, exitEditModeAfterConfirm) {
        if (exitEditModeAfterConfirm && confirmLabel == "Close") {
            isEditing.value = false
        }
    }

    ModalBottomSheet(
        onDismissRequest = dismissWithFocusClear,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(
                    horizontal = EntityInfoSheetHorizontalPadding,
                    vertical = EntityInfoSheetVerticalPadding,
                ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            EntityInfoSheetHeader(
                title = strings.dialogTitle,
                isEditing = isEditing.value,
                confirmLabel = confirmLabel.takeUnless { it == "Close" },
                confirmEnabled = !titleError,
                canEdit = canEdit,
                editContentDescription = strings.editContentDescription,
                stopEditingContentDescription = strings.stopEditingContentDescription,
                onConfirm = confirmWithFocusClear,
                onToggleEditing = { isEditing.value = !isEditing.value },
            )
            topContent?.invoke()
            EntityInfoPrimarySection(
                isEditing = isEditing.value,
                value = title,
                textValue = titleValue.value,
                label = strings.titleLabel,
                emptyLabel = strings.emptyTitleLabel,
                titleError = titleError,
                focusRequester = titleFocusRequester,
                onValueChange = { value ->
                    titleValue.value = value
                    onTitleChange(value.text)
                },
            )
            if (isEditing.value && titleError) {
                Text(
                    text = strings.requiredTitleMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
            EntityInfoNotesSection(
                isEditing = isEditing.value,
                value = notes,
                label = strings.notesLabel,
                emptyLabel = strings.emptyNotesLabel,
                onValueChange = onNotesChange,
            )
            footerContent?.let { footer ->
                footer()
            }
        }
    }
}

@Composable
fun EntityInfoDialog(
    title: String,
    notes: String,
    confirmLabel: String,
    requireNonBlankTitle: Boolean,
    strings: EntityInfoDialogStrings,
    canEdit: Boolean = true,
    initiallyEditing: Boolean = false,
    focusTitleWhenEditing: Boolean = false,
    exitEditModeAfterConfirm: Boolean = false,
    footerContent: (@Composable () -> Unit)? = null,
    onTitleChange: (String) -> Unit,
    onNotesChange: (String) -> Unit,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
    topContent: (@Composable () -> Unit)? = null,
) = EntityInfoSheet(
    title = title,
    notes = notes,
    confirmLabel = confirmLabel,
    requireNonBlankTitle = requireNonBlankTitle,
    strings = strings,
    canEdit = canEdit,
    initiallyEditing = initiallyEditing,
    focusTitleWhenEditing = focusTitleWhenEditing,
    exitEditModeAfterConfirm = exitEditModeAfterConfirm,
    topContent = topContent,
    footerContent = footerContent,
    onTitleChange = onTitleChange,
    onNotesChange = onNotesChange,
    onDismiss = onDismiss,
    onConfirm = onConfirm,
)

fun entityInfoDisplayValue(
    value: String,
    emptyLabel: String,
): String = value.trim().ifEmpty { emptyLabel }

@Composable
fun EntityInfoSectionDivider(
    modifier: Modifier = Modifier,
) {
    HorizontalDivider(
        modifier = modifier.padding(vertical = EntityInfoSectionDividerVerticalPadding),
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
    )
}

@Composable
private fun EntityInfoSheetHeader(
    title: String,
    isEditing: Boolean,
    confirmLabel: String?,
    confirmEnabled: Boolean,
    canEdit: Boolean,
    editContentDescription: String,
    stopEditingContentDescription: String,
    onConfirm: () -> Unit,
    onToggleEditing: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            modifier = Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
        ) {
            confirmLabel?.let { actionLabel ->
                PaletteTextButton(
                    onClick = onConfirm,
                    enabled = confirmEnabled,
                ) {
                    Text(actionLabel)
                }
            }
            if (canEdit) {
                IconButton(onClick = onToggleEditing) {
                    Icon(
                        imageVector = Icons.Default.Edit,
                        contentDescription = if (isEditing) {
                            stopEditingContentDescription
                        } else {
                            editContentDescription
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun EntityInfoPrimarySection(
    isEditing: Boolean,
    value: String,
    textValue: TextFieldValue,
    label: String,
    emptyLabel: String,
    titleError: Boolean,
    focusRequester: FocusRequester,
    onValueChange: (TextFieldValue) -> Unit,
) {
    if (isEditing) {
        OutlinedTextField(
            value = textValue,
            onValueChange = onValueChange,
            modifier = Modifier
                .fillMaxWidth()
                .focusRequester(focusRequester),
            singleLine = true,
            label = { Text(label) },
            isError = titleError,
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.Sentences,
            ),
        )
    } else {
        EntityInfoReadOnlySection(
            heading = label,
            value = entityInfoDisplayValue(
                value = value,
                emptyLabel = emptyLabel,
            ),
        )
    }
}

@Composable
private fun EntityInfoNotesSection(
    isEditing: Boolean,
    value: String,
    label: String,
    emptyLabel: String,
    onValueChange: (String) -> Unit,
) {
    if (isEditing) {
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = Modifier.heightIn(max = EntityInfoNotesMaxHeight),
            label = { Text(label) },
            minLines = 4,
            maxLines = 6,
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.Sentences,
            ),
        )
    } else {
        EntityInfoReadOnlySection(
            heading = label,
            value = entityInfoDisplayValue(
                value = value,
                emptyLabel = emptyLabel,
            ),
            scrollable = true,
        )
    }
}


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
