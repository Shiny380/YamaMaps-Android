# Canvases / Plans Overview

**Android source code is the source of truth.**
This file is only a short index for the next deeper iOS parity docs.

## What canvases includes

This is a feature to let the user draw on the map and make plans.
It uses maplibre annotations.

The Android canvases/plans feature currently includes:

- an in-memory editing session plus per-region WIP drafts
- drawing tools: POI, line, polygon, rectangle, ellipse, eraser, hand/select
- gesture ownership over the map, hit testing, edit handles, continuation, and path snap
- geometry editing, translation, rotation, recolor, per-drawing name/notes, undo/redo
- saved canvas persistence plus save/close/discard and unsaved-change handling
- GeoJSON import/export and limited GPX export for selected line/polygon drawings
- map overlays, selected-drawing stats, POI distance/elevation, and line tracking
- library browsing, region-aware reopen flows, and external-file import handoff

## Core entry points

- [`app/src/main/java/com/dmcdev/yama/draw/DrawingCanvasSessionState.kt`](../../app/src/main/java/com/dmcdev/yama/draw/DrawingCanvasSessionState.kt)
- [`app/src/main/java/com/dmcdev/yama/draw/DrawingCanvasState.kt`](../../app/src/main/java/com/dmcdev/yama/draw/DrawingCanvasState.kt)
- [`app/src/main/java/com/dmcdev/yama/draw/DrawingGestureOverlay.kt`](../../app/src/main/java/com/dmcdev/yama/draw/DrawingGestureOverlay.kt)
- [`app/src/main/java/com/dmcdev/yama/draw/CanvasPersistence.kt`](../../app/src/main/java/com/dmcdev/yama/draw/CanvasPersistence.kt)
- [`app/src/main/java/com/dmcdev/yama/map/screen/MapScreenComposition.kt`](../../app/src/main/java/com/dmcdev/yama/map/screen/MapScreenComposition.kt)
- [`app/src/main/java/com/dmcdev/yama/map/screen/MapScreenDialogEventBuilder.kt`](../../app/src/main/java/com/dmcdev/yama/map/screen/MapScreenDialogEventBuilder.kt)
- [`app/src/main/java/com/dmcdev/yama/library/LibraryRoute.kt`](../../app/src/main/java/com/dmcdev/yama/library/LibraryRoute.kt)

## Next deep-dive slices

### 1. Gesture model + hit testing
Covers map-vs-drawing touch ownership, tap/add flows, drag flows, long-press continuation, handle dragging, hit priority, and visible-handle decluttering.

Deep dive:
- [`docs/ios/canvases-gesture-hit-testing.md`](./canvases-gesture-hit-testing.md)

Start with:
- [`app/src/main/java/com/dmcdev/yama/draw/DrawingGestureOverlay.kt`](../../app/src/main/java/com/dmcdev/yama/draw/DrawingGestureOverlay.kt)
- [`app/src/main/java/com/dmcdev/yama/draw/DrawingHitTesting.kt`](../../app/src/main/java/com/dmcdev/yama/draw/DrawingHitTesting.kt)
- [`app/src/main/java/com/dmcdev/yama/draw/DrawingVisibleHandles.kt`](../../app/src/main/java/com/dmcdev/yama/draw/DrawingVisibleHandles.kt)
- [`app/src/test/java/com/dmcdev/yama/draw/DrawingGestureOverlayTest.kt`](../../app/src/test/java/com/dmcdev/yama/draw/DrawingGestureOverlayTest.kt)
- [`app/src/test/java/com/dmcdev/yama/draw/DrawingHitTestingTest.kt`](../../app/src/test/java/com/dmcdev/yama/draw/DrawingHitTestingTest.kt)

### 2. Session / region draft restore / save-close-discard flows
Covers active session ownership, per-region WIP drafts, unsaved-change detection, save-vs-new-name behavior, close prompts, and region-open resets/restores.

Deep dive:
- [`docs/ios/canvases-session-region-drafts.md`](./canvases-session-region-drafts.md)

Start with:
- [`app/src/main/java/com/dmcdev/yama/draw/DrawingCanvasSessionState.kt`](../../app/src/main/java/com/dmcdev/yama/draw/DrawingCanvasSessionState.kt)
- [`app/src/main/java/com/dmcdev/yama/map/screen/MapScreenCanvasCloseSupport.kt`](../../app/src/main/java/com/dmcdev/yama/map/screen/MapScreenCanvasCloseSupport.kt)
- [`app/src/main/java/com/dmcdev/yama/map/screen/MapScreenDrawingActions.kt`](../../app/src/main/java/com/dmcdev/yama/map/screen/MapScreenDrawingActions.kt)
- [`app/src/main/java/com/dmcdev/yama/map/screen/MapScreenEffects.kt`](../../app/src/main/java/com/dmcdev/yama/map/screen/MapScreenEffects.kt)
- [`app/src/test/java/com/dmcdev/yama/map/screen/MapScreenCanvasCloseSupportTest.kt`](../../app/src/test/java/com/dmcdev/yama/map/screen/MapScreenCanvasCloseSupportTest.kt)

### 3. GeoJSON / GPX import-export contract
Covers saved-canvas serialization, GeoJSON schema, import requirements, skipped-feature behavior, and limited GPX export for selected line/polygon drawings.

Deep dive:
- [`docs/ios/canvases-geojson-gpx-import-export.md`](./canvases-geojson-gpx-import-export.md)

Start with:
- [`app/src/main/java/com/dmcdev/yama/draw/CanvasPersistence.kt`](../../app/src/main/java/com/dmcdev/yama/draw/CanvasPersistence.kt)
- [`app/src/main/java/com/dmcdev/yama/draw/DrawingGeoJsonExporter.kt`](../../app/src/main/java/com/dmcdev/yama/draw/DrawingGeoJsonExporter.kt)
- [`app/src/main/java/com/dmcdev/yama/draw/DrawingGeoJsonImporter.kt`](../../app/src/main/java/com/dmcdev/yama/draw/DrawingGeoJsonImporter.kt)
- [`app/src/main/java/com/dmcdev/yama/draw/DrawingGpxExporter.kt`](../../app/src/main/java/com/dmcdev/yama/draw/DrawingGpxExporter.kt)
- [`app/src/test/java/com/dmcdev/yama/draw/DrawingGeoJsonImporterTest.kt`](../../app/src/test/java/com/dmcdev/yama/draw/DrawingGeoJsonImporterTest.kt)
- [`app/src/test/java/com/dmcdev/yama/draw/DrawingGeoJsonExporterTest.kt`](../../app/src/test/java/com/dmcdev/yama/draw/DrawingGeoJsonExporterTest.kt)

### 4. Shape geometry + edit handles + parametric shapes
Covers canonical geometry models, rectangle/ellipse representation, point-list editing, continuation, translation, rotation, and measurement recalculation.

Deep dive:
- [`docs/ios/canvases-shape-geometry-edit-handles.md`](./canvases-shape-geometry-edit-handles.md)

Start with:
- [`app/src/main/java/com/dmcdev/yama/draw/DrawingGeometry.kt`](../../app/src/main/java/com/dmcdev/yama/draw/DrawingGeometry.kt)
- [`app/src/main/java/com/dmcdev/yama/draw/DrawingCanvasState.kt`](../../app/src/main/java/com/dmcdev/yama/draw/DrawingCanvasState.kt)
- [`app/src/main/java/com/dmcdev/yama/draw/DrawingMeasurements.kt`](../../app/src/main/java/com/dmcdev/yama/draw/DrawingMeasurements.kt)
- [`app/src/test/java/com/dmcdev/yama/draw/DrawingCanvasStateTest.kt`](../../app/src/test/java/com/dmcdev/yama/draw/DrawingCanvasStateTest.kt)
- [`app/src/test/java/com/dmcdev/yama/draw/DrawingGeometrySerializationTest.kt`](../../app/src/test/java/com/dmcdev/yama/draw/DrawingGeometrySerializationTest.kt)

### 5. Line tracking + selected-drawing stats / elevation
Covers selected POI distance, POI elevation, line distance/perimeter stats, DEM-backed line elevation profile loading, and drawing line tracking.

Deep dive:
- [`docs/ios/canvases-line-tracking-selected-drawing-stats-elevation.md`](./canvases-line-tracking-selected-drawing-stats-elevation.md)

Start with:
- [`app/src/main/java/com/dmcdev/yama/draw/DrawingSelectedStats.kt`](../../app/src/main/java/com/dmcdev/yama/draw/DrawingSelectedStats.kt)
- [`app/src/main/java/com/dmcdev/yama/draw/LineTracking.kt`](../../app/src/main/java/com/dmcdev/yama/draw/LineTracking.kt)
- [`app/src/main/java/com/dmcdev/yama/map/screen/MapScreenDrawingStatsSheetEffect.kt`](../../app/src/main/java/com/dmcdev/yama/map/screen/MapScreenDrawingStatsSheetEffect.kt)
- [`app/src/main/java/com/dmcdev/yama/map/screen/MapScreenSelectedPoiDistance.kt`](../../app/src/main/java/com/dmcdev/yama/map/screen/MapScreenSelectedPoiDistance.kt)
- [`app/src/test/java/com/dmcdev/yama/draw/DrawingSelectedStatsTest.kt`](../../app/src/test/java/com/dmcdev/yama/draw/DrawingSelectedStatsTest.kt)
- [`app/src/test/java/com/dmcdev/yama/map/screen/MapScreenLineTrackingTest.kt`](../../app/src/test/java/com/dmcdev/yama/map/screen/MapScreenLineTrackingTest.kt)

### 6. Library reopen + cross-region navigation behavior
Covers saved-canvas grouping, shell-level open requests, region-targeted map handoff, library import/export, and guarding navigation when the current draft is dirty.

Deep dive:
- [`docs/ios/canvases-library-reopen-cross-region-navigation.md`](./canvases-library-reopen-cross-region-navigation.md)

Start with:
- [`app/src/main/java/com/dmcdev/yama/MapShellScreen.kt`](../../app/src/main/java/com/dmcdev/yama/MapShellScreen.kt)
- [`app/src/main/java/com/dmcdev/yama/library/LibraryModels.kt`](../../app/src/main/java/com/dmcdev/yama/library/LibraryModels.kt)
- [`app/src/main/java/com/dmcdev/yama/library/LibraryRoute.kt`](../../app/src/main/java/com/dmcdev/yama/library/LibraryRoute.kt)
- [`app/src/main/java/com/dmcdev/yama/library/LibraryActivityLaunchers.kt`](../../app/src/main/java/com/dmcdev/yama/library/LibraryActivityLaunchers.kt)
- [`app/src/main/java/com/dmcdev/yama/library/LibraryMapOpenRequest.kt`](../../app/src/main/java/com/dmcdev/yama/library/LibraryMapOpenRequest.kt)
- [`app/src/main/java/com/dmcdev/yama/map/screen/MapScreenLibraryOpenEffect.kt`](../../app/src/main/java/com/dmcdev/yama/map/screen/MapScreenLibraryOpenEffect.kt)

## iOS parity summary

Preserve:
- one active editing session
- per-region WIP drafts
- explicit tool modes
- map-aware gesture ownership
- save/WIP separation
- GeoJSON-first canvas interchange
- region-aware library reopen behavior
