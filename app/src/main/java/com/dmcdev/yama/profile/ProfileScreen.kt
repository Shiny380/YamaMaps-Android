package com.dmcdev.yama.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil3.compose.AsyncImage
import com.dmcdev.yama.resolveExternalUrl

internal val LocalProfileDataRepository = staticCompositionLocalOf<ProfileDataRepository?> { null }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ProfileScreen(
    state: ProfileUiState,
    avatarModel: Any?,
    avatarFallbackText: String,
    accountDisplayName: String?,
    accountEmail: String?,
    isAvatarProcessing: Boolean,
    snackbarHostState: SnackbarHostState,
    onRefresh: () -> Unit,
    onCreate: () -> Unit,
    onEdit: () -> Unit,
    onCancelEdit: () -> Unit,
    onSave: () -> Unit,
    onUsernameChange: (String) -> Unit,
    onDisplayNameChange: (String) -> Unit,
    onBioChange: (String) -> Unit,
    onWebsiteChange: (String) -> Unit,
    onPickAvatar: () -> Unit,
    onRemoveAvatar: () -> Unit,
    onWebsiteClick: (String) -> Unit,
    onRequestDelete: () -> Unit,
    onDismissDelete: () -> Unit,
    onConfirmDelete: () -> Unit,
    onDismissDiscard: () -> Unit,
    onConfirmDiscard: () -> Unit,
    onSettingsClick: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val editor = state.editor
    var showAvatarPreview by remember(avatarModel) { mutableStateOf(false) }
    val editingEnabled = !state.isOffline &&
            editor?.isSaving != true &&
            !isAvatarProcessing &&
            !state.isDeleting

    Scaffold(
        modifier = modifier,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        when (editor?.mode) {
                            ProfileEditorMode.CREATE -> "Create profile"
                            ProfileEditorMode.EDIT -> "Edit profile"
                            null -> "Profile"
                        },
                    )
                },
                navigationIcon = {
                    if (editor != null) {
                        IconButton(
                            onClick = onCancelEdit,
                            enabled = !editor.isSaving,
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Cancel profile editing",
                            )
                        }
                    }
                },
                actions = {
                    if (editor != null) {
                        TextButton(
                            onClick = onSave,
                            enabled = editingEnabled,
                        ) {
                            Text("Save")
                        }
                    } else {
                        if (state.profile != null) {
                            IconButton(
                                onClick = onEdit,
                                enabled = !state.isOffline && !state.isDeleting,
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Edit,
                                    contentDescription = "Edit profile",
                                )
                            }
                        }
                        IconButton(onClick = onSettingsClick) {
                            Icon(
                                imageVector = Icons.Default.Settings,
                                contentDescription = "Settings",
                            )
                        }
                    }
                },
            )
        },
    ) { innerPadding ->
        if (editor != null) {
            ProfileEditorContent(
                state = state,
                editor = editor,
                avatarModel = avatarModel,
                avatarFallbackText = avatarFallbackText,
                isAvatarProcessing = isAvatarProcessing,
                onUsernameChange = onUsernameChange,
                onDisplayNameChange = onDisplayNameChange,
                onBioChange = onBioChange,
                onWebsiteChange = onWebsiteChange,
                onPickAvatar = onPickAvatar,
                onRemoveAvatar = onRemoveAvatar,
                onRequestDelete = onRequestDelete,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            )
        } else {
            PullToRefreshBox(
                isRefreshing = state.isRefreshing,
                onRefresh = onRefresh,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                ProfileViewContent(
                    state = state,
                    avatarModel = avatarModel,
                    avatarFallbackText = avatarFallbackText,
                    accountDisplayName = accountDisplayName,
                    accountEmail = accountEmail,
                    onCreate = onCreate,
                    onAvatarClick = {
                        if (avatarModel != null) {
                            showAvatarPreview = true
                        }
                    },
                    onWebsiteClick = onWebsiteClick,
                    onRetry = onRefresh,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
    }

    if (state.showDeleteConfirmation) {
        AlertDialog(
            onDismissRequest = onDismissDelete,
            title = { Text("Delete your profile?") },
            text = {
                Text(
                    "Your Yama account, saved maps and activities will not be deleted. " +
                            "Your Yama profile will be removed.",
                )
            },
            confirmButton = {
                TextButton(
                    onClick = onConfirmDelete,
                    enabled = !state.isOffline && !state.isDeleting,
                ) {
                    Text(
                        text = "Delete profile",
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = onDismissDelete) {
                    Text("Cancel")
                }
            },
        )
    }

    if (state.showDiscardConfirmation) {
        AlertDialog(
            onDismissRequest = onDismissDiscard,
            title = { Text("Discard changes?") },
            text = { Text("Your unsaved profile changes will be lost.") },
            confirmButton = {
                TextButton(onClick = onConfirmDiscard) {
                    Text("Discard")
                }
            },
            dismissButton = {
                TextButton(onClick = onDismissDiscard) {
                    Text("Keep editing")
                }
            },
        )
    }

    if (showAvatarPreview && avatarModel != null) {
        ProfileAvatarPreview(
            model = avatarModel,
            onDismiss = { showAvatarPreview = false },
        )
    }
}

@Composable
private fun ProfileViewContent(
    state: ProfileUiState,
    avatarModel: Any?,
    avatarFallbackText: String,
    accountDisplayName: String?,
    accountEmail: String?,
    onCreate: () -> Unit,
    onAvatarClick: () -> Unit,
    onWebsiteClick: (String) -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    when {
        state.isLoading && !state.isProfileKnown -> {
            Box(
                modifier = modifier,
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator()
            }
        }

        state.profile != null -> {
            val profile = state.profile
            LazyColumn(
                modifier = modifier,
                contentPadding = androidx.compose.foundation.layout.PaddingValues(
                    horizontal = 24.dp,
                    vertical = 24.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                horizontalAlignment = Alignment.Start,
            ) {
                item {
                    ProfileDetailsContent(
                        profile = profile,
                        avatarModel = avatarModel,
                        avatarFallbackText = avatarFallbackText,
                        accountEmail = accountEmail,
                        onAvatarClick = onAvatarClick.takeIf { avatarModel != null },
                        onWebsiteClick = onWebsiteClick,
                    )
                }

                if (state.isOffline) {
                    item {
                        ProfileOfflineNotice()
                    }
                }

                if (state.isDeleting) {
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp))
                            Spacer(modifier = Modifier.size(8.dp))
                            Text("Deleting profile…")
                        }
                    }
                }
            }
        }

        state.isProfileKnown -> {
            Box(
                modifier = modifier.padding(horizontal = 24.dp),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    ProfileAvatar(
                        model = null,
                        fallbackText = avatarFallbackText,
                        size = 96,
                    )
                    accountDisplayName
                        ?.trim()
                        ?.takeIf { it.isNotEmpty() }
                        ?.let { displayName ->
                            Text(
                                text = displayName,
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    accountEmail
                        ?.trim()
                        ?.takeIf { it.isNotEmpty() }
                        ?.let { email ->
                            Text(
                                text = email,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    Text(
                        text = "No public profile",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (state.isOffline) {
                        ProfileOfflineNotice()
                    }
                    Button(
                        onClick = onCreate,
                        enabled = !state.isOffline,
                    ) {
                        Text("Create profile")
                    }
                }
            }
        }

        else -> {
            Box(
                modifier = modifier.padding(horizontal = 24.dp),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Text(
                        text = state.loadErrorMessage ?: "Profile is unavailable.",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                    if (state.isOffline) {
                        ProfileOfflineNotice()
                    } else {
                        OutlinedButton(onClick = onRetry) {
                            Text("Retry")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ProfileDetailsContent(
    profile: UserProfile,
    avatarModel: Any?,
    avatarFallbackText: String,
    modifier: Modifier = Modifier,
    accountEmail: String? = null,
    onAvatarClick: (() -> Unit)?,
    onWebsiteClick: (String) -> Unit,
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(18.dp),
            verticalAlignment = Alignment.Top,
        ) {
            ProfileAvatar(
                model = avatarModel,
                fallbackText = avatarFallbackText,
                size = 96,
                modifier = Modifier.clickable(
                    enabled = onAvatarClick != null,
                    onClick = { onAvatarClick?.invoke() },
                ),
            )

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                profile.displayName?.takeIf { it.isNotBlank() }?.let {
                    Text(
                        text = it,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                Text(
                    text = "@${profile.username}",
                    style = if (profile.displayName.isNullOrBlank()) {
                        MaterialTheme.typography.headlineSmall
                    } else {
                        MaterialTheme.typography.bodyLarge
                    },
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                )
                accountEmail
                    ?.trim()
                    ?.takeIf { it.isNotEmpty() }
                    ?.let { email ->
                        Text(
                            text = email,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
            }
        }

        profile.bio?.takeIf { it.isNotBlank() }?.let { bio ->
            ExpandableProfileBio(
                bio = bio,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        profile.websiteUrl?.takeIf { it.isNotBlank() }?.let { website ->
            TextButton(
                onClick = { onWebsiteClick(website) },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(
                    imageVector = Icons.Default.Link,
                    contentDescription = null,
                )
                Spacer(modifier = Modifier.size(8.dp))
                Text(
                    text = website,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Start,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PublicProfileSheet(
    userId: String,
    repository: ProfileDataRepository,
    onDismiss: () -> Unit,
) {
    val uriHandler = LocalUriHandler.current
    var profile by remember(userId) { mutableStateOf<UserProfile?>(null) }
    var isLoading by remember(userId) { mutableStateOf(true) }
    var loadError by remember(userId) { mutableStateOf<String?>(null) }
    var reloadKey by remember(userId) { mutableStateOf(0) }
    var previewAvatarModel by remember(userId) { mutableStateOf<Any?>(null) }

    LaunchedEffect(userId, reloadKey) {
        isLoading = true
        loadError = null

        val cachedProfile = runCatching { repository.loadCached(userId) }
            .getOrNull()
            .let { it as? CachedProfileState.Profile }
            ?.profile
        if (cachedProfile != null) {
            profile = cachedProfile
        }

        runCatching { repository.refresh(userId) }
            .onSuccess { refreshed ->
                profile = refreshed
                if (refreshed == null) {
                    loadError = "This profile is no longer available."
                }
            }
            .onFailure {
                if (profile == null) {
                    loadError = "Unable to load this profile."
                }
            }

        isLoading = false
    }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            Text(
                text = "Profile",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
            )

            when {
                profile != null -> {
                    val loadedProfile = requireNotNull(profile)
                    val avatarModel = repository.avatarUrl(loadedProfile.avatarPath)
                    ProfileDetailsContent(
                        profile = loadedProfile,
                        avatarModel = avatarModel,
                        avatarFallbackText = loadedProfile.displayName
                            ?.takeIf { it.isNotBlank() }
                            ?: loadedProfile.username,
                        accountEmail = null,
                        onAvatarClick = avatarModel?.let { model ->
                            { previewAvatarModel = model }
                        },
                        onWebsiteClick = { website ->
                            runCatching {
                                uriHandler.openUri(resolveExternalUrl(website))
                            }
                        },
                    )
                }

                isLoading -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 32.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator()
                    }
                }

                else -> {
                    Text(
                        text = loadError ?: "Profile unavailable.",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedButton(onClick = { reloadKey += 1 }) {
                        Text("Retry")
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }

    previewAvatarModel?.let { model ->
        ProfileAvatarPreview(
            model = model,
            onDismiss = { previewAvatarModel = null },
        )
    }
}

@Composable
private fun ProfileEditorContent(
    state: ProfileUiState,
    editor: ProfileEditorState,
    avatarModel: Any?,
    avatarFallbackText: String,
    isAvatarProcessing: Boolean,
    onUsernameChange: (String) -> Unit,
    onDisplayNameChange: (String) -> Unit,
    onBioChange: (String) -> Unit,
    onWebsiteChange: (String) -> Unit,
    onPickAvatar: () -> Unit,
    onRemoveAvatar: () -> Unit,
    onRequestDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val enabled = !state.isOffline &&
            !editor.isSaving &&
            !isAvatarProcessing &&
            !state.isDeleting
    val hasAvatar = avatarModel != null

    LazyColumn(
        modifier = modifier,
        contentPadding = androidx.compose.foundation.layout.PaddingValues(
            horizontal = 16.dp,
            vertical = 16.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        if (state.isOffline) {
            item {
                ProfileOfflineNotice()
            }
        }

        item {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box {
                    ProfileAvatar(
                        model = avatarModel,
                        fallbackText = avatarFallbackText,
                        size = 104,
                    )
                    Surface(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .size(34.dp),
                        shape = CircleShape,
                        tonalElevation = 3.dp,
                    ) {
                        IconButton(
                            onClick = onPickAvatar,
                            enabled = enabled,
                        ) {
                            if (isAvatarProcessing) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Default.Edit,
                                    contentDescription = if (hasAvatar) {
                                        "Change profile photo"
                                    } else {
                                        "Add profile photo"
                                    },
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }
                }

                if (hasAvatar) {
                    TextButton(
                        onClick = onRemoveAvatar,
                        enabled = enabled,
                    ) {
                        Text("Remove photo")
                    }
                }
            }
        }

        item {
            OutlinedTextField(
                value = editor.draft.username,
                onValueChange = onUsernameChange,
                modifier = Modifier.fillMaxWidth(),
                enabled = enabled,
                singleLine = true,
                label = { Text("Username") },
                isError = editor.fieldErrors.username != null,
                supportingText = {
                    Text(
                        editor.fieldErrors.username
                            ?: "3–30 lowercase letters, numbers or underscores.",
                    )
                },
            )
        }

        item {
            OutlinedTextField(
                value = editor.draft.displayName,
                onValueChange = onDisplayNameChange,
                modifier = Modifier.fillMaxWidth(),
                enabled = enabled,
                singleLine = true,
                label = { Text("Display name (optional)") },
                isError = editor.fieldErrors.displayName != null,
                supportingText = {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(editor.fieldErrors.displayName.orEmpty())
                        Text(
                            "${profileCharacterCount(editor.draft.displayName)} / $PROFILE_DISPLAY_NAME_MAX_LENGTH",
                        )
                    }
                },
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Words,
                ),
            )
        }

        item {
            OutlinedTextField(
                value = editor.draft.bio,
                onValueChange = onBioChange,
                modifier = Modifier.fillMaxWidth(),
                enabled = enabled,
                minLines = 3,
                label = { Text("Bio (optional)") },
                isError = editor.fieldErrors.bio != null,
                supportingText = {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(editor.fieldErrors.bio.orEmpty())
                        Text(
                            "${profileCharacterCount(editor.draft.bio)} / $PROFILE_BIO_MAX_LENGTH",
                        )
                    }
                },
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Sentences,
                ),
            )
        }

        item {
            OutlinedTextField(
                value = editor.draft.websiteUrl,
                onValueChange = onWebsiteChange,
                modifier = Modifier.fillMaxWidth(),
                enabled = enabled,
                singleLine = true,
                label = { Text("Website (optional)") },
                isError = editor.fieldErrors.websiteUrl != null,
                supportingText = {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(editor.fieldErrors.websiteUrl.orEmpty())
                        Text(
                            "${profileCharacterCount(editor.draft.websiteUrl)} / $PROFILE_WEBSITE_MAX_LENGTH",
                        )
                    }
                },
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Uri,
                ),
            )
        }

        editor.saveErrorMessage?.let { error ->
            item {
                Text(
                    text = error,
                    modifier = Modifier.fillMaxWidth(),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }

        if (editor.isSaving) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(22.dp))
                    Spacer(modifier = Modifier.size(10.dp))
                    Text("Saving profile…")
                }
            }
        }

        if (editor.mode == ProfileEditorMode.EDIT) {
            item {
                Spacer(modifier = Modifier.height(8.dp))
                HorizontalDivider()
            }
            item {
                TextButton(
                    onClick = onRequestDelete,
                    enabled = enabled,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = "Delete profile",
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
            if (state.isDeleting) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(22.dp))
                        Spacer(modifier = Modifier.size(10.dp))
                        Text("Deleting profile…")
                    }
                }
            }
        }
    }
}

@Composable
private fun ExpandableProfileBio(
    bio: String,
    modifier: Modifier = Modifier,
) {
    var expanded by remember(bio) { mutableStateOf(false) }
    var hasOverflow by remember(bio) { mutableStateOf(false) }

    Column(modifier = modifier) {
        Text(
            text = bio,
            style = MaterialTheme.typography.bodyLarge,
            maxLines = if (expanded) Int.MAX_VALUE else 3,
            overflow = TextOverflow.Ellipsis,
            onTextLayout = { result ->
                if (!expanded) {
                    hasOverflow = result.hasVisualOverflow
                }
            },
        )

        if (hasOverflow) {
            TextButton(
                onClick = { expanded = !expanded },
            ) {
                Text(if (expanded) "Show less" else "Show more")
            }
        }
    }
}

@Composable
private fun ProfileOfflineNotice() {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceVariant,
    ) {
        Text(
            text = "Profile editing requires a connection.",
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun ProfileAvatar(
    model: Any?,
    fallbackText: String,
    size: Int,
    modifier: Modifier = Modifier,
) {
    var imageFailed by remember(model) { mutableStateOf(false) }

    Surface(
        modifier = modifier
            .size(size.dp)
            .clip(CircleShape),
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceVariant,
    ) {
        if (model != null && !imageFailed) {
            AsyncImage(
                model = model,
                contentDescription = "Profile avatar",
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
                onError = { imageFailed = true },
            )
        } else {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = profileInitials(fallbackText),
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
internal fun ProfileAvatarPreview(
    model: Any,
    onDismiss: () -> Unit,
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .clickable(onClick = onDismiss),
        ) {
            AsyncImage(
                model = model,
                contentDescription = "Profile avatar full screen",
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                contentScale = ContentScale.Fit,
            )

            IconButton(
                onClick = onDismiss,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(16.dp),
            ) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = "Close profile photo",
                    tint = Color.White,
                )
            }
        }
    }
}

internal fun profileInitials(value: String): String {
    val parts = value.trim()
        .split(Regex("\\s+"))
        .filter { it.isNotBlank() }
    if (parts.isEmpty()) return "Y"
    return parts
        .take(2)
        .mapNotNull { part -> part.firstOrNull()?.uppercaseChar() }
        .joinToString("")
        .ifBlank { "Y" }
}
