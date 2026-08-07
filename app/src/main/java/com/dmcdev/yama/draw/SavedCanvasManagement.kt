package com.dmcdev.yama.draw

fun requireManagedSavedCanvas(canvas: SavedCanvas?): SavedCanvas =
    requireNotNull(canvas) { "This plan is no longer available." }

fun List<SavedCanvas>.findMatchingSavedCanvas(
    canvas: SavedCanvas,
): SavedCanvas? = firstOrNull { candidate ->
    candidate.id == canvas.id && candidate.regionId == canvas.regionId
}

fun List<SavedCanvas>.replaceManagedSavedCanvas(
    previousCanvas: SavedCanvas,
    updatedCanvas: SavedCanvas,
): List<SavedCanvas> = map { canvas ->
    if (canvas.id == previousCanvas.id && canvas.regionId == previousCanvas.regionId) {
        updatedCanvas
    } else {
        canvas
    }
}
