package com.dmcdev.yama.settings

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Arrangement.spacedBy
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.core.net.toUri
import com.dmcdev.yama.BuildConfig
import com.dmcdev.yama.R
import com.dmcdev.yama.map.featureTypel.ActionDockPosition
import com.dmcdev.yama.map.layer.MapLabelDisplayMode
import com.dmcdev.yama.offline.RegionDisplayPreferences
import com.dmcdev.yama.offline.RegionNameDisplayMode
import com.dmcdev.yama.record.cloud.ActivitySyncPreferencesStore
import com.dmcdev.yama.ui.theme.ActiveColorPreset
import com.dmcdev.yama.utils.MapUiPreferencesStore
import com.dmcdev.yama.utils.isValidServerBaseUrl
import com.dmcdev.yama.utils.validateEmailAddress
import kotlinx.coroutines.launch

private const val BUY_ME_A_COFFEE_URL = "https://buymeacoffee.com/dmcdev"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    userId: String?,
    userEmail: String?,
    onSubmitFeedback: suspend (name: String?, email: String?, feedback: String) -> Unit,
    actionDockPosition: ActionDockPosition,
    onActionDockPositionChange: (ActionDockPosition) -> Unit,
    activeColorPreset: ActiveColorPreset,
    onActiveColorPresetChange: (ActiveColorPreset) -> Unit,
    currentServerBaseUrl: String,
    onApplyServerBaseUrl: (String) -> Unit,
    onResetServerBaseUrl: () -> Unit,
    onResetTutorials: suspend () -> Unit,
    onSignOut: () -> Unit,
    onBackClick: (() -> Unit)? = null,
    onPreviousAnnouncementsClick: () -> Unit = {},
    modifier: Modifier = Modifier,
    subscriptionStatus: String? = null,
    onSubscriptionClick: () -> Unit = {},
    showManageSubscription: Boolean = false,
    onManageSubscriptionClick: () -> String? = { null },
    canSyncActivities: Boolean = false,
    onActivitySyncLocked: () -> Unit = {},
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val dockOnLeft = actionDockPosition == ActionDockPosition.BOTTOM_LEFT
    var isFeedbackDialogOpen by remember { mutableStateOf(false) }
    var activeColorMenuExpanded by remember { mutableStateOf(false) }
    var mapMenuPositionExpanded by remember { mutableStateOf(false) }
    var regionNameMenuExpanded by remember { mutableStateOf(false) }
    var mapLabelMenuExpanded by remember { mutableStateOf(false) }
    val mapLabelDisplayMode by remember(context) {
        MapUiPreferencesStore.mapLabelDisplayModeFlow(context)
    }.collectAsState(initial = MapLabelDisplayMode.NATIVE_ENGLISH)
    val regionDisplayPreferences by remember(context) {
        MapUiPreferencesStore.regionDisplayPreferencesFlow(context)
    }.collectAsState(initial = RegionDisplayPreferences())
    var isResettingTutorials by remember { mutableStateOf(false) }
    var isServerUrlFocused by remember { mutableStateOf(false) }
    var serverUrlFieldBounds by remember { mutableStateOf<Rect?>(null) }
    var serverBaseUrlInput by remember(currentServerBaseUrl) {
        mutableStateOf(TextFieldValue(currentServerBaseUrl))
    }
    var serverBaseUrlError by remember { mutableStateOf<String?>(null) }
    var automaticActivitySyncing by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()

    BackHandler(enabled = onBackClick != null) {
        onBackClick?.invoke()
    }

    LaunchedEffect(currentServerBaseUrl) {
        serverBaseUrlInput = TextFieldValue(currentServerBaseUrl)
        serverBaseUrlError = null
    }
    LaunchedEffect(Unit) {
        ActivitySyncPreferencesStore.automaticSyncFlow(context).collect { enabled ->
            automaticActivitySyncing = enabled
        }
    }

    LaunchedEffect(isServerUrlFocused) {
        if (!isServerUrlFocused) return@LaunchedEffect
        val selection = hostSelectionRange(serverBaseUrlInput.text) ?: return@LaunchedEffect
        serverBaseUrlInput = serverBaseUrlInput.copy(selection = selection)
    }

    Scaffold(
        modifier = modifier,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text("Settings") },
                navigationIcon = {
                    if (onBackClick != null) {
                        IconButton(onClick = onBackClick) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Back to profile",
                            )
                        }
                    }
                },
            )
        },
        bottomBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, top = 0.dp, end = 16.dp, bottom = 8.dp),
            ) {
                HorizontalDivider(
                    modifier = Modifier.padding(bottom = 12.dp),
                    color = MaterialTheme.colorScheme.outlineVariant,
                )
                val buttonModifier = Modifier
                    .fillMaxWidth()
                    .height(40.dp)
                BuyMeCoffeeButton(
                    modifier = buttonModifier,
                    backgroundColor = activeColorPreset.color,
                    onClick = {
                        runCatching {
                            context.startActivity(
                                Intent(Intent.ACTION_VIEW, BUY_ME_A_COFFEE_URL.toUri())
                            )
                        }
                    },
                )
                Spacer(modifier = Modifier.height(8.dp))
                Button(
                    onClick = { isFeedbackDialogOpen = true },
                    modifier = buttonModifier,
                ) {
                    Text("Send feedback")
                }
                Spacer(modifier = Modifier.height(8.dp))
                Button(
                    onClick = onSignOut,
                    modifier = buttonModifier,
                ) {
                    Text("Logout")
                }
            }
        }) { padding ->
        Box(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .pointerInput(Unit) {
                    detectTapGestures(onTap = {
                        if (serverUrlFieldBounds?.contains(it) != true) {
                            focusManager.clearFocus(force = true)
                        }
                    })
                }
        ) {
            LazyColumn {
                item {
                    ListItem(
                        headlineContent = { Text("Map menu position") },
                        trailingContent = {
                            Box {
                                OutlinedButton(onClick = { mapMenuPositionExpanded = true }) {
                                    Text(if (dockOnLeft) "Left" else "Right")
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Icon(Icons.Default.ArrowDropDown, contentDescription = null)
                                }
                                DropdownMenu(
                                    expanded = mapMenuPositionExpanded,
                                    onDismissRequest = { mapMenuPositionExpanded = false },
                                ) {
                                    listOf(
                                        ActionDockPosition.BOTTOM_LEFT to "Left",
                                        ActionDockPosition.BOTTOM_RIGHT to "Right",
                                    ).forEach { (position, label) ->
                                        DropdownMenuItem(
                                            text = { Text(label) },
                                            onClick = {
                                                mapMenuPositionExpanded = false
                                                onActionDockPositionChange(position)
                                            },
                                        )
                                    }
                                }
                            }
                        },
                    )
                }
                item { HorizontalDivider() }
                item {
                    ListItem(
                        headlineContent = { Text("Map label display") },
                        trailingContent = {
                            Box {
                                OutlinedButton(onClick = { mapLabelMenuExpanded = true }) {
                                    Text(mapLabelDisplayMode.label)
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Icon(Icons.Default.ArrowDropDown, contentDescription = null)
                                }
                                DropdownMenu(
                                    expanded = mapLabelMenuExpanded,
                                    onDismissRequest = { mapLabelMenuExpanded = false },
                                ) {
                                    MapLabelDisplayMode.entries.forEach { mode ->
                                        DropdownMenuItem(
                                            text = { Text(mode.label) },
                                            onClick = {
                                                mapLabelMenuExpanded = false
                                                coroutineScope.launch {
                                                    MapUiPreferencesStore.setMapLabelDisplayMode(
                                                        context, mode
                                                    )
                                                }
                                            },
                                        )
                                    }
                                }
                            }
                        },
                    )
                }
                item { HorizontalDivider() }
                item {
                    ListItem(
                        headlineContent = { Text("Region display") },
                        supportingContent = {
                            Column(
                                modifier = Modifier.padding(top = 8.dp),
                                verticalArrangement = spacedBy(12.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text("Region names", modifier = Modifier.weight(1f))
                                    Box {
                                        OutlinedButton(onClick = {
                                            regionNameMenuExpanded = true
                                        }) {
                                            Text(regionDisplayPreferences.nameMode.label)
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Icon(
                                                Icons.Default.ArrowDropDown,
                                                contentDescription = null
                                            )
                                        }
                                        DropdownMenu(
                                            expanded = regionNameMenuExpanded,
                                            onDismissRequest = { regionNameMenuExpanded = false },
                                        ) {
                                            RegionNameDisplayMode.entries.forEach { mode ->
                                                DropdownMenuItem(
                                                    text = { Text(mode.label) },
                                                    onClick = {
                                                        regionNameMenuExpanded = false
                                                        coroutineScope.launch {
                                                            MapUiPreferencesStore.setRegionNameMode(
                                                                context,
                                                                mode
                                                            )
                                                        }
                                                    },
                                                )
                                            }
                                        }
                                    }
                                }
                                HorizontalDivider()
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text("Show country flags")
                                    Checkbox(
                                        checked = regionDisplayPreferences.showFlags,
                                        onCheckedChange = { show ->
                                            coroutineScope.launch {
                                                MapUiPreferencesStore.setRegionShowFlags(
                                                    context,
                                                    show
                                                )
                                            }
                                        },
                                    )
                                }
                            }
                        },
                    )
                }
                item { HorizontalDivider() }
                item {
                    ListItem(
                        headlineContent = { Text("Automatic activity syncing") },
                        trailingContent = {
                            Switch(
                                checked = automaticActivitySyncing,
                                onCheckedChange = { enabled ->
                                    if (enabled && !canSyncActivities) {
                                        onActivitySyncLocked()
                                    } else {
                                        coroutineScope.launch {
                                            ActivitySyncPreferencesStore.setAutomaticSyncEnabled(
                                                context,
                                                enabled,
                                            )
                                        }
                                    }
                                },
                            )
                        },
                    )
                }
                item { HorizontalDivider() }
                item {
                    ListItem(
                        headlineContent = { Text("Primary Colour") },
                        trailingContent = {
                            Box {
                                OutlinedButton(onClick = { activeColorMenuExpanded = true }) {
                                    ColorPresetSwatch(
                                        color = activeColorPreset.color,
                                        label = activeColorPreset.label,
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(activeColorPreset.label)
                                    Icon(
                                        imageVector = Icons.Default.ArrowDropDown,
                                        contentDescription = null,
                                    )
                                }
                                DropdownMenu(
                                    expanded = activeColorMenuExpanded,
                                    onDismissRequest = { activeColorMenuExpanded = false },
                                ) {
                                    ActiveColorPreset.entries.forEach { preset ->
                                        DropdownMenuItem(
                                            text = { Text(preset.label) },
                                            leadingIcon = {
                                                ColorPresetSwatch(
                                                    color = preset.color,
                                                    label = preset.label,
                                                )
                                            },
                                            onClick = {
                                                activeColorMenuExpanded = false
                                                onActiveColorPresetChange(preset)
                                            },
                                        )
                                    }
                                }
                            }
                        },
                    )
                }
                item { HorizontalDivider() }
                item {
                    TutorialResetSetting(
                        userId = userId,
                        isResetting = isResettingTutorials,
                        onResettingChange = { isResettingTutorials = it },
                        onReset = onResetTutorials,
                        onMessage = { snackbarHostState.showSnackbar(it) },
                    )
                }
                item { HorizontalDivider() }
                item {
                    ListItem(
                        modifier = Modifier.clickable(
                            enabled = userId != null,
                            onClick = onPreviousAnnouncementsClick,
                        ),
                        headlineContent = { Text("Previous Announcements") },
                        trailingContent = {
                            Icon(
                                Icons.AutoMirrored.Filled.ArrowForward,
                                contentDescription = null,
                            )
                        },
                    )
                }
                item { HorizontalDivider() }
                if (subscriptionStatus != null) {
                    item {
                        ListItem(
                            modifier = Modifier.clickable(onClick = onSubscriptionClick),
                            headlineContent = { Text("Subscription") },
                            supportingContent = { Text(subscriptionStatus) },
                            trailingContent = if (showManageSubscription) {
                                {
                                    TextButton(
                                        onClick = {
                                            onManageSubscriptionClick()?.let { message ->
                                                coroutineScope.launch {
                                                    snackbarHostState.showSnackbar(message)
                                                }
                                            }
                                        },
                                    ) {
                                        Text("Manage")
                                    }
                                }
                            } else {
                                null
                            },
                        )
                    }
                    item { HorizontalDivider() }
                }
                if (BuildConfig.DEBUG_BUILD) {
                    item {
                        ListItem(
                            headlineContent = { Text("Debug") },
                            supportingContent = {
                                Column(
                                    verticalArrangement = spacedBy(12.dp),
                                    modifier = Modifier.padding(top = 8.dp),
                                ) {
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
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .onGloballyPositioned { coordinates ->
                                                serverUrlFieldBounds = coordinates.boundsInRoot()
                                            }
                                            .onFocusChanged { focusState ->
                                                isServerUrlFocused = focusState.isFocused
                                            },
                                        isError = serverBaseUrlError != null,
                                        singleLine = true,
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = if (dockOnLeft) {
                                            Arrangement.Start
                                        } else {
                                            Arrangement.End
                                        },
                                    ) {
                                        Button(
                                            onClick = {
                                                val trimmedBaseUrl = serverBaseUrlInput.text.trim()
                                                if (!isValidServerBaseUrl(trimmedBaseUrl)) {
                                                    serverBaseUrlError = "Enter valid base URL."
                                                    return@Button
                                                }
                                                onApplyServerBaseUrl(trimmedBaseUrl)
                                                focusManager.clearFocus(force = true)
                                            },
                                        ) {
                                            Text("Apply")
                                        }
                                        Spacer(modifier = Modifier.width(8.dp))
                                        TextButton(
                                            onClick = {
                                                onResetServerBaseUrl()
                                                serverBaseUrlError = null
                                                focusManager.clearFocus(force = true)
                                            }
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
                    Box(modifier = Modifier.padding(bottom = 16.dp))
                }
            }
        }

        if (isFeedbackDialogOpen) {
            FeedbackDialog(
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

private fun hostSelectionRange(url: String): TextRange? {
    val trimmedUrl = url.trim()
    if (trimmedUrl.isEmpty()) return null

    val schemeMatch = Regex("^[a-zA-Z][a-zA-Z0-9+.-]*://").find(trimmedUrl)
    val hostStart = schemeMatch?.range?.last?.plus(1) ?: 0
    if (hostStart >= trimmedUrl.length) return null

    val hostEnd = when {
        trimmedUrl[hostStart] == '[' -> {
            val closingBracketIndex = trimmedUrl.indexOf(']', startIndex = hostStart + 1)
            if (closingBracketIndex == -1) trimmedUrl.length else closingBracketIndex + 1
        }

        else -> {
            val delimiterIndex = trimmedUrl.indexOfAny(
                chars = charArrayOf(':', '/', '?', '#'),
                startIndex = hostStart,
            )
            if (delimiterIndex == -1) trimmedUrl.length else delimiterIndex
        }
    }

    if (hostEnd <= hostStart) return null
    return TextRange(hostStart, hostEnd)
}

@Composable
private fun BuyMeCoffeeButton(
    backgroundColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Button(
        onClick = onClick,
        modifier = modifier,
        colors = ButtonDefaults.buttonColors(containerColor = backgroundColor),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp),
            contentAlignment = Alignment.Center,
        ) {
            Image(
                painter = painterResource(id = R.drawable.bmc_button),
                contentDescription = "Buy Me A Coffee",
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

@Composable
private fun ColorPresetSwatch(
    color: Color,
    label: String,
    modifier: Modifier = Modifier,
) {
    val borderColor = if (color == Color.White) {
        MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)
    } else {
        Color.Transparent
    }

    Box(
        modifier = modifier
            .size(18.dp)
            .clip(CircleShape)
            .background(color)
            .border(width = 2.dp, color = borderColor, shape = CircleShape)
            .semantics { contentDescription = label },
    )
}

@Composable
private fun FeedbackDialog(
    userEmail: String?,
    onSubmitFeedback: suspend (name: String?, email: String?, feedback: String) -> Unit,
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

        if (trimmedEmail.isNotBlank() && !validateEmailAddress(trimmedEmail)) {
            errorText = "Enter valid email or leave blank."
            return false
        }
        if (trimmedFeedback.length <= 20) {
            errorText = "Feedback must be more than 20 characters."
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
            val maxDialogHeight = this@BoxWithConstraints.maxHeight * 0.9f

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
                        verticalArrangement = spacedBy(8.dp),
                    ) {
                        Text("This feedback will go directly to developers. Please share anything: pros, cons, issues, feature requests, tweaks.")
                        OutlinedTextField(
                            value = name,
                            onValueChange = {
                                name = it
                                resetStatus()
                            },
                            label = { Text("Name (optional)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                            keyboardOptions = KeyboardOptions(
                                capitalization = KeyboardCapitalization.Sentences,
                            ),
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
                            keyboardOptions = KeyboardOptions(
                                capitalization = KeyboardCapitalization.Sentences,
                            ),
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

