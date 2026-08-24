package com.dmcdev.yama.tutorial

import android.util.Log
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned

private const val TUTORIAL_TARGET_TAG = "TutorialTarget"

internal val LocalTutorialTargetRegistry = compositionLocalOf<TutorialTargetRegistry?> { null }
internal val LocalTutorialStep = compositionLocalOf<TutorialStep?> { null }

class TutorialTargetRegistry(
    private val onTargetTap: (TutorialTargetId) -> Unit = {},
) {
    private val registrations = mutableStateMapOf<TutorialTargetId, Map<Any, Rect>>()

    val availableTargetIds: Set<TutorialTargetId>
        get() = registrations
            .filterValues { it.size == 1 }
            .keys

    fun boundsFor(id: TutorialTargetId): Rect? = registrations[id]
        ?.takeIf { it.size == 1 }
        ?.values
        ?.singleOrNull()

    internal fun register(id: TutorialTargetId, registration: Any, bounds: Rect) {
        val previousTargets = registrations[id].orEmpty()
        val targets = previousTargets.toMutableMap()
        targets[registration] = bounds
        registrations[id] = targets
        if (previousTargets.size <= 1 && targets.size > 1) {
            Log.w(
                TUTORIAL_TARGET_TAG,
                "Multiple active tutorial targets registered for ${id.value}."
            )
        }
    }

    internal fun onTargetTapped(id: TutorialTargetId) {
        onTargetTap(id)
    }

    internal fun unregister(id: TutorialTargetId, registration: Any) {
        val targets = registrations[id]?.toMutableMap() ?: return
        targets.remove(registration)
        if (targets.isEmpty()) {
            registrations.remove(id)
        } else {
            registrations[id] = targets
        }
    }
}

fun Modifier.tutorialTarget(id: TutorialTargetId): Modifier = composed {
    val registry = LocalTutorialTargetRegistry.current
    if (registry == null) {
        this
    } else {
        val registration = remember(id, registry) { Any() }
        DisposableEffect(id, registry, registration) {
            onDispose { registry.unregister(id, registration) }
        }
        this
            .onGloballyPositioned { coordinates ->
                registry.register(id, registration, coordinates.boundsInRoot())
            }
            .pointerInput(id, registry) {
                awaitEachGesture {
                    val down = awaitFirstDown(
                        requireUnconsumed = false,
                        pass = PointerEventPass.Initial,
                    )
                    val startPosition = down.position
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if ((change.position - startPosition).getDistance() > viewConfiguration.touchSlop) {
                            break
                        }
                        if (change.changedToUpIgnoreConsumed()) {
                            registry.onTargetTapped(id)
                            break
                        }
                        if (!change.pressed) {
                            break
                        }
                    }
                }
            }
    }
}
