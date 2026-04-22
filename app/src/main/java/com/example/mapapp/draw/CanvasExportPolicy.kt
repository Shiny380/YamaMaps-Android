package com.example.mapapp.draw

internal fun canExportCommittedDrawings(
    hasCommittedDrawings: Boolean,
    hasActiveStroke: Boolean,
): Boolean = hasCommittedDrawings && !hasActiveStroke

internal fun drawingSessionExportScopes(): List<ExportScope> = ExportScope.entries.toList()

internal fun savedCanvasExportScopes(): List<ExportScope> = listOf(ExportScope.EntireCanvas)

internal fun resolveInitialExportScope(
    availableScopes: List<ExportScope>,
    preferredScope: ExportScope,
    hasSelectedDrawing: Boolean,
): ExportScope {
    require(availableScopes.isNotEmpty()) {
        "availableScopes must not be empty."
    }

    return when {
        preferredScope in availableScopes &&
                (preferredScope != ExportScope.SelectedDrawing || hasSelectedDrawing) -> {
            preferredScope
        }

        hasSelectedDrawing && ExportScope.SelectedDrawing in availableScopes ->
            ExportScope.SelectedDrawing

        else -> availableScopes.first()
    }
}
