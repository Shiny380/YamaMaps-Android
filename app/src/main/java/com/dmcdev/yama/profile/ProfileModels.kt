package com.dmcdev.yama.profile

internal data class UserProfile(
    val id: String,
    val username: String,
    val displayName: String?,
    val avatarPath: String?,
    val bio: String?,
    val websiteUrl: String?,
)

internal data class ProfileDraft(
    val username: String = "",
    val displayName: String = "",
    val bio: String = "",
    val websiteUrl: String = "",
)

internal data class ProfileFieldErrors(
    val username: String? = null,
    val displayName: String? = null,
    val bio: String? = null,
    val websiteUrl: String? = null,
) {
    val isValid: Boolean
        get() = username == null &&
                displayName == null &&
                bio == null &&
                websiteUrl == null
}

internal data class ProcessedProfileAvatar(
    val bytes: ByteArray,
    val mimeType: String,
    val fileExtension: String,
    val previewUri: String,
) {
    override fun equals(other: Any?): Boolean =
        other is ProcessedProfileAvatar &&
                bytes.contentEquals(other.bytes) &&
                mimeType == other.mimeType &&
                fileExtension == other.fileExtension &&
                previewUri == other.previewUri

    override fun hashCode(): Int {
        var result = bytes.contentHashCode()
        result = 31 * result + mimeType.hashCode()
        result = 31 * result + fileExtension.hashCode()
        result = 31 * result + previewUri.hashCode()
        return result
    }
}

internal sealed interface ProfileAvatarChange {
    data object Unchanged : ProfileAvatarChange
    data object Remove : ProfileAvatarChange
    data class Replace(val avatar: ProcessedProfileAvatar) : ProfileAvatarChange
}

internal enum class ProfileEditorMode {
    CREATE,
    EDIT,
}

internal data class ProfileEditorState(
    val mode: ProfileEditorMode,
    val initialDraft: ProfileDraft,
    val draft: ProfileDraft,
    val fieldErrors: ProfileFieldErrors = ProfileFieldErrors(),
    val avatarChange: ProfileAvatarChange = ProfileAvatarChange.Unchanged,
    val isSaving: Boolean = false,
    val saveErrorMessage: String? = null,
) {
    val hasChanges: Boolean
        get() = draft != initialDraft || avatarChange != ProfileAvatarChange.Unchanged
}

internal fun UserProfile.toDraft(): ProfileDraft = ProfileDraft(
    username = username,
    displayName = displayName.orEmpty(),
    bio = bio.orEmpty(),
    websiteUrl = websiteUrl.orEmpty(),
)
