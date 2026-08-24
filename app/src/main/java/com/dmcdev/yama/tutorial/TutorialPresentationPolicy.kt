package com.dmcdev.yama.tutorial

enum class TutorialPresentationDecision {
    SHOW,
    WAITING_FOR_TARGET,
    PAUSE,
    HIDE,
}

data class TutorialBlockingPresentations(
    val hasExternalFileConfirmation: Boolean = false,
    val hasCanvasCloseDialog: Boolean = false,
    val hasCanvasSaveDialog: Boolean = false,
    val hasAlert: Boolean = false,
    val hasSheet: Boolean = false,
) {
    val hasBlockingPresentation: Boolean
        get() = hasExternalFileConfirmation ||
                hasCanvasCloseDialog ||
                hasCanvasSaveDialog ||
                hasAlert ||
                hasSheet
}

internal fun resolveTutorialPresentationDecision(
    hasActiveTutorial: Boolean,
    targetAvailable: Boolean,
    hasBlockingPresentation: Boolean,
): TutorialPresentationDecision {
    if (!hasActiveTutorial) return TutorialPresentationDecision.HIDE
    if (hasBlockingPresentation) return TutorialPresentationDecision.PAUSE
    if (!targetAvailable) return TutorialPresentationDecision.WAITING_FOR_TARGET
    return TutorialPresentationDecision.SHOW
}
