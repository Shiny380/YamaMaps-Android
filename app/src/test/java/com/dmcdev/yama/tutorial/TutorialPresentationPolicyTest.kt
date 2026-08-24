package com.dmcdev.yama.tutorial

import org.junit.Assert.assertEquals
import org.junit.Test

class TutorialPresentationPolicyTest {

    @Test
    fun resolveTutorialPresentationDecision_hidesWithoutSession() {
        assertEquals(
            TutorialPresentationDecision.HIDE,
            resolveTutorialPresentationDecision(
                hasActiveTutorial = false,
                targetAvailable = true,
                hasBlockingPresentation = false,
            ),
        )
    }

    @Test
    fun resolveTutorialPresentationDecision_waitsForMissingTargetAndPausesForModal() {
        assertEquals(
            TutorialPresentationDecision.WAITING_FOR_TARGET,
            resolveTutorialPresentationDecision(
                hasActiveTutorial = true,
                targetAvailable = false,
                hasBlockingPresentation = false,
            ),
        )
        assertEquals(
            TutorialPresentationDecision.PAUSE,
            resolveTutorialPresentationDecision(
                hasActiveTutorial = true,
                targetAvailable = true,
                hasBlockingPresentation = true,
            ),
        )
    }

    @Test
    fun resolveTutorialPresentationDecision_showsOnlyWhenUnblockedAndTargetAvailable() {
        assertEquals(
            TutorialPresentationDecision.SHOW,
            resolveTutorialPresentationDecision(
                hasActiveTutorial = true,
                targetAvailable = true,
                hasBlockingPresentation = false,
            ),
        )
    }
}
