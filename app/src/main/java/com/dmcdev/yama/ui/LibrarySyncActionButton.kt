package com.dmcdev.yama.ui

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

enum class LibrarySyncActionStyle {
    DEFAULT,
    EMPHASIZED,
    DESTRUCTIVE,
}

@Composable
fun LibrarySyncActionButton(
    label: String,
    style: LibrarySyncActionStyle = LibrarySyncActionStyle.DEFAULT,
    isLoading: Boolean = false,
    onClick: () -> Unit,
) {
    OutlinedButton(
        onClick = onClick,
        enabled = !isLoading,
        modifier = Modifier.fillMaxWidth(),
        colors = when (style) {
            LibrarySyncActionStyle.DESTRUCTIVE -> ButtonDefaults.outlinedButtonColors(
                containerColor = MaterialTheme.colorScheme.errorContainer,
                contentColor = MaterialTheme.colorScheme.onErrorContainer,
                disabledContainerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.4f),
                disabledContentColor = MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.6f),
            )

            LibrarySyncActionStyle.EMPHASIZED -> ButtonDefaults.outlinedButtonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            )

            LibrarySyncActionStyle.DEFAULT -> ButtonDefaults.outlinedButtonColors()
        },
    ) {
        if (isLoading) {
            CircularProgressIndicator(
                modifier = Modifier
                    .size(20.dp)
                    .semantics { contentDescription = "$label in progress" },
                strokeWidth = 2.dp,
                color = LocalContentColor.current,
            )
        } else {
            Text(label)
        }
    }
}
