package com.example.mapapp

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Arrangement.spacedBy
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.example.mapapp.ui.theme.ActiveColorPreset
import com.example.mapapp.utils.isValidServerBaseUrl
import com.example.mapapp.utils.validateEmailAddress
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    userId: String?,
    userEmail: String?,
    onSubmitFeedback: suspend (userId: String, name: String?, email: String?, feedback: String) -> Unit,
    actionDockPosition: ActionDockPosition,
    onActionDockPositionChange: (ActionDockPosition) -> Unit,
    activeColorPreset: ActiveColorPreset,
    onActiveColorPresetChange: (ActiveColorPreset) -> Unit,
    currentServerBaseUrl: String,
    onApplyServerBaseUrl: (String) -> Unit,
    onResetServerBaseUrl: () -> Unit,
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var isFeedbackDialogOpen by remember { mutableStateOf(false) }
    var serverBaseUrlInput by remember(currentServerBaseUrl) { mutableStateOf(currentServerBaseUrl) }
    var serverBaseUrlError by remember { mutableStateOf<String?>(null) }
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()

    LaunchedEffect(currentServerBaseUrl) {
        serverBaseUrlInput = currentServerBaseUrl
        serverBaseUrlError = null
    }

    Scaffold(
        modifier = modifier,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            TopAppBar(title = { Text("Settings") })
        },
        bottomBar = {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                contentAlignment = Alignment.Center
            ) {
                Button(
                    onClick = { isFeedbackDialogOpen = true },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Send feedback")
                }
            }
        }) { padding ->
        Box(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
        ) {
            LazyColumn {
                item {
                    ListItem(
                        headlineContent = { Text("Main action button position") },
                        trailingContent = {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                FabPositionOption(
                                    label = "Left",
                                    selected = actionDockPosition == ActionDockPosition.BOTTOM_LEFT,
                                    onClick = {
                                        onActionDockPositionChange(ActionDockPosition.BOTTOM_LEFT)
                                    },
                                )
                                FabPositionOption(
                                    label = "Right",
                                    selected = actionDockPosition == ActionDockPosition.BOTTOM_RIGHT,
                                    onClick = {
                                        onActionDockPositionChange(ActionDockPosition.BOTTOM_RIGHT)
                                    },
                                )
                            }
                        },
                    )
                }
                item { HorizontalDivider() }
                item {
                    ListItem(
                        headlineContent = { Text("Active button colour") },
                        supportingContent = {
                            Column {
                                Text("Also used as the app primary colour")
                                ActiveColorPreset.entries.forEach { preset ->
                                    FabPositionOption(
                                        label = preset.label,
                                        selected = activeColorPreset == preset,
                                        onClick = { onActiveColorPresetChange(preset) },
                                    )
                                }
                            }
                        },
                    )
                }
                item { HorizontalDivider() }
                if (BuildConfig.DEBUG) {
                    item {
                        ListItem(
                            headlineContent = { Text("Server URL") },
                            supportingContent = {
                                Column(
                                    verticalArrangement = spacedBy(12.dp),
                                    modifier = Modifier.padding(top = 8.dp),
                                ) {
                                    Text("Temporary debug override. Use base URL only, no /api.")
                                    OutlinedTextField(
                                        value = serverBaseUrlInput,
                                        onValueChange = {
                                            serverBaseUrlInput = it
                                            serverBaseUrlError = null
                                        },
                                        label = { Text("Server URL") },
                                        supportingText = {
                                            serverBaseUrlError?.let { message ->
                                                Text(message)
                                            }
                                        },
                                        isError = serverBaseUrlError != null,
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                    Row(horizontalArrangement = spacedBy(8.dp)) {
                                        Button(
                                            onClick = {
                                                val trimmedBaseUrl = serverBaseUrlInput.trim()
                                                if (!isValidServerBaseUrl(trimmedBaseUrl)) {
                                                    serverBaseUrlError = "Enter valid base URL."
                                                    return@Button
                                                }
                                                onApplyServerBaseUrl(trimmedBaseUrl)
                                            },
                                        ) {
                                            Text("Apply")
                                        }
                                        TextButton(
                                            onClick = {
                                                onResetServerBaseUrl()
                                                serverBaseUrlError = null
                                            },
                                        ) {
                                            Text("Reset")
                                        }
                                    }
                                }
                            },
                        )
                    }
                    item { HorizontalDivider() }
                }
                item {
                    ListItem(
                        headlineContent = { Text("Logout") },
                        modifier = Modifier.clickable(onClick = onSignOut),
                    )
                }
                item {
                    Box(modifier = Modifier.padding(bottom = 16.dp))
                }
            }
        }

        if (isFeedbackDialogOpen) {
            FeedbackDialog(
                userId = userId,
                userEmail = userEmail,
                onSubmitFeedback = onSubmitFeedback,
                onDismiss = { isFeedbackDialogOpen = false },
                onFeedbackSubmitted = {
                    coroutineScope.launch {
                        snackbarHostState.showSnackbar("Feedback sent. Thank you!")
                    }
                },
            )
        }
    }
}

@Composable
private fun FeedbackDialog(
    userId: String?,
    userEmail: String?,
    onSubmitFeedback: suspend (userId: String, name: String?, email: String?, feedback: String) -> Unit,
    onDismiss: () -> Unit,
    onFeedbackSubmitted: () -> Unit,
) {
    var name by remember { mutableStateOf("") }
    var email by remember { mutableStateOf(userEmail?.trim().orEmpty()) }
    var feedbackText by remember { mutableStateOf("") }
    var errorText by remember { mutableStateOf<String?>(null) }
    var isSubmitting by remember { mutableStateOf(false) }
    val coroutineScope = rememberCoroutineScope()
    val scrollState = rememberScrollState()

    fun resetStatus() {
        errorText = null
    }

    fun validateInput(): Boolean {
        val trimmedEmail = email.trim()
        val trimmedFeedback = feedbackText.trim()

        if (userId.isNullOrBlank()) {
            errorText = "Unable to submit feedback: user not available."
            return false
        }
        if (trimmedEmail.isNotBlank() && !validateEmailAddress(trimmedEmail)) {
            errorText = "Enter a valid email or leave it blank."
            return false
        }
        if (trimmedFeedback.length <= 50) {
            errorText = "Feedback must be more than 50 characters."
            return false
        }
        return true
    }

    Dialog(
        onDismissRequest = {
            if (!isSubmitting) onDismiss()
        },
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false),
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp)
                .imePadding(),
            contentAlignment = Alignment.Center,
        ) {
            val maxDialogHeight = maxHeight * 0.9f

            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 560.dp)
                    .heightIn(max = maxDialogHeight),
                shape = RoundedCornerShape(28.dp),
                tonalElevation = 6.dp,
            ) {
                Column(modifier = Modifier.padding(vertical = 24.dp)) {
                    Text(
                        text = "Feedback",
                        style = MaterialTheme.typography.headlineSmall,
                        modifier = Modifier.padding(horizontal = 24.dp),
                    )
                    Spacer(modifier = Modifier.heightIn(min = 16.dp))
                    Column(
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .verticalScroll(scrollState)
                            .padding(horizontal = 24.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text("This feedback will go directly to the developers inbox. Please share anything! Pros, cons, issues, feature request, tweaks")
                        OutlinedTextField(
                            value = name,
                            onValueChange = {
                                name = it
                                resetStatus()
                            },
                            label = { Text("Name (optional)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        OutlinedTextField(
                            value = email,
                            onValueChange = {
                                email = it
                                resetStatus()
                            },
                            label = { Text("Email (optional)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        OutlinedTextField(
                            value = feedbackText,
                            onValueChange = {
                                feedbackText = it
                                resetStatus()
                            },
                            label = { Text("Feedback") },
                            modifier = Modifier.fillMaxWidth(),
                            minLines = 5,
                        )
                        errorText?.let {
                            Text(
                                text = it,
                                color = MaterialTheme.colorScheme.error,
                            )
                        }
                    }
                    HorizontalDivider(modifier = Modifier.padding(top = 16.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp, vertical = 16.dp),
                        horizontalArrangement = Arrangement.End,
                    ) {
                        TextButton(
                            onClick = onDismiss,
                            enabled = !isSubmitting,
                        ) {
                            Text("Cancel")
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Button(
                            onClick = {
                                if (!validateInput()) return@Button
                                isSubmitting = true
                                coroutineScope.launch {
                                    try {
                                        onSubmitFeedback(
                                            userId.orEmpty(),
                                            name.trim().ifBlank { null },
                                            email.trim().ifBlank { null },
                                            feedbackText.trim(),
                                        )
                                        name = ""
                                        email = ""
                                        feedbackText = ""
                                        errorText = null
                                        onDismiss()
                                        onFeedbackSubmitted()
                                    } catch (e: Exception) {
                                        errorText = e.message ?: "Unable to submit feedback."
                                    } finally {
                                        isSubmitting = false
                                    }
                                }
                            },
                            enabled = !isSubmitting,
                        ) {
                            Text(if (isSubmitting) "Sending..." else "Send")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FabPositionOption(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .widthIn(min = 84.dp)
            .heightIn(min = 40.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        RadioButton(
            selected = selected,
            onClick = onClick,
        )
        Text(text = label)
    }
}
