package com.dmcdev.yama.profile

internal const val PROFILE_USERNAME_MIN_LENGTH = 3
internal const val PROFILE_USERNAME_MAX_LENGTH = 30
internal const val PROFILE_DISPLAY_NAME_MAX_LENGTH = 50
internal const val PROFILE_BIO_MAX_LENGTH = 250
internal const val PROFILE_WEBSITE_MAX_LENGTH = 250

private val PROFILE_USERNAME_REGEX = Regex("^[a-z0-9_]{3,30}$")

internal fun normalizeProfileUsernameInput(value: String): String =
    value
        .lowercase()
        .filter { character ->
            character in 'a'..'z' || character in '0'..'9' || character == '_'
        }
        .take(PROFILE_USERNAME_MAX_LENGTH)

internal fun validateProfileDraft(draft: ProfileDraft): ProfileFieldErrors {
    val username = draft.username.trim()
    val usernameError = when {
        username.length < PROFILE_USERNAME_MIN_LENGTH ->
            "Username must be at least $PROFILE_USERNAME_MIN_LENGTH characters."

        username.length > PROFILE_USERNAME_MAX_LENGTH ->
            "Username must be at most $PROFILE_USERNAME_MAX_LENGTH characters."

        !PROFILE_USERNAME_REGEX.matches(username) ->
            "Use lowercase letters, numbers and underscores only."

        else -> null
    }

    return ProfileFieldErrors(
        username = usernameError,
        displayName = maxLengthError(
            value = draft.displayName,
            maxLength = PROFILE_DISPLAY_NAME_MAX_LENGTH,
            label = "Display name",
        ),
        bio = maxLengthError(
            value = draft.bio,
            maxLength = PROFILE_BIO_MAX_LENGTH,
            label = "Bio",
        ),
        websiteUrl = maxLengthError(
            value = draft.websiteUrl,
            maxLength = PROFILE_WEBSITE_MAX_LENGTH,
            label = "Website",
        ),
    )
}

internal fun normalizedProfileDraft(draft: ProfileDraft): ProfileDraft = ProfileDraft(
    username = draft.username.trim().lowercase(),
    displayName = draft.displayName.trim(),
    bio = draft.bio.trim(),
    websiteUrl = draft.websiteUrl.trim(),
)

internal fun String.profileNullIfBlank(): String? = trim().takeIf { it.isNotEmpty() }

internal fun profileCharacterCount(value: String): Int =
    value.codePointCount(0, value.length)

private fun maxLengthError(
    value: String,
    maxLength: Int,
    label: String,
): String? = if (profileCharacterCount(value) > maxLength) {
    "$label must be at most $maxLength characters."
} else {
    null
}
