package com.dmcdev.yama.map.screen

internal data class EntityInfoEditorConfig(
    val confirmLabel: String,
    val requiresNonBlankTitle: Boolean,
)

internal fun hasEntityInfoChanges(
    originalTitle: String,
    originalNotes: String,
    currentTitle: String,
    currentNotes: String,
    normalizeNotes: (String) -> String = { it },
): Boolean = normalizeEntityInfoTitle(originalTitle) != normalizeEntityInfoTitle(currentTitle) ||
        normalizeNotes(originalNotes) != normalizeNotes(currentNotes)

internal fun canConfirmEntityInfo(
    config: EntityInfoEditorConfig?,
    title: String,
): Boolean = when {
    config == null -> false
    config.requiresNonBlankTitle -> title.trim().isNotEmpty()
    else -> true
}

private fun normalizeEntityInfoTitle(value: String): String = value.trim()
