package com.dmcdev.yama.tutorial

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class TutorialCoordinatorTest {

    @Test
    fun startIfEligible_requiresMatchingRouteAndFirstTarget() = runBlocking {
        val target = TutorialTargetId("dock")
        val definition = definition(listOf(target))
        val coordinator = TutorialCoordinator(FakeTutorialProgressStore())

        assertFalse(
            coordinator.startIfEligible(
                definition,
                "user",
                TutorialRoute.MAIN_MENU,
                setOf(target),
                TutorialBlockingPresentations(),
            ),
        )
        assertFalse(
            coordinator.startIfEligible(
                definition,
                "user",
                TutorialRoute.MAP,
                emptySet(),
                TutorialBlockingPresentations(),
            ),
        )
        assertTrue(
            coordinator.startIfEligible(
                definition,
                "user",
                TutorialRoute.MAP,
                setOf(target),
                TutorialBlockingPresentations(),
            ),
        )
        assertEquals(TutorialPresentationDecision.SHOW, coordinator.presentationDecision)
    }

    @Test
    fun startIfEligible_startsCardOnlyStepWithoutTarget() = runBlocking {
        val definition = TutorialDefinition(
            id = TutorialId("card_only"),
            route = TutorialRoute.MAP,
            steps = listOf(
                TutorialStep(
                    targetId = null,
                    title = "Title",
                    body = "Body",
                    presentation = TutorialStepPresentation.CARD_ONLY,
                ),
            ),
        )
        val coordinator = TutorialCoordinator(FakeTutorialProgressStore())

        assertTrue(
            coordinator.startIfEligible(
                definition,
                "user",
                TutorialRoute.MAP,
                emptySet(),
                TutorialBlockingPresentations(),
            ),
        )
        assertEquals(TutorialPresentationDecision.SHOW, coordinator.presentationDecision)
    }

    @Test
    fun startIfEligible_resumesSavedStepWhenItsTargetIsAvailable() = runBlocking {
        val first = TutorialTargetId("first")
        val second = TutorialTargetId("second")
        val definition = definition(listOf(first, second))
        val store = FakeTutorialProgressStore()
        store.saveStep("user", definition.id, 1)
        val coordinator = TutorialCoordinator(store)

        assertTrue(
            coordinator.startIfEligible(
                definition,
                "user",
                TutorialRoute.MAP,
                setOf(second),
                TutorialBlockingPresentations(),
            ),
        )
        assertEquals(1, coordinator.currentStepIndex)
    }

    @Test
    fun startIfEligible_doesNotStartCompletedTutorial() = runBlocking {
        val target = TutorialTargetId("dock")
        val definition = definition(listOf(target))
        val store = FakeTutorialProgressStore()
        store.markCompleted("user", definition.id)
        val coordinator = TutorialCoordinator(store)

        assertFalse(
            coordinator.startIfEligible(
                definition,
                "user",
                TutorialRoute.MAP,
                setOf(target),
                TutorialBlockingPresentations(),
            ),
        )
        assertNull(coordinator.activeDefinition)
    }

    @Test
    fun updatePresentation_pausesForModalAndResumesWhenCleared() = runBlocking {
        val target = TutorialTargetId("dock")
        val coordinator = TutorialCoordinator(FakeTutorialProgressStore())
        coordinator.startIfEligible(
            definition(listOf(target)),
            "user",
            TutorialRoute.MAP,
            setOf(target),
            TutorialBlockingPresentations(),
        )

        coordinator.updatePresentation(
            TutorialRoute.MAP,
            setOf(target),
            TutorialBlockingPresentations(hasAlert = true),
        )
        assertEquals(TutorialPresentationDecision.PAUSE, coordinator.presentationDecision)

        coordinator.updatePresentation(
            TutorialRoute.MAP,
            setOf(target),
            TutorialBlockingPresentations(),
        )
        assertEquals(TutorialPresentationDecision.SHOW, coordinator.presentationDecision)
    }

    @Test
    fun updatePresentation_dismissesWhenRouteChanges() = runBlocking {
        val target = TutorialTargetId("dock")
        val coordinator = TutorialCoordinator(FakeTutorialProgressStore())
        coordinator.startIfEligible(
            definition(listOf(target)),
            "user",
            TutorialRoute.MAP,
            setOf(target),
            TutorialBlockingPresentations(),
        )

        coordinator.updatePresentation(
            TutorialRoute.MAIN_MENU,
            setOf(target),
            TutorialBlockingPresentations(),
        )

        assertNull(coordinator.activeDefinition)
        assertEquals(TutorialPresentationDecision.HIDE, coordinator.presentationDecision)
    }

    @Test
    fun nextAndBack_requireDestinationTargetAvailability() = runBlocking {
        val first = TutorialTargetId("first")
        val second = TutorialTargetId("second")
        val coordinator = TutorialCoordinator(FakeTutorialProgressStore())
        coordinator.startIfEligible(
            definition(listOf(first, second)),
            "user",
            TutorialRoute.MAP,
            setOf(first),
            TutorialBlockingPresentations(),
        )

        assertFalse(coordinator.next())
        coordinator.updatePresentation(
            TutorialRoute.MAP,
            setOf(first, second),
            TutorialBlockingPresentations(),
        )
        assertTrue(coordinator.next())
        assertEquals(1, coordinator.currentStepIndex)
        assertTrue(coordinator.back())
        assertEquals(0, coordinator.currentStepIndex)
    }

    @Test
    fun onTargetTap_advancesMatchingOptInStepAndCompletesFinalStep() = runBlocking {
        val first = TutorialTargetId("first")
        val second = TutorialTargetId("second")
        val coordinator = TutorialCoordinator(FakeTutorialProgressStore())
        coordinator.startIfEligible(
            definition(listOf(first, second), advancesOnTargetTap = true),
            "user",
            TutorialRoute.MAP,
            setOf(first),
            TutorialBlockingPresentations(),
        )

        assertEquals(
            TutorialTargetTapResult.IGNORED,
            coordinator.onTargetTap(TutorialTargetId("other"))
        )
        assertEquals(TutorialTargetTapResult.ADVANCED, coordinator.onTargetTap(first))
        assertEquals(1, coordinator.currentStepIndex)
        assertEquals(
            TutorialPresentationDecision.WAITING_FOR_TARGET,
            coordinator.presentationDecision
        )
        coordinator.updatePresentation(
            TutorialRoute.MAP,
            setOf(second),
            TutorialBlockingPresentations(),
        )
        assertEquals(TutorialPresentationDecision.SHOW, coordinator.presentationDecision)
        assertEquals(TutorialTargetTapResult.COMPLETE, coordinator.onTargetTap(second))
        assertEquals(1, coordinator.currentStepIndex)
    }

    @Test
    fun back_movesToUnavailablePreviousTargetAndWaits() = runBlocking {
        val first = TutorialTargetId("first")
        val second = TutorialTargetId("second")
        val coordinator = TutorialCoordinator(FakeTutorialProgressStore())
        coordinator.startIfEligible(
            definition(listOf(first, second), advancesOnTargetTap = true),
            "user",
            TutorialRoute.MAP,
            setOf(first),
            TutorialBlockingPresentations(),
        )
        coordinator.onTargetTap(first)
        coordinator.updatePresentation(
            TutorialRoute.MAP,
            setOf(second),
            TutorialBlockingPresentations(),
        )

        assertTrue(coordinator.back())
        assertEquals(0, coordinator.currentStepIndex)
        assertEquals(
            TutorialPresentationDecision.WAITING_FOR_TARGET,
            coordinator.presentationDecision
        )
    }

    @Test
    fun onTargetTap_ignoresStepWithoutOptIn() = runBlocking {
        val target = TutorialTargetId("target")
        val coordinator = TutorialCoordinator(FakeTutorialProgressStore())
        coordinator.startIfEligible(
            definition(listOf(target)),
            "user",
            TutorialRoute.MAP,
            setOf(target),
            TutorialBlockingPresentations(),
        )

        assertEquals(TutorialTargetTapResult.IGNORED, coordinator.onTargetTap(target))
    }

    @Test
    fun reset_allowsTutorialToStartAgain() = runBlocking {
        val target = TutorialTargetId("dock")
        val definition = definition(listOf(target))
        val store = FakeTutorialProgressStore()
        store.markCompleted("user", definition.id)
        val coordinator = TutorialCoordinator(store)

        assertFalse(
            coordinator.startIfEligible(
                definition,
                "user",
                TutorialRoute.MAP,
                setOf(target),
                TutorialBlockingPresentations(),
            ),
        )
        coordinator.reset("user", definition.id)

        assertTrue(
            coordinator.startIfEligible(
                definition,
                "user",
                TutorialRoute.MAP,
                setOf(target),
                TutorialBlockingPresentations(),
            ),
        )
    }

    @Test
    fun complete_persistsThenDismisses() = runBlocking {
        val target = TutorialTargetId("dock")
        val store = FakeTutorialProgressStore()
        val definition = definition(listOf(target))
        val coordinator = TutorialCoordinator(store)
        coordinator.startIfEligible(
            definition,
            "user",
            TutorialRoute.MAP,
            setOf(target),
            TutorialBlockingPresentations(),
        )

        assertTrue(coordinator.complete().isSuccess)
        assertTrue(store.hasCompleted("user", definition.id))
        assertNull(coordinator.activeDefinition)
    }

    @Test
    fun complete_propagatesCoroutineCancellation() {
        val target = TutorialTargetId("dock")
        val coordinator = TutorialCoordinator(
            object : TutorialProgressStore {
                override suspend fun hasCompleted(userId: String, tutorialId: TutorialId) = false

                override suspend fun markCompleted(userId: String, tutorialId: TutorialId) {
                    throw CancellationException("cancelled")
                }

                override suspend fun loadStep(userId: String, tutorialId: TutorialId): Int? = null

                override suspend fun saveStep(
                    userId: String,
                    tutorialId: TutorialId,
                    stepIndex: Int
                ) = Unit

                override suspend fun reset(userId: String, tutorialId: TutorialId) = Unit
            },
        )
        runBlocking {
            coordinator.startIfEligible(
                definition(listOf(target)),
                "user",
                TutorialRoute.MAP,
                setOf(target),
                TutorialBlockingPresentations(),
            )
        }

        assertThrows(CancellationException::class.java) {
            runBlocking { coordinator.complete() }
        }
        assertEquals(TutorialPresentationDecision.SHOW, coordinator.presentationDecision)
        assertFalse(coordinator.isPersistingCompletion)
    }

    @Test
    fun complete_keepsTutorialOpenWhenPersistenceFails() = runBlocking {
        val target = TutorialTargetId("dock")
        val coordinator = TutorialCoordinator(FakeTutorialProgressStore(failWrites = true))
        coordinator.startIfEligible(
            definition(listOf(target)),
            "user",
            TutorialRoute.MAP,
            setOf(target),
            TutorialBlockingPresentations(),
        )

        assertTrue(coordinator.complete().isFailure)
        assertEquals(TutorialPresentationDecision.SHOW, coordinator.presentationDecision)
    }

    private fun definition(
        targetIds: List<TutorialTargetId>,
        advancesOnTargetTap: Boolean = false,
    ): TutorialDefinition = TutorialDefinition(
        id = TutorialId("test"),
        route = TutorialRoute.MAP,
        steps = targetIds.mapIndexed { index, targetId ->
            TutorialStep(
                targetId,
                "Title $index",
                "Body $index",
                advancesOnTargetTap = advancesOnTargetTap,
            )
        },
    )

    private class FakeTutorialProgressStore(
        private val failWrites: Boolean = false,
    ) : TutorialProgressStore {
        private val completed = mutableSetOf<Pair<String, TutorialId>>()
        private val steps = mutableMapOf<Pair<String, TutorialId>, Int>()

        override suspend fun hasCompleted(userId: String, tutorialId: TutorialId): Boolean =
            userId to tutorialId in completed

        override suspend fun markCompleted(userId: String, tutorialId: TutorialId) {
            if (failWrites) error("Write failed")
            completed += userId to tutorialId
        }

        override suspend fun loadStep(userId: String, tutorialId: TutorialId): Int? =
            steps[userId to tutorialId]

        override suspend fun saveStep(userId: String, tutorialId: TutorialId, stepIndex: Int) {
            steps[userId to tutorialId] = stepIndex
        }

        override suspend fun reset(userId: String, tutorialId: TutorialId) {
            completed -= userId to tutorialId
            steps -= userId to tutorialId
        }
    }
}
