package com.dmcdev.yama.tutorial

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.LayoutDirection

internal data class TutorialCardPosition(
    val offset: Offset,
    val placement: TutorialCardPlacement,
)

internal fun resolveTutorialCardPosition(
    safeBounds: Rect,
    spotlightBounds: Rect,
    cardSize: Size,
    requestedPlacement: TutorialCardPlacement,
    gapPx: Float,
    layoutDirection: LayoutDirection,
): TutorialCardPosition {
    require(cardSize.width >= 0f && cardSize.height >= 0f) { "Card size must be non-negative." }
    val placements =
        candidatePlacements(requestedPlacement, spotlightBounds, safeBounds, layoutDirection)
    val candidates = placements.map { placement ->
        TutorialCardPosition(
            offset = unclampedOffset(placement, spotlightBounds, cardSize, gapPx, layoutDirection),
            placement = placement,
        )
    }
    return candidates.firstOrNull { safeBounds.contains(it.offset, cardSize) }
        ?: candidates.first().let { fallback ->
            fallback.copy(offset = safeBounds.clamp(fallback.offset, cardSize))
        }
}

private fun candidatePlacements(
    requestedPlacement: TutorialCardPlacement,
    spotlightBounds: Rect,
    safeBounds: Rect,
    layoutDirection: LayoutDirection,
): List<TutorialCardPlacement> {
    val sides = listOf(
        TutorialCardPlacement.ABOVE,
        TutorialCardPlacement.BELOW,
        TutorialCardPlacement.START,
        TutorialCardPlacement.END,
    )
    if (requestedPlacement == TutorialCardPlacement.AUTOMATIC) {
        return sides.sortedByDescending {
            availableLength(
                it,
                spotlightBounds,
                safeBounds,
                layoutDirection
            )
        }
    }
    val opposite = when (requestedPlacement) {
        TutorialCardPlacement.ABOVE -> TutorialCardPlacement.BELOW
        TutorialCardPlacement.BELOW -> TutorialCardPlacement.ABOVE
        TutorialCardPlacement.START -> TutorialCardPlacement.END
        TutorialCardPlacement.END -> TutorialCardPlacement.START
        TutorialCardPlacement.AUTOMATIC -> error("Automatic placement has no opposite.")
    }
    return listOf(requestedPlacement, opposite) + sides.filterNot {
        it == requestedPlacement || it == opposite
    }
}

private fun availableLength(
    placement: TutorialCardPlacement,
    spotlightBounds: Rect,
    safeBounds: Rect,
    layoutDirection: LayoutDirection,
): Float = when (placement) {
    TutorialCardPlacement.ABOVE -> spotlightBounds.top - safeBounds.top
    TutorialCardPlacement.BELOW -> safeBounds.bottom - spotlightBounds.bottom
    TutorialCardPlacement.START -> if (layoutDirection == LayoutDirection.Ltr) {
        spotlightBounds.left - safeBounds.left
    } else {
        safeBounds.right - spotlightBounds.right
    }

    TutorialCardPlacement.END -> if (layoutDirection == LayoutDirection.Ltr) {
        safeBounds.right - spotlightBounds.right
    } else {
        spotlightBounds.left - safeBounds.left
    }

    TutorialCardPlacement.AUTOMATIC -> error("Automatic placement must be resolved first.")
}

private fun unclampedOffset(
    placement: TutorialCardPlacement,
    spotlightBounds: Rect,
    cardSize: Size,
    gapPx: Float,
    layoutDirection: LayoutDirection,
): Offset = when (placement) {
    TutorialCardPlacement.ABOVE -> Offset(
        x = spotlightBounds.center.x - cardSize.width / 2f,
        y = spotlightBounds.top - gapPx - cardSize.height,
    )

    TutorialCardPlacement.BELOW -> Offset(
        x = spotlightBounds.center.x - cardSize.width / 2f,
        y = spotlightBounds.bottom + gapPx,
    )

    TutorialCardPlacement.START -> Offset(
        x = if (layoutDirection == LayoutDirection.Ltr) {
            spotlightBounds.left - gapPx - cardSize.width
        } else {
            spotlightBounds.right + gapPx
        },
        y = spotlightBounds.center.y - cardSize.height / 2f,
    )

    TutorialCardPlacement.END -> Offset(
        x = if (layoutDirection == LayoutDirection.Ltr) {
            spotlightBounds.right + gapPx
        } else {
            spotlightBounds.left - gapPx - cardSize.width
        },
        y = spotlightBounds.center.y - cardSize.height / 2f,
    )

    TutorialCardPlacement.AUTOMATIC -> error("Automatic placement must be resolved first.")
}

private fun Rect.contains(offset: Offset, size: Size): Boolean =
    offset.x >= left &&
            offset.y >= top &&
            offset.x + size.width <= right &&
            offset.y + size.height <= bottom

private fun Rect.clamp(offset: Offset, size: Size): Offset = Offset(
    x = offset.x.coerceIn(left, (right - size.width).coerceAtLeast(left)),
    y = offset.y.coerceIn(top, (bottom - size.height).coerceAtLeast(top)),
)
