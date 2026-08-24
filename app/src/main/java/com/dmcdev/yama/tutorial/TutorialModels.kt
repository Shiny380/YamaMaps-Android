package com.dmcdev.yama.tutorial

@JvmInline
value class TutorialId(val value: String) {
    init {
        require(value.isNotBlank()) { "Tutorial ID must not be blank." }
    }
}

@JvmInline
value class TutorialTargetId(val value: String) {
    init {
        require(value.isNotBlank()) { "Tutorial target ID must not be blank." }
    }
}

enum class TutorialRoute {
    MAP,
    MAIN_MENU,
    PLAN,
}

enum class TutorialCardPlacement {
    ABOVE,
    BELOW,
    START,
    END,
    AUTOMATIC,
}

enum class TutorialStepInteraction {
    BLOCKED,
    ALLOW_TARGET_TAP,
}

enum class TutorialStepPresentation {
    SPOTLIGHT,
    CARD_ONLY,
}

data class TutorialStep(
    val targetId: TutorialTargetId?,
    val title: String,
    val body: String,
    val placement: TutorialCardPlacement = TutorialCardPlacement.AUTOMATIC,
    val presentation: TutorialStepPresentation = TutorialStepPresentation.SPOTLIGHT,
    val interaction: TutorialStepInteraction = TutorialStepInteraction.BLOCKED,
    val advancesOnTargetTap: Boolean = false,
) {
    val allowsTargetTap: Boolean
        get() = interaction == TutorialStepInteraction.ALLOW_TARGET_TAP || advancesOnTargetTap

    init {
        require(title.isNotBlank()) { "Tutorial step title must not be blank." }
        require(body.isNotBlank()) { "Tutorial step body must not be blank." }
        require(presentation == TutorialStepPresentation.CARD_ONLY || targetId != null) {
            "Spotlight tutorial steps require a target."
        }
        require(!advancesOnTargetTap || targetId != null) {
            "Target-tap tutorial steps require a target."
        }
        require(
            presentation != TutorialStepPresentation.CARD_ONLY ||
                    (interaction == TutorialStepInteraction.BLOCKED && !advancesOnTargetTap)
        ) {
            "Card-only tutorial steps cannot allow target taps."
        }
    }
}

data class TutorialDefinition(
    val id: TutorialId,
    val route: TutorialRoute,
    val steps: List<TutorialStep>,
) {
    init {
        require(steps.isNotEmpty()) { "Tutorial must contain at least one step." }
    }
}
