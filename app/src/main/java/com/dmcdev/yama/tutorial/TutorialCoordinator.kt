package com.dmcdev.yama.tutorial

import androidx.annotation.MainThread
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CancellationException

enum class TutorialTargetTapResult {
    IGNORED,
    ADVANCED,
    COMPLETE,
}

@MainThread
class TutorialCoordinator(
    private val progressStore: TutorialProgressStore,
) {
    var activeDefinition: TutorialDefinition? by mutableStateOf(null)
        private set

    var currentStepIndex: Int by mutableIntStateOf(0)
        private set

    var isPersistingCompletion: Boolean by mutableStateOf(false)
        private set

    var presentationDecision: TutorialPresentationDecision by mutableStateOf(
        TutorialPresentationDecision.HIDE,
    )
        private set

    private var activeUserId: String? = null
    private var activeTargetIds: Set<TutorialTargetId> = emptySet()
    private var activeRoute: TutorialRoute? = null
    private var hasBlockingPresentation: Boolean = false

    val currentStep: TutorialStep?
        get() = activeDefinition?.steps?.getOrNull(currentStepIndex)

    suspend fun startIfEligible(
        definition: TutorialDefinition,
        userId: String,
        route: TutorialRoute,
        availableTargetIds: Set<TutorialTargetId>,
        blockingPresentations: TutorialBlockingPresentations,
    ): Boolean {
        if (activeDefinition != null || definition.route != route ||
            blockingPresentations.hasBlockingPresentation ||
            progressStore.hasCompleted(userId, definition.id)
        ) {
            return false
        }
        val savedStepIndex = progressStore.loadStep(userId, definition.id) ?: 0
        val resumeStepIndex = savedStepIndex.takeIf { it in definition.steps.indices } ?: 0
        if (!definition.steps[resumeStepIndex].isAvailableIn(availableTargetIds)) {
            return false
        }

        activeDefinition = definition
        activeUserId = userId
        activeRoute = route
        currentStepIndex = resumeStepIndex
        activeTargetIds = availableTargetIds
        updatePresentation(route, availableTargetIds, blockingPresentations)
        return true
    }

    fun updatePresentation(
        route: TutorialRoute?,
        availableTargetIds: Set<TutorialTargetId>,
        blockingPresentations: TutorialBlockingPresentations,
    ) {
        val definition = activeDefinition ?: run {
            presentationDecision = TutorialPresentationDecision.HIDE
            return
        }
        if (route != definition.route || route != activeRoute) {
            dismiss()
            return
        }

        activeTargetIds = availableTargetIds
        hasBlockingPresentation = blockingPresentations.hasBlockingPresentation
        presentationDecision = resolveTutorialPresentationDecision(
            hasActiveTutorial = true,
            targetAvailable = currentStep?.isAvailableIn(availableTargetIds) == true,
            hasBlockingPresentation = hasBlockingPresentation,
        )
    }

    fun next(): Boolean {
        val definition = activeDefinition ?: return false
        val nextIndex = currentStepIndex + 1
        if (nextIndex >= definition.steps.size ||
            !definition.steps[nextIndex].isAvailableIn(activeTargetIds)
        ) {
            return false
        }
        currentStepIndex = nextIndex
        presentationDecision = resolveTutorialPresentationDecision(
            hasActiveTutorial = true,
            targetAvailable = true,
            hasBlockingPresentation = hasBlockingPresentation,
        )
        return true
    }

    fun back(): Boolean {
        if (activeDefinition == null || currentStepIndex == 0) {
            return false
        }
        currentStepIndex -= 1
        presentationDecision = resolveTutorialPresentationDecision(
            hasActiveTutorial = true,
            targetAvailable = currentStep?.isAvailableIn(activeTargetIds) == true,
            hasBlockingPresentation = hasBlockingPresentation,
        )
        return true
    }

    fun onTargetTap(targetId: TutorialTargetId): TutorialTargetTapResult {
        val definition = activeDefinition ?: return TutorialTargetTapResult.IGNORED
        val step = currentStep ?: return TutorialTargetTapResult.IGNORED
        if (presentationDecision != TutorialPresentationDecision.SHOW ||
            !step.advancesOnTargetTap ||
            step.targetId != targetId
        ) {
            return TutorialTargetTapResult.IGNORED
        }
        if (currentStepIndex == definition.steps.lastIndex) {
            return TutorialTargetTapResult.COMPLETE
        }

        currentStepIndex += 1
        presentationDecision = resolveTutorialPresentationDecision(
            hasActiveTutorial = true,
            targetAvailable = currentStep?.isAvailableIn(activeTargetIds) == true,
            hasBlockingPresentation = hasBlockingPresentation,
        )
        return TutorialTargetTapResult.ADVANCED
    }

    suspend fun saveProgress() {
        val definition = activeDefinition ?: return
        val userId = activeUserId ?: return
        progressStore.saveStep(userId, definition.id, currentStepIndex)
    }

    suspend fun complete(): Result<Unit> {
        val definition = activeDefinition ?: return Result.failure(
            IllegalStateException("No tutorial is active."),
        )
        val userId = activeUserId ?: return Result.failure(
            IllegalStateException("Active tutorial has no user."),
        )
        if (isPersistingCompletion) {
            return Result.failure(IllegalStateException("Tutorial completion is already being saved."))
        }

        isPersistingCompletion = true
        return try {
            progressStore.markCompleted(userId, definition.id)
            dismiss()
            Result.success(Unit)
        } catch (exception: CancellationException) {
            throw exception
        } catch (exception: Exception) {
            Result.failure(exception)
        } finally {
            isPersistingCompletion = false
        }
    }

    suspend fun reset(userId: String, tutorialId: TutorialId) {
        progressStore.reset(userId, tutorialId)
    }

    private fun TutorialStep.isAvailableIn(targetIds: Set<TutorialTargetId>): Boolean =
        presentation == TutorialStepPresentation.CARD_ONLY || targetId in targetIds

    fun dismiss() {
        activeDefinition = null
        activeUserId = null
        activeRoute = null
        activeTargetIds = emptySet()
        hasBlockingPresentation = false
        currentStepIndex = 0
        presentationDecision = TutorialPresentationDecision.HIDE
    }
}
