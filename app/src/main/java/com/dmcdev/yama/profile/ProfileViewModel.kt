package com.dmcdev.yama.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

internal data class ProfileUiState(
    val userId: String? = null,
    val defaultDisplayName: String? = null,
    val profile: UserProfile? = null,
    val isProfileKnown: Boolean = false,
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val isOffline: Boolean = false,
    val loadErrorMessage: String? = null,
    val editor: ProfileEditorState? = null,
    val isDeleting: Boolean = false,
    val showDeleteConfirmation: Boolean = false,
    val showDiscardConfirmation: Boolean = false,
)

internal sealed interface ProfileUiEvent {
    data class ShowMessage(val message: String) : ProfileUiEvent
}

internal class ProfileViewModel(
    private val repository: ProfileDataRepository,
) : ViewModel() {
    private val _uiState = MutableStateFlow(ProfileUiState())
    val uiState: StateFlow<ProfileUiState> = _uiState.asStateFlow()

    private val _events = MutableSharedFlow<ProfileUiEvent>(extraBufferCapacity = 4)
    val events: SharedFlow<ProfileUiEvent> = _events.asSharedFlow()

    fun bindUser(
        userId: String?,
        defaultDisplayName: String?,
        isOffline: Boolean,
    ) {
        val normalizedUserId = userId?.trim()?.takeIf { it.isNotEmpty() }
        if (normalizedUserId == null) {
            _uiState.value = ProfileUiState(
                isLoading = false,
                isOffline = isOffline,
                loadErrorMessage = "Profile is unavailable without a signed-in account.",
            )
            return
        }

        val current = _uiState.value
        if (current.userId == normalizedUserId) {
            val wasOffline = current.isOffline
            _uiState.update {
                it.copy(
                    defaultDisplayName = defaultDisplayName,
                    isOffline = isOffline,
                )
            }
            if (wasOffline && !isOffline && _uiState.value.editor == null) {
                refresh()
            }
            return
        }

        _uiState.value = ProfileUiState(
            userId = normalizedUserId,
            defaultDisplayName = defaultDisplayName,
            isOffline = isOffline,
            isLoading = true,
        )
        viewModelScope.launch {
            val cachedState = runCatching {
                repository.loadCached(normalizedUserId)
            }.getOrDefault(CachedProfileState.Unknown)

            if (_uiState.value.userId != normalizedUserId) return@launch
            applyCachedState(cachedState)

            if (_uiState.value.isOffline) {
                _uiState.update { state ->
                    state.copy(
                        isLoading = false,
                        loadErrorMessage = if (
                            cachedState == CachedProfileState.Unknown
                        ) {
                            "Profile is unavailable while offline."
                        } else {
                            null
                        },
                    )
                }
            } else {
                refreshInternal(
                    userId = normalizedUserId,
                    showFailureMessage = false,
                )
            }
        }
    }

    fun refresh() {
        val state = _uiState.value
        val userId = state.userId ?: return
        if (
            state.isOffline ||
            state.isRefreshing ||
            state.editor != null
        ) {
            return
        }
        viewModelScope.launch {
            refreshInternal(
                userId = userId,
                showFailureMessage = true,
            )
        }
    }

    fun beginCreate() {
        val state = _uiState.value
        if (state.isOffline || !state.isProfileKnown || state.profile != null) return
        val draft = ProfileDraft(
            displayName = state.defaultDisplayName.orEmpty(),
        )
        _uiState.update {
            it.copy(
                editor = ProfileEditorState(
                    mode = ProfileEditorMode.CREATE,
                    initialDraft = draft,
                    draft = draft,
                ),
                loadErrorMessage = null,
            )
        }
    }

    fun beginEdit() {
        val state = _uiState.value
        val profile = state.profile ?: return
        if (state.isOffline) return
        val draft = profile.toDraft()
        _uiState.update {
            it.copy(
                editor = ProfileEditorState(
                    mode = ProfileEditorMode.EDIT,
                    initialDraft = draft,
                    draft = draft,
                ),
            )
        }
    }

    fun requestCancelEdit() {
        val editor = _uiState.value.editor ?: return
        if (editor.isSaving) return
        if (editor.hasChanges) {
            _uiState.update { it.copy(showDiscardConfirmation = true) }
        } else {
            _uiState.update { it.copy(editor = null) }
        }
    }

    fun dismissDiscardConfirmation() {
        _uiState.update { it.copy(showDiscardConfirmation = false) }
    }

    fun confirmDiscardEdit() {
        _uiState.update {
            it.copy(
                editor = null,
                showDiscardConfirmation = false,
            )
        }
    }

    fun updateUsername(value: String) {
        updateEditableEditor { editor ->
            editor.copy(
                draft = editor.draft.copy(
                    username = normalizeProfileUsernameInput(value),
                ),
                fieldErrors = editor.fieldErrors.copy(username = null),
                saveErrorMessage = null,
            )
        }
    }

    fun updateDisplayName(value: String) {
        updateEditableEditor { editor ->
            editor.copy(
                draft = editor.draft.copy(displayName = value),
                fieldErrors = editor.fieldErrors.copy(displayName = null),
                saveErrorMessage = null,
            )
        }
    }

    fun updateBio(value: String) {
        updateEditableEditor { editor ->
            editor.copy(
                draft = editor.draft.copy(bio = value),
                fieldErrors = editor.fieldErrors.copy(bio = null),
                saveErrorMessage = null,
            )
        }
    }

    fun updateWebsiteUrl(value: String) {
        updateEditableEditor { editor ->
            editor.copy(
                draft = editor.draft.copy(websiteUrl = value),
                fieldErrors = editor.fieldErrors.copy(websiteUrl = null),
                saveErrorMessage = null,
            )
        }
    }

    fun selectAvatar(avatar: ProcessedProfileAvatar) {
        updateEditableEditor { editor ->
            editor.copy(
                avatarChange = ProfileAvatarChange.Replace(avatar),
                saveErrorMessage = null,
            )
        }
    }

    fun removeAvatar() {
        val state = _uiState.value
        val existingAvatar = state.profile?.avatarPath
        updateEditableEditor { editor ->
            editor.copy(
                avatarChange = if (existingAvatar == null) {
                    ProfileAvatarChange.Unchanged
                } else {
                    ProfileAvatarChange.Remove
                },
                saveErrorMessage = null,
            )
        }
    }

    fun save() {
        val state = _uiState.value
        val userId = state.userId ?: return
        val editor = state.editor ?: return
        if (editor.isSaving) return

        if (state.isOffline) {
            updateEditor {
                it.copy(saveErrorMessage = "Profile editing requires a connection.")
            }
            return
        }

        val errors = validateProfileDraft(editor.draft)
        if (!errors.isValid) {
            updateEditor {
                it.copy(
                    fieldErrors = errors,
                    saveErrorMessage = null,
                )
            }
            return
        }

        _uiState.update {
            it.copy(
                editor = editor.copy(
                    isSaving = true,
                    fieldErrors = ProfileFieldErrors(),
                    saveErrorMessage = null,
                ),
            )
        }

        viewModelScope.launch {
            try {
                val savedProfile = when (editor.mode) {
                    ProfileEditorMode.CREATE -> repository.createProfile(
                        userId = userId,
                        draft = editor.draft,
                        avatarChange = editor.avatarChange,
                    )

                    ProfileEditorMode.EDIT -> {
                        val profile = _uiState.value.profile
                            ?: error("Existing profile is required for edit mode.")
                        repository.updateProfile(
                            profile = profile,
                            draft = editor.draft,
                            avatarChange = editor.avatarChange,
                        )
                    }
                }

                if (_uiState.value.userId != userId) return@launch
                _uiState.update {
                    it.copy(
                        profile = savedProfile,
                        isProfileKnown = true,
                        isLoading = false,
                        editor = null,
                        showDiscardConfirmation = false,
                        loadErrorMessage = null,
                    )
                }
                _events.tryEmit(
                    ProfileUiEvent.ShowMessage(
                        if (editor.mode == ProfileEditorMode.CREATE) {
                            "Profile created."
                        } else {
                            "Profile updated."
                        },
                    ),
                )
            } catch (error: Throwable) {
                if (_uiState.value.userId != userId) return@launch
                handleSaveFailure(error)
            }
        }
    }

    fun requestDeleteProfile() {
        val state = _uiState.value
        if (state.profile == null || state.isOffline || state.isDeleting) return
        _uiState.update { it.copy(showDeleteConfirmation = true) }
    }

    fun dismissDeleteConfirmation() {
        _uiState.update { it.copy(showDeleteConfirmation = false) }
    }

    fun confirmDeleteProfile() {
        val state = _uiState.value
        val profile = state.profile ?: return
        if (state.isOffline || state.isDeleting) return

        _uiState.update {
            it.copy(
                showDeleteConfirmation = false,
                isDeleting = true,
            )
        }
        viewModelScope.launch {
            try {
                repository.deleteProfile(profile)
                if (_uiState.value.userId != profile.id) return@launch
                _uiState.update {
                    it.copy(
                        profile = null,
                        isProfileKnown = true,
                        isDeleting = false,
                        editor = null,
                        loadErrorMessage = null,
                    )
                }
                _events.tryEmit(ProfileUiEvent.ShowMessage("Profile deleted."))
            } catch (error: Throwable) {
                if (_uiState.value.userId != profile.id) return@launch
                _uiState.update { it.copy(isDeleting = false) }
                _events.tryEmit(
                    ProfileUiEvent.ShowMessage(
                        "Unable to delete profile. Check your connection and try again.",
                    ),
                )
            }
        }
    }

    fun avatarUrl(path: String?): String? = repository.avatarUrl(path)

    private suspend fun refreshInternal(
        userId: String,
        showFailureMessage: Boolean,
    ) {
        val before = _uiState.value
        _uiState.update {
            it.copy(
                isLoading = !it.isProfileKnown,
                isRefreshing = it.isProfileKnown,
                loadErrorMessage = null,
            )
        }

        try {
            val profile = repository.refresh(userId)
            if (_uiState.value.userId != userId) return
            _uiState.update {
                it.copy(
                    profile = profile,
                    isProfileKnown = true,
                    isLoading = false,
                    isRefreshing = false,
                    loadErrorMessage = null,
                )
            }
        } catch (error: Throwable) {
            if (_uiState.value.userId != userId) return
            _uiState.update {
                it.copy(
                    isLoading = false,
                    isRefreshing = false,
                    loadErrorMessage = if (before.isProfileKnown) {
                        null
                    } else {
                        "Unable to load profile. Check your connection and try again."
                    },
                )
            }
            if (showFailureMessage || before.isProfileKnown) {
                _events.tryEmit(
                    ProfileUiEvent.ShowMessage(
                        "Unable to refresh profile. Check your connection and try again.",
                    ),
                )
            }
        }
    }

    private fun applyCachedState(cachedState: CachedProfileState) {
        _uiState.update { state ->
            when (cachedState) {
                CachedProfileState.Unknown -> state
                CachedProfileState.NoProfile -> state.copy(
                    profile = null,
                    isProfileKnown = true,
                    isLoading = false,
                    loadErrorMessage = null,
                )

                is CachedProfileState.Profile -> state.copy(
                    profile = cachedState.profile,
                    isProfileKnown = true,
                    isLoading = false,
                    loadErrorMessage = null,
                )
            }
        }
    }

    private fun handleSaveFailure(error: Throwable) {
        updateEditor { editor ->
            when (error) {
                is ProfileRepositoryException.UsernameTaken -> editor.copy(
                    isSaving = false,
                    fieldErrors = editor.fieldErrors.copy(username = error.message),
                )

                is ProfileRepositoryException.ReservedUsername -> editor.copy(
                    isSaving = false,
                    fieldErrors = editor.fieldErrors.copy(username = error.message),
                )

                is ProfileRepositoryException.ProfileAlreadyExists -> editor.copy(
                    isSaving = false,
                    saveErrorMessage = error.message,
                )

                is ProfileRepositoryException.InvalidProfile -> editor.copy(
                    isSaving = false,
                    saveErrorMessage = error.message,
                )

                else -> editor.copy(
                    isSaving = false,
                    saveErrorMessage =
                        "Unable to save profile. Check your connection and try again.",
                )
            }
        }
    }

    private fun updateEditableEditor(
        transform: (ProfileEditorState) -> ProfileEditorState,
    ) {
        _uiState.update { state ->
            val editor = state.editor ?: return@update state
            if (state.isOffline || state.isDeleting || editor.isSaving) {
                return@update state
            }
            state.copy(editor = transform(editor))
        }
    }

    private fun updateEditor(
        transform: (ProfileEditorState) -> ProfileEditorState,
    ) {
        _uiState.update { state ->
            val editor = state.editor ?: return@update state
            state.copy(editor = transform(editor))
        }
    }

    companion object {
        fun factory(repository: ProfileDataRepository): ViewModelProvider.Factory =
            viewModelFactory {
                initializer {
                    ProfileViewModel(repository)
                }
            }
    }
}
