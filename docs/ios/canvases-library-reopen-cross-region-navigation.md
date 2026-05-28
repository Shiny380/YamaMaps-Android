# Canvases Library Reopen + Cross-Region Navigation Behavior

**Android source code is the source of truth.**
This document is a porting guide for the current Android behavior and should be read alongside the source.

## Primary source files

Library data + UI:
- [`LibraryModels.kt`](../../app/src/main/java/com/dmcdev/yama/library/LibraryModels.kt)
- [`LibraryRoute.kt`](../../app/src/main/java/com/dmcdev/yama/library/LibraryRoute.kt)
- [`LibraryScreen.kt`](../../app/src/main/java/com/dmcdev/yama/library/LibraryScreen.kt)
- [`LibraryItemLists.kt`](../../app/src/main/java/com/dmcdev/yama/library/LibraryItemLists.kt)
- [`LibraryActivityLaunchers.kt`](../../app/src/main/java/com/dmcdev/yama/library/LibraryActivityLaunchers.kt)
- [`LibraryImportRouting.kt`](../../app/src/main/java/com/dmcdev/yama/library/LibraryImportRouting.kt)

Shell / map handoff:
- [`MapShellScreen.kt`](../../app/src/main/java/com/dmcdev/yama/MapShellScreen.kt)
- [`LibraryMapOpenRequest.kt`](../../app/src/main/java/com/dmcdev/yama/library/LibraryMapOpenRequest.kt)
- [`MapScreenLibraryOpenEffect.kt`](../../app/src/main/java/com/dmcdev/yama/map/screen/MapScreenLibraryOpenEffect.kt)
- [`MapScreenComposition.kt`](../../app/src/main/java/com/dmcdev/yama/map/screen/MapScreenComposition.kt)
- [`MapScreenEffects.kt`](../../app/src/main/java/com/dmcdev/yama/map/screen/MapScreenEffects.kt)
- [`MapScreenDrawingActions.kt`](../../app/src/main/java/com/dmcdev/yama/map/screen/MapScreenDrawingActions.kt)
- [`MapScreenCanvasCloseSupport.kt`](../../app/src/main/java/com/dmcdev/yama/map/screen/MapScreenCanvasCloseSupport.kt)

Persistence / region identity:
- [`CanvasPersistence.kt`](../../app/src/main/java/com/dmcdev/yama/draw/CanvasPersistence.kt)
- [`DrawingCanvasSessionState.kt`](../../app/src/main/java/com/dmcdev/yama/draw/DrawingCanvasSessionState.kt)
- [`MapStylePolicy.kt`](../../app/src/main/java/com/dmcdev/yama/MapStylePolicy.kt)
- [`MapViewModel.kt`](../../app/src/main/java/com/dmcdev/yama/MapViewModel.kt)
- [`MapScreenSharedImport.kt`](../../app/src/main/java/com/dmcdev/yama/map/screen/MapScreenSharedImport.kt)
- [`MapRouteDisplayCoordinator.kt`](../../app/src/main/java/com/dmcdev/yama/map/screen/route/MapRouteDisplayCoordinator.kt)

Tests that lock behavior:
- [`LibraryModelsTest.kt`](../../app/src/test/java/com/dmcdev/yama/library/LibraryModelsTest.kt)
- [`LibraryMapOpenRequestTest.kt`](../../app/src/test/java/com/dmcdev/yama/library/LibraryMapOpenRequestTest.kt)
- [`LibraryImportRoutingTest.kt`](../../app/src/test/java/com/dmcdev/yama/library/LibraryImportRoutingTest.kt)
- [`MapScreenCanvasCloseSupportTest.kt`](../../app/src/test/java/com/dmcdev/yama/map/screen/MapScreenCanvasCloseSupportTest.kt)
- [`MapScreenDrawingActionsTest.kt`](../../app/src/test/java/com/dmcdev/yama/map/screen/MapScreenDrawingActionsTest.kt)

## 1. Big picture

- The library is a cross-region projection over per-region saved canvases and recordings.
- Reopen is a two-step handoff:
  1. shell queues a pending open request
  2. map screen fulfills it only after the target region is active
- Canvas dirty-state guarding is asymmetric:
  - the current region draft is protected before cross-region navigation
  - an existing WIP draft already cached in the target region is not protected

## 2. How library canvas data is built

Saved canvases are not stored in a separate library table.
They come from [`CanvasRepository.loadAllCanvases(...)`](../../app/src/main/java/com/dmcdev/yama/draw/CanvasPersistence.kt), which:

- scans every saved-canvas datastore entry for the user
- merges all regions into one list
- dedupes by canvas id, keeping the newest `updatedAtEpochMs`
- sorts newest-first

[`buildLibraryRegionLabels(...)`](../../app/src/main/java/com/dmcdev/yama/library/LibraryModels.kt) resolves display names in this order:

1. online region tree name
2. offline metadata `sourceRegionName`
3. offline metadata `sourceRegionId`
4. raw region id

[`buildCanvasLibraryGroups(...)`](../../app/src/main/java/com/dmcdev/yama/library/LibraryModels.kt):

- groups by normalized `SavedCanvas.regionId`
- sorts groups by display label, then region id
- sorts items inside each group by `updatedAtEpochMs` descending

UI note: the canvases tab is labeled **Plans** in [`LibraryScreen.kt`](../../app/src/main/java/com/dmcdev/yama/library/LibraryScreen.kt).

## 3. Region identity used for reopen

Canvas reopen uses the **logical canvas region id**, not necessarily the visible offline download id.

[`resolveCanvasRegionId(...)`](../../app/src/main/java/com/dmcdev/yama/MapStylePolicy.kt):
- online map -> `onlineRegion.id`
- offline map -> `offlineMetadata.sourceRegionId`

[`MapViewModel.openRegionById(...)`](../../app/src/main/java/com/dmcdev/yama/MapViewModel.kt):
- resolves online regions by exact id first
- otherwise resolves an offline download whose `sourceRegionId == regionId`

Result:
- a saved canvas for region `X` can reopen into the online region `X`
- or into an offline map derived from source region `X`

That online/offline aliasing is the core cross-region parity rule for canvases.

## 4. Shell-level request contract

[`MapShellScreen.kt`](../../app/src/main/java/com/dmcdev/yama/MapShellScreen.kt) creates:

- [`PendingLibraryMapOpenRequest`](../../app/src/main/java/com/dmcdev/yama/library/LibraryMapOpenRequest.kt)
  - `requestToken`
  - `regionId`
  - `target`

`target` is one of:
- canvas open
- recording open
- recording open + start tracking

`navigateToMapForLibraryRequest(...)`:
- optionally opens the target region immediately
- sets the map return tab to Library
- navigates to the map screen
- aborts with a toast if the region cannot be resolved in the app

[`MapScreenLibraryOpenEffect.kt`](../../app/src/main/java/com/dmcdev/yama/map/screen/MapScreenLibraryOpenEffect.kt) then waits until:
- `activeCanvasRegionId == request.regionId` for canvases
- `activeRecordingRegionId == request.regionId` for recordings

Only then does it execute the open action and consume the token.

## 5. Dirty draft guarding

### 5.1 Cross-region canvas open

This guard lives in [`MapShellScreen.kt`](../../app/src/main/java/com/dmcdev/yama/MapShellScreen.kt).
It only applies when:

- the target is a canvas
- the current loaded canvas region exists
- the target region differs from the current loaded canvas region
- [`hasUnsavedCanvasChanges(...)`](../../app/src/main/java/com/dmcdev/yama/map/screen/MapScreenCanvasCloseSupport.kt) returns true

The dialog offers:
- **Save**
- **Discard**
- **Cancel**

Save behavior:
- [`resolveCanvasCloseSaveDecision(...)`](../../app/src/main/java/com/dmcdev/yama/map/screen/MapScreenCanvasCloseSupport.kt) decides whether Android can overwrite the current saved canvas directly
- if not, it opens [`CanvasSaveDialog`](../../app/src/main/java/com/dmcdev/yama/draw/CanvasDialogs.kt) for a name
- after save, Android updates persistence, updates the current-region WIP snapshot, then continues navigation
- the old region WIP is then discarded during the region-open reset path

Discard behavior:
- continue navigation
- do not save current draft

Cancel behavior:
- abort navigation
- stay in Library

### 5.2 Same-region saved-canvas reopen

The shell does **not** gate same-region opens.
Those go through [`requestSavedCanvasOpenWithCloseCheck(...)`](../../app/src/main/java/com/dmcdev/yama/map/screen/MapScreenCanvasCloseSupport.kt) on the map screen.

Behavior:
- same canvas id -> no prompt, just enter draw session
- different canvas id + dirty current session -> prompt
- clean session -> load immediately

### 5.3 Important asymmetry

Cross-region library reopen protects the **current** region draft before switching.
It does **not** protect an already-cached WIP draft in the **target** region.

## 6. Cross-region canvas reopen sequence

1. User taps a canvas row in Library.
2. Shell creates a pending request.
3. If needed, shell blocks on save/discard/cancel for the current region draft.
4. Shell opens the target region and navigates to the map.
5. [`MapScreenOnlineRegionOpenEffect(...)`](../../app/src/main/java/com/dmcdev/yama/map/screen/MapScreenEffects.kt) or [`MapScreenOfflineRegionOpenEffect(...)`](../../app/src/main/java/com/dmcdev/yama/map/screen/MapScreenEffects.kt) resets the drawing session for the region change.
6. That reset sets `skipDraftRestoreForNextRegionLoad = true`.
7. [`MapScreenCanvasRegionEffect(...)`](../../app/src/main/java/com/dmcdev/yama/map/screen/MapScreenEffects.kt) refreshes saved canvases for the target region, but skips restoring the target-region WIP draft.
8. [`MapScreenLibraryOpenEffect.kt`](../../app/src/main/java/com/dmcdev/yama/map/screen/MapScreenLibraryOpenEffect.kt) sees the target region is now active.
9. [`loadSavedCanvasIntoSession(...)`](../../app/src/main/java/com/dmcdev/yama/map/screen/MapScreenCanvasCloseSupport.kt) loads the selected saved canvas into the live session.
10. Draw mode is entered and the pending request token is consumed.

Current Android outcome:
- cross-region reopen replaces any existing target-region WIP draft with the selected saved canvas
- there is no prompt for that target-region WIP replacement

## 7. What reopen actually restores

[`loadSavedCanvasIntoSession(...)`](../../app/src/main/java/com/dmcdev/yama/map/screen/MapScreenCanvasCloseSupport.kt) does four things:

- `canvasState.loadCanvas(savedCanvas.drawings)`
- `currentCanvasSourceId = savedCanvas.id`
- `currentCanvasInfo = savedCanvas.info`
- `wipCanvasesByRegion[targetRegionId] = CanvasDraft(sourceCanvasId, info, drawings)`

Not restored:
- target-region prior WIP draft
- WIP undo/redo history
- selection
- active stroke
- tool state

This is different from region draft restore.
Saved-canvas reopen restores drawings/info only.

## 8. Library import/export behavior

Import/export from Library is library-local. It does not use the pending map-open request flow.

Import:
- [`resolveLibraryImportRoute(...)`](../../app/src/main/java/com/dmcdev/yama/library/LibraryImportRouting.kt) routes `.geojson` to Plans and `.gpx` to Activities
- import is enabled only while signed in and not loading
- library GeoJSON import calls [`importGeoJsonFile(...)`](../../app/src/main/java/com/dmcdev/yama/map/screen/MapScreenSharedImport.kt) with `activeCanvasRegionId = null`
- library GPX import calls [`importGpxFile(...)`](../../app/src/main/java/com/dmcdev/yama/map/screen/MapScreenSharedImport.kt) with `activeRecordingRegionId = null`
- both refresh Library and switch to the matching tab
- neither auto-opens the map

Export:
- library saved-canvas export is **Entire canvas GeoJSON only** via [`savedCanvasExportScopes()`](../../app/src/main/java/com/dmcdev/yama/draw/CanvasExportPolicy.kt)
- library recording export copies the saved GPX backing file

## 9. Recording cross-region behavior

Recordings share the same pending-request shell handoff, but they do **not** use canvas dirty-draft guards.

When the target recording region becomes active:
- [`MapScreenLibraryOpenEffect.kt`](../../app/src/main/java/com/dmcdev/yama/map/screen/MapScreenLibraryOpenEffect.kt) fires
- [`openSavedRecordingOnMap(...)`](../../app/src/main/java/com/dmcdev/yama/map/screen/route/MapRouteDisplayCoordinator.kt) loads the route
- it either shows the route immediately, starts tracking on display, or defers again for an offline fallback region

So the canvas-specific complexity is mostly:
- current-draft save/discard gating
- logical region aliasing across online/offline
- target-region WIP replacement on cross-region reopen
