package com.dmcdev.yama.tutorial

import android.animation.ValueAnimator
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

private val TutorialSpotlightPadding = 12.dp
private val TutorialSpotlightRadius = 20.dp
private val TutorialCardGap = 16.dp
private val TutorialCardEdgeMargin = 16.dp
private const val TUTORIAL_LIGHT_SCRIM_ALPHA = 0.68f
private const val TUTORIAL_DARK_SURFACE_SCRIM_ALPHA = 0.84f
private const val TUTORIAL_ANIMATION_DURATION_MS = 180

private data class TutorialVisualStyle(
    val scrimColor: Color,
    val spotlightBorder: Color,
    val spotlightGlow: Color,
    val cardContainer: Color,
    val cardBorder: Color,
)

@Composable
private fun rememberTutorialVisualStyle(): TutorialVisualStyle {
    val colors = MaterialTheme.colorScheme
    return if (isSystemInDarkTheme()) {
        TutorialVisualStyle(
            scrimColor = colors.surface.copy(
                alpha = TUTORIAL_DARK_SURFACE_SCRIM_ALPHA,
            ),
            spotlightBorder = colors.primary,
            spotlightGlow = colors.primary.copy(alpha = 0.34f),
            cardContainer = colors.surfaceContainerHigh,
            cardBorder = colors.primary.copy(alpha = 0.45f),
        )
    } else {
        TutorialVisualStyle(
            scrimColor = Color.Black.copy(alpha = TUTORIAL_LIGHT_SCRIM_ALPHA),
            spotlightBorder = colors.primary,
            spotlightGlow = colors.primary.copy(alpha = 0.20f),
            cardContainer = colors.surface,
            cardBorder = colors.outlineVariant.copy(alpha = 0.7f),
        )
    }
}

private data class TutorialOverlayContent(
    val step: TutorialStep,
    val stepIndex: Int,
    val targetBoundsInRoot: Rect?,
)

@Composable
fun TutorialOverlayHost(
    definition: TutorialDefinition?,
    currentStepIndex: Int,
    decision: TutorialPresentationDecision,
    onAvailableTargetsChanged: (Set<TutorialTargetId>) -> Unit,
    onTargetTap: (TutorialTargetId) -> Unit,
    onBack: () -> Unit,
    onNext: () -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
    animationsEnabled: Boolean = ValueAnimator.areAnimatorsEnabled(),
    content: @Composable (Modifier) -> Unit,
) {
    val currentOnTargetTap by rememberUpdatedState(onTargetTap)
    val registry = remember { TutorialTargetRegistry { targetId -> currentOnTargetTap(targetId) } }
    var hostBoundsInRoot by remember { mutableStateOf<Rect?>(null) }
    val currentStep = definition?.steps?.getOrNull(currentStepIndex)
    val targetBoundsInRoot = currentStep?.targetId?.let(registry::boundsFor)
    val isCardOnlyStep = currentStep?.presentation == TutorialStepPresentation.CARD_ONLY
    val currentContent = if (decision == TutorialPresentationDecision.SHOW &&
        currentStep != null &&
        (isCardOnlyStep || targetBoundsInRoot != null)
    ) {
        TutorialOverlayContent(currentStep, currentStepIndex, targetBoundsInRoot)
    } else {
        null
    }
    var retainedContent by remember { mutableStateOf<TutorialOverlayContent?>(null) }
    LaunchedEffect(currentContent) {
        if (currentContent != null) {
            retainedContent = currentContent
        }
    }
    val overlayContent = currentContent ?: if (
        decision == TutorialPresentationDecision.WAITING_FOR_TARGET
    ) {
        retainedContent
    } else {
        null
    }
    val visible = overlayContent != null && hostBoundsInRoot != null
    val overlayIsInteractive = currentContent != null

    LaunchedEffect(registry.availableTargetIds) {
        onAvailableTargetsChanged(registry.availableTargetIds)
    }

    CompositionLocalProvider(
        LocalTutorialTargetRegistry provides registry,
        LocalTutorialStep provides currentStep,
    ) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .clipToBounds()
                .onGloballyPositioned { hostBoundsInRoot = it.boundsInRoot() },
        ) {
            content(
                if (visible) {
                    Modifier.semantics { hideFromAccessibility() }
                } else {
                    Modifier
                },
            )
            if (visible) {
                val hostBounds = requireNotNull(hostBoundsInRoot)
                val renderedContent = requireNotNull(overlayContent)
                val targetBounds = renderedContent.targetBoundsInRoot?.translate(
                    x = -hostBounds.left,
                    y = -hostBounds.top,
                )
                TutorialOverlay(
                    step = renderedContent.step,
                    stepIndex = renderedContent.stepIndex,
                    stepCount = requireNotNull(definition).steps.size,
                    targetBounds = targetBounds,
                    isInteractive = overlayIsInteractive,
                    onBack = onBack,
                    onNext = onNext,
                    onDone = onDone,
                    animationsEnabled = animationsEnabled,
                )
            }
        }
    }
}

@Composable
private fun TutorialOverlay(
    step: TutorialStep,
    stepIndex: Int,
    stepCount: Int,
    targetBounds: Rect?,
    isInteractive: Boolean,
    onBack: () -> Unit,
    onNext: () -> Unit,
    onDone: () -> Unit,
    animationsEnabled: Boolean,
) {
    val density = LocalDensity.current
    val layoutDirection = LocalLayoutDirection.current
    val safePadding = WindowInsets.safeDrawing.asPaddingValues()
    var overlaySize by remember { mutableStateOf(Size.Zero) }
    var cardSize by remember { mutableStateOf(Size.Zero) }
    val spotlightPaddingPx = with(density) { TutorialSpotlightPadding.toPx() }
    val spotlightRadiusPx = with(density) { TutorialSpotlightRadius.toPx() }
    val gapPx = with(density) { TutorialCardGap.toPx() }
    val edgeMarginPx = with(density) { TutorialCardEdgeMargin.toPx() }
    val overlayBounds = Rect(Offset.Zero, overlaySize)
    val hasSpotlight =
        step.presentation == TutorialStepPresentation.SPOTLIGHT && targetBounds != null
    val spotlight = targetBounds
        ?.expand(spotlightPaddingPx)
        ?.clampTo(overlayBounds)
        ?: Rect.Zero
    val safeBounds = with(density) {
        Rect(
            left = safePadding.calculateLeftPadding(layoutDirection).toPx() + edgeMarginPx,
            top = safePadding.calculateTopPadding().toPx() + edgeMarginPx,
            right = overlaySize.width - safePadding.calculateRightPadding(layoutDirection)
                .toPx() - edgeMarginPx,
            bottom = overlaySize.height - safePadding.calculateBottomPadding()
                .toPx() - edgeMarginPx,
        )
    }.normalized()
    val cardPosition = if (hasSpotlight) {
        resolveTutorialCardPosition(
            safeBounds = safeBounds,
            spotlightBounds = spotlight,
            cardSize = cardSize,
            requestedPlacement = step.placement,
            gapPx = gapPx,
            layoutDirection = layoutDirection,
        )
    } else {
        TutorialCardPosition(
            offset = Offset(
                safeBounds.left + (safeBounds.width - cardSize.width) / 2f,
                safeBounds.top + (safeBounds.height - cardSize.height) / 2f,
            ),
            placement = TutorialCardPlacement.AUTOMATIC,
        )
    }
    val animationSpec =
        if (animationsEnabled) tween<Float>(TUTORIAL_ANIMATION_DURATION_MS) else snap()
    val animatedLeft by animateFloatAsState(
        spotlight.left,
        animationSpec,
        label = "tutorialSpotlightLeft"
    )
    val animatedTop by animateFloatAsState(
        spotlight.top,
        animationSpec,
        label = "tutorialSpotlightTop"
    )
    val animatedRight by animateFloatAsState(
        spotlight.right,
        animationSpec,
        label = "tutorialSpotlightRight"
    )
    val animatedBottom by animateFloatAsState(
        spotlight.bottom,
        animationSpec,
        label = "tutorialSpotlightBottom"
    )
    val animatedCardX by animateFloatAsState(
        cardPosition.offset.x,
        animationSpec,
        label = "tutorialCardX"
    )
    val animatedCardY by animateFloatAsState(
        cardPosition.offset.y,
        animationSpec,
        label = "tutorialCardY"
    )
    val animatedSpotlight = Rect(animatedLeft, animatedTop, animatedRight, animatedBottom)
    val visualStyle = rememberTutorialVisualStyle()
    val glowWidthPx = with(density) { 12.dp.toPx() }
    val borderWidthPx = with(density) { 2.dp.toPx() }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onSizeChanged { overlaySize = Size(it.width.toFloat(), it.height.toFloat()) },
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            if (hasSpotlight) {
                val path = Path().apply {
                    fillType = PathFillType.EvenOdd
                    addRect(Rect(Offset.Zero, size))
                    addRoundRect(
                        RoundRect(
                            rect = animatedSpotlight,
                            cornerRadius = CornerRadius(spotlightRadiusPx, spotlightRadiusPx),
                        ),
                    )
                }
                drawPath(path, visualStyle.scrimColor)
                drawRoundRect(
                    color = visualStyle.spotlightGlow,
                    topLeft = animatedSpotlight.topLeft,
                    size = animatedSpotlight.size,
                    cornerRadius = CornerRadius(spotlightRadiusPx, spotlightRadiusPx),
                    style = Stroke(width = glowWidthPx),
                )
                drawRoundRect(
                    color = visualStyle.spotlightBorder,
                    topLeft = animatedSpotlight.topLeft,
                    size = animatedSpotlight.size,
                    cornerRadius = CornerRadius(spotlightRadiusPx, spotlightRadiusPx),
                    style = Stroke(width = borderWidthPx),
                )
            } else {
                drawRect(visualStyle.scrimColor)
            }
        }
        TutorialPointerShield(
            allowsTargetTap = hasSpotlight && isInteractive && step.allowsTargetTap,
            spotlight = animatedSpotlight,
            overlaySize = overlaySize,
        )
        TutorialCard(
            step = step,
            stepIndex = stepIndex,
            stepCount = stepCount,
            onBack = onBack,
            onNext = onNext,
            onDone = onDone,
            enabled = isInteractive,
            visualStyle = visualStyle,
            modifier = Modifier
                .offset { IntOffset(animatedCardX.roundToInt(), animatedCardY.roundToInt()) }
                .onSizeChanged { cardSize = Size(it.width.toFloat(), it.height.toFloat()) }
                .alpha(if (cardSize == Size.Zero) 0f else 1f),
        )
    }
}

@Composable
private fun TutorialPointerShield(
    allowsTargetTap: Boolean,
    spotlight: Rect,
    overlaySize: Size,
) {
    val consumeModifier = Modifier
        .clickable(
            interactionSource = remember { MutableInteractionSource() },
            indication = null,
            onClick = {},
        )
    if (!allowsTargetTap) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(consumeModifier)
        )
        return
    }

    val density = LocalDensity.current
    fun shield(left: Float, top: Float, width: Float, height: Float): Modifier = with(density) {
        Modifier
            .offset { IntOffset(left.roundToInt(), top.roundToInt()) }
            .size(width.coerceAtLeast(0f).toDp(), height.coerceAtLeast(0f).toDp())
            .then(consumeModifier)
    }
    Box(modifier = shield(0f, 0f, overlaySize.width, spotlight.top))
    Box(
        modifier = shield(
            0f,
            spotlight.bottom,
            overlaySize.width,
            overlaySize.height - spotlight.bottom,
        ),
    )
    Box(modifier = shield(0f, spotlight.top, spotlight.left, spotlight.height))
    Box(
        modifier = shield(
            spotlight.right,
            spotlight.top,
            overlaySize.width - spotlight.right,
            spotlight.height,
        ),
    )
}

@Composable
private fun TutorialCard(
    step: TutorialStep,
    stepIndex: Int,
    stepCount: Int,
    onBack: () -> Unit,
    onNext: () -> Unit,
    onDone: () -> Unit,
    enabled: Boolean,
    visualStyle: TutorialVisualStyle,
    modifier: Modifier = Modifier,
) {
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(stepIndex, step.targetId) {
        focusRequester.requestFocus()
    }
    Card(
        modifier = modifier
            .widthIn(min = 240.dp, max = 360.dp)
            .focusRequester(focusRequester)
            .focusable()
            .semantics {
                paneTitle = "Tutorial"
                isTraversalGroup = true
            },
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = visualStyle.cardContainer),
        elevation = CardDefaults.cardElevation(defaultElevation = 10.dp),
        border = BorderStroke(1.dp, visualStyle.cardBorder),
    ) {
        androidx.compose.foundation.layout.Column(modifier = Modifier.padding(20.dp)) {
            Text(
                text = "Step ${stepIndex + 1} of $stepCount",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
            Text(
                text = step.title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.semantics { heading() },
            )
            Text(
                text = step.body,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(top = 8.dp),
            )
            androidx.compose.foundation.layout.Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 16.dp),
                horizontalArrangement = androidx.compose.foundation.layout.Arrangement.End,
            ) {
                if (stepIndex > 0) {
                    TextButton(onClick = onBack, enabled = enabled) { Text("Back") }
                }
                if (stepIndex == stepCount - 1) {
                    Button(onClick = onDone, enabled = enabled) { Text("Done") }
                } else if (!step.advancesOnTargetTap) {
                    Button(onClick = onNext, enabled = enabled) { Text("Next") }
                }
            }
        }
    }
}

private fun Rect.translate(x: Float, y: Float): Rect = Rect(
    left = left + x,
    top = top + y,
    right = right + x,
    bottom = bottom + y,
)

private fun Rect.expand(padding: Float): Rect = Rect(
    left = left - padding,
    top = top - padding,
    right = right + padding,
    bottom = bottom + padding,
)

private fun Rect.clampTo(bounds: Rect): Rect {
    val clampedLeft = left.coerceIn(bounds.left, bounds.right)
    val clampedTop = top.coerceIn(bounds.top, bounds.bottom)
    return Rect(
        left = clampedLeft,
        top = clampedTop,
        right = right.coerceIn(clampedLeft, bounds.right),
        bottom = bottom.coerceIn(clampedTop, bounds.bottom),
    )
}

private fun Rect.normalized(): Rect = Rect(
    left = left.coerceAtMost(right),
    top = top.coerceAtMost(bottom),
    right = right.coerceAtLeast(left),
    bottom = bottom.coerceAtLeast(top),
)
