package com.dmcdev.yama.settings

import androidx.compose.material3.ListItem
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch

@Composable
internal fun TutorialResetSetting(
    userId: String?,
    isResetting: Boolean,
    onResettingChange: (Boolean) -> Unit,
    onReset: suspend () -> Unit,
    onMessage: suspend (String) -> Unit,
) {
    val coroutineScope = rememberCoroutineScope()
    ListItem(
        headlineContent = { Text("Tutorials") },
        supportingContent = { Text("Show all tutorials again for this account on this device.") },
        trailingContent = {
            TextButton(
                enabled = userId != null && !isResetting,
                onClick = {
                    if (userId == null || isResetting) return@TextButton
                    coroutineScope.launch {
                        onResettingChange(true)
                        val message = try {
                            onReset()
                            "Tutorials reset."
                        } catch (_: Exception) {
                            "Unable to reset tutorials."
                        }
                        onResettingChange(false)
                        launch { onMessage(message) }
                    }
                },
            ) {
                Text(if (isResetting) "Resetting..." else "Reset")
            }
        },
    )
}
