package com.dmcdev.yama.tutorial

import org.junit.Assert.assertThrows
import org.junit.Test

class TutorialModelsTest {

    @Test
    fun tutorialId_rejectsBlankValue() {
        assertThrows(IllegalArgumentException::class.java) { TutorialId(" ") }
    }

    @Test
    fun tutorialDefinition_rejectsEmptySteps() {
        assertThrows(IllegalArgumentException::class.java) {
            TutorialDefinition(
                id = TutorialId("test"),
                route = TutorialRoute.MAP,
                steps = emptyList(),
            )
        }
    }

    @Test
    fun tutorialStep_rejectsSpotlightWithoutTarget() {
        assertThrows(IllegalArgumentException::class.java) {
            TutorialStep(
                targetId = null,
                title = "Title",
                body = "Body",
            )
        }
    }

    @Test
    fun tutorialStep_rejectsTargetTapForCardOnlyPresentation() {
        assertThrows(IllegalArgumentException::class.java) {
            TutorialStep(
                targetId = TutorialTargetId("target"),
                title = "Title",
                body = "Body",
                presentation = TutorialStepPresentation.CARD_ONLY,
                interaction = TutorialStepInteraction.ALLOW_TARGET_TAP,
            )
        }
    }

    @Test
    fun tutorialStep_rejectsBlankCopy() {
        assertThrows(IllegalArgumentException::class.java) {
            TutorialStep(
                targetId = TutorialTargetId("target"),
                title = "Title",
                body = " ",
            )
        }
    }
}
