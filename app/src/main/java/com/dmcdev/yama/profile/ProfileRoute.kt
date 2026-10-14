package com.dmcdev.yama.profile

import android.app.Activity
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.net.toUri
import com.dmcdev.yama.resolveExternalUrl
import com.yalantis.ucrop.UCrop
import kotlinx.coroutines.launch

@Composable
internal fun ProfileRoute(
    userId: String?,
    defaultDisplayName: String?,
    email: String?,
    isOffline: Boolean,
    viewModel: ProfileViewModel,
    onSettingsClick: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val state by viewModel.uiState.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()
    val avatarProcessor = remember(context.applicationContext) {
        ProfileAvatarProcessor(context.applicationContext)
    }
    var isAvatarProcessing by remember(state.userId) { mutableStateOf(false) }

    LaunchedEffect(userId, defaultDisplayName, isOffline) {
        viewModel.bindUser(
            userId = userId,
            defaultDisplayName = defaultDisplayName,
            isOffline = isOffline,
        )
    }

    LaunchedEffect(viewModel, snackbarHostState) {
        viewModel.events.collect { event ->
            when (event) {
                is ProfileUiEvent.ShowMessage ->
                    snackbarHostState.showSnackbar(event.message)
            }
        }
    }

    val avatarCropper = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        when (result.resultCode) {
            Activity.RESULT_OK -> {
                val croppedUri = result.data?.let(UCrop::getOutput)
                if (croppedUri == null) {
                    coroutineScope.launch {
                        snackbarHostState.showSnackbar("Unable to crop the selected image.")
                    }
                    return@rememberLauncherForActivityResult
                }

                coroutineScope.launch {
                    isAvatarProcessing = true
                    try {
                        viewModel.selectAvatar(avatarProcessor.process(croppedUri))
                    } catch (error: ProfileAvatarProcessingException) {
                        snackbarHostState.showSnackbar(
                            error.message ?: "Unable to process the cropped image.",
                        )
                    } catch (_: Throwable) {
                        snackbarHostState.showSnackbar(
                            "Unable to process the cropped image.",
                        )
                    } finally {
                        isAvatarProcessing = false
                    }
                }
            }

            UCrop.RESULT_ERROR -> {
                val message = result.data
                    ?.let(UCrop::getError)
                    ?.message
                    ?: "Unable to crop the selected image."
                coroutineScope.launch {
                    snackbarHostState.showSnackbar(message)
                }
            }
        }
    }

    val avatarPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult

        runCatching {
            profileAvatarCropIntent(
                context = context,
                sourceUri = uri,
            )
        }.onSuccess { intent ->
            avatarCropper.launch(intent)
        }.onFailure {
            coroutineScope.launch {
                snackbarHostState.showSnackbar(
                    "Unable to open the selected image for cropping.",
                )
            }
        }
    }

    BackHandler(enabled = state.editor != null) {
        viewModel.requestCancelEdit()
    }

    val avatarModel = when (val avatarChange = state.editor?.avatarChange) {
        is ProfileAvatarChange.Replace -> avatarChange.avatar.previewUri
        ProfileAvatarChange.Remove -> null
        ProfileAvatarChange.Unchanged,
        null,
            -> viewModel.avatarUrl(state.profile?.avatarPath)
    }

    val avatarFallbackText = state.editor?.draft?.displayName
        ?.takeIf { it.isNotBlank() }
        ?: state.editor?.draft?.username?.takeIf { it.isNotBlank() }
        ?: state.profile?.displayName?.takeIf { it.isNotBlank() }
        ?: state.profile?.username
        ?: defaultDisplayName
        ?: "Y"

    ProfileScreen(
        state = state,
        avatarModel = avatarModel,
        avatarFallbackText = avatarFallbackText,
        accountDisplayName = defaultDisplayName,
        accountEmail = email,
        isAvatarProcessing = isAvatarProcessing,
        snackbarHostState = snackbarHostState,
        onRefresh = viewModel::refresh,
        onCreate = viewModel::beginCreate,
        onEdit = viewModel::beginEdit,
        onCancelEdit = viewModel::requestCancelEdit,
        onSave = viewModel::save,
        onUsernameChange = viewModel::updateUsername,
        onDisplayNameChange = viewModel::updateDisplayName,
        onBioChange = viewModel::updateBio,
        onWebsiteChange = viewModel::updateWebsiteUrl,
        onPickAvatar = {
            avatarPicker.launch(
                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
            )
        },
        onRemoveAvatar = viewModel::removeAvatar,
        onWebsiteClick = { website ->
            runCatching {
                context.startActivity(
                    Intent(
                        Intent.ACTION_VIEW,
                        resolveExternalUrl(website).toUri(),
                    ),
                )
            }
        },
        onRequestDelete = viewModel::requestDeleteProfile,
        onDismissDelete = viewModel::dismissDeleteConfirmation,
        onConfirmDelete = viewModel::confirmDeleteProfile,
        onDismissDiscard = viewModel::dismissDiscardConfirmation,
        onConfirmDiscard = viewModel::confirmDiscardEdit,
        onSettingsClick = onSettingsClick,
        modifier = modifier,
    )
}
