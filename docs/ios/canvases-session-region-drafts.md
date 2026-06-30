# Canvases Session / Region Draft Restore / Save-Close-Discard Flows

**Android source code is the source of truth.**
This document is a porting guide for the current Android behavior and should be read alongside the source.

## Primary source files

Core session + persistence:
- [`DrawingCanvasSessionState.kt`](../../app/src/main/java/com/dmcdev/yama/draw/DrawingCanvasSessionState.kt)
- [`CanvasDraft.kt`](../../app/src/main/java/com/dmcdev/yama/draw/CanvasDraft.kt)
- [`DrawingCanvasState.kt`](../../app/src/main/java/com/dmcdev/yama/draw/DrawingCanvasState.kt)
- [`CanvasPersistence.kt`](../../app/src/main/java/com/dmcdev/yama/draw/CanvasPersistence.kt)
- [`CanvasSavePolicy.kt`](../../app/src/main/java/com/dmcdev/yama/draw/CanvasSavePolicy.kt)

Map screen flow orchestration:
- [`MapScreen.kt`](../../app/src/main/java/com/dmcdev/yama/map/screen/MapScreen.kt)
- [`MapScreenComposition.kt`](../../app/src/main/java/com/dmcdev/yama/map/screen/MapScreenComposition.kt)
- [`MapScreenEffects.kt`](../../app/src/main/java/com/dmcdev/yama/map/screen/MapScreenEffects.kt)
- [`MapScreenDrawingActions.kt`](../../app/src/main/java/com/dmcdev/yama/map/screen/MapScreenDrawingActions.kt)
- [`MapScreenCanvasCloseSupport.kt`](../../app/src/main/java/com/dmcdev/yama/map/screen/MapScreenCanvasCloseSupport.kt)
- [`MapScreenDialogEventBuilder.kt`](../../app/src/main/java/com/dmcdev/yama/map/screen/MapScreenDialogEventBuilder.kt)
- [`MapScreenDialogs.kt`](../../app/src/main/java/com/dmcdev/yama/map/screen/MapScreenDialogs.kt)
- [`CanvasInfoEditorState.kt`](../../app/src/main/java/com/dmcdev/yama/map/screen/CanvasInfoEditorState.kt)

Region / library integration:
- [`MapStylePolicy.kt`](../../app/src/main/java/com/dmcdev/yama/MapStylePolicy.kt)
- [`MapViewModel.kt`](../../app/src/main/java/com/dmcdev/yama/MapViewModel.kt)
- [`MapShellScreen.kt`](../../app/src/main/java/com/dmcdev/yama/MapShellScreen.kt)
- [`LibraryMapOpenRequest.kt`](../../app/src/main/java/com/dmcdev/yama/library/LibraryMapOpenRequest.kt)
- [`MapScreenLibraryOpenEffect.kt`](../../app/src/main/java/com/dmcdev/yama/map/screen/MapScreenLibraryOpenEffect.kt)

UI surfaces:
- [`CanvasDialogs.kt`](../../app/src/main/java/com/dmcdev/yama/draw/CanvasDialogs.kt)
- [`MapScreenEventBuilder.kt`](../../app/src/main/java/com/dmcdev/yama/map/screen/MapScreenEventBuilder.kt)

Tests that lock behavior:
- [`DrawingCanvasSessionStateTest.kt`](../../app/src/test/java/com/dmcdev/yama/draw/DrawingCanvasSessionStateTest.kt)
- [`CanvasPersistenceTest.kt`](../../app/src/test/java/com/dmcdev/yama/draw/CanvasPersistenceTest.kt)
- [`MapScreenCanvasCloseSupportTest.kt`](../../app/src/test/java/com/dmcdev/yama/map/screen/MapScreenCanvasCloseSupportTest.kt)
- [`MapScreenDrawingActionsTest.kt`](../../app/src/test/java/com/dmcdev/yama/map/screen/MapScreenDrawingActionsTest.kt)
- [`MapScreenDialogEventBuilderTest.kt`](../../app/src/test/java/com/dmcdev/yama/map/screen/MapScreenDialogEventBuilderTest.kt)
- [`LibraryMapOpenRequestTest.kt`](../../app/src/test/java/com/dmcdev/yama/library/LibraryMapOpenRequestTest.kt)

## 1. Big picture

Android splits canvases into **three different concepts**:

1. **Saved canvases**
   - persisted per user + region in [`CanvasPersistence.kt`](../../app/src/main/java/com/dmcdev/yama/draw/CanvasPersistence.kt)
2. **Per-region WIP drafts**
   - in-memory only, stored in `DrawingCanvasSessionState.wipCanvasesByRegion`
3. **The currently active editing session**
   - the one `DrawingCanvasState` instance inside `DrawingCanvasSessionState`

The most important architectural point for the iOS port is:

- there is **one active drawing session object** for the whole map experience
- that session can be rebound to different regions and different saved canvases
- per-region draft restore is **not** a full saved-document reopen; it is an in-memory WIP handoff layer

## 2. Session owner and lifetime

The owner is [`MapViewModel.kt`](../../app/src/main/java/com/dmcdev/yama/MapViewModel.kt):

- `val drawingCanvasSession = DrawingCanvasSessionState()`

[`DrawingCanvasSessionState.kt`](../../app/src/main/java/com/dmcdev/yama/draw/DrawingCanvasSessionState.kt) explicitly says this object is:

- in-memory
- meant to survive configuration changes
- **not** serialized into the saved-state bundle

So the current Android behavior is:

- survives recomposition / rotation / normal ViewModel lifetime
- does **not** behave like durable persistence by itself
- saved canvases are the durable layer

## 3. What the session stores

`DrawingCanvasSessionState` holds:

- `canvasState`: the live editable canvas model
- `wipCanvasesByRegion`: `Map<regionId, CanvasDraft>`
- `loadedCanvasRegionId`: which region the active session is currently bound to
- `lastOpenedMapRegionKey`: last map-open key used for region-change reset decisions
- `currentCanvasSourceId`: linked saved canvas id, if the current draft came from or was saved to a saved canvas
- `currentCanvasInfo`: current draft title/notes

`currentCanvasName` and `currentCanvasNotes` are just convenience accessors over `currentCanvasInfo`.
Blank names normalize to `null`.

## 4. What a WIP draft stores

[`CanvasDraft.kt`](../../app/src/main/java/com/dmcdev/yama/draw/CanvasDraft.kt) stores only:

- `sourceCanvasId`
- `info` (`CanvasInfo` title/notes)
- `drawings`
- `history` (`DrawingHistorySnapshot`)

That means region draft restore preserves:

- committed drawings
- current draft-level title/notes
- which saved canvas the draft is linked to
- undo/redo history

And it does **not** preserve:

- selection state
- hit targets
- active in-progress stroke
- current tool mode
- current color choice
- active edit transaction state
- pending close dialogs
- map camera/UI state

This is visible in code because `CanvasDraft` simply does not contain those fields, and `loadDraftForRegion(...)` only calls `canvasState.loadCanvas(...)` with drawings/history.

## 5. What restore actually does

`DrawingCanvasSessionState.loadDraftForRegion(regionId)`:

- loads the region's draft if one exists, otherwise uses a blank `CanvasDraft()`
- calls `canvasState.loadCanvas(savedDrawings = draft.drawings, historySnapshot = draft.history)`
- sets `currentCanvasSourceId = draft.sourceCanvasId`
- sets `currentCanvasInfo = draft.info.takeUnless(CanvasInfo::isEmpty)`

Important consequences from [`DrawingCanvasState.loadCanvas(...)`](../../app/src/main/java/com/dmcdev/yama/draw/DrawingCanvasState.kt):

- mode resets to `HAND` unless another mode is explicitly passed
- active stroke is cleared
- selection state is cleared
- next drawing id is recomputed from loaded drawings
- undo/redo history is restored from the draft snapshot

Tests locking this:
- [`DrawingCanvasSessionStateTest.kt`](../../app/src/test/java/com/dmcdev/yama/draw/DrawingCanvasSessionStateTest.kt)
  - `loadDraftForRegion_restoresSelectedCanvasAndDrawings`
  - `snapshotCurrentDraft_doesNotPersistSelectionState`

## 6. Draft snapshot semantics

`DrawingCanvasSessionState.snapshotCurrentDraft(...)` builds a draft from:

- `canvasState.snapshotDrawings()`
- `canvasState.snapshotHistory()`
- current source canvas id
- current draft name/notes

Two subtle but important rules:

### 6.1 Only committed drawings are captured

The snapshot uses `snapshotDrawings()`, not active-stroke state.
So an in-progress, uncommitted stroke is **not** part of the cached WIP draft.

This matters because `MapScreenActivityCleanupEffect` in [`MapScreenEffects.kt`](../../app/src/main/java/com/dmcdev/yama/map/screen/MapScreenEffects.kt):

1. caches the current draft
2. then cancels the active stroke
3. then clears selection when leaving draw mode

So leaving draw mode discards any uncommitted active stroke.

### 6.2 History is WIP-only, not saved-canvas persistence

`CanvasDraft` stores history.
`SavedCanvas` does not.

So:
- reopening a WIP region draft restores undo/redo
- reopening a saved canvas from persistence restores drawings/info only, not prior undo/redo stacks

That separation is intentional and called out in [`CanvasDraft.kt`](../../app/src/main/java/com/dmcdev/yama/draw/CanvasDraft.kt).

## 7. Region identity model

The region bucket for canvas drafts/saved canvases is **not always the visible offline region id**.

`resolveCanvasRegionId(...)` in [`MapStylePolicy.kt`](../../app/src/main/java/com/dmcdev/yama/MapStylePolicy.kt) returns:

- online map: `onlineRegion.id`
- offline map: `offlineMetadata.sourceRegionId`

That means offline maps use the **source online region id** as the canvas bucket.

This is a critical parity detail.
For canvases, Android treats:

- an online region
- its offline derivative map

as the **same logical canvas region** when `sourceRegionId` matches.

## 8. When drafts are cached

There are several caching triggers.

### 8.1 On explicit cache helper calls

[`MapScreenDrawingActions.kt`](../../app/src/main/java/com/dmcdev/yama/map/screen/MapScreenDrawingActions.kt):
- `cacheCurrentDraft(...)` calls `drawingCanvasSession.cacheCurrentDraft(regionId)`

### 8.2 When the active canvas region effect is disposed

[`MapScreenCanvasDraftCacheDisposeEffect`](../../app/src/main/java/com/dmcdev/yama/map/screen/MapScreenEffects.kt) caches the draft in `onDispose`.

### 8.3 When leaving draw activity

[`MapScreenActivityCleanupEffect`](../../app/src/main/java/com/dmcdev/yama/map/screen/MapScreenEffects.kt):
- if `activityState != DRAW`
  - cache current draft
  - cancel active stroke
  - clear selection

### 8.4 When opening the canvas picker

[`openCanvasPicker(...)`](../../app/src/main/java/com/dmcdev/yama/map/screen/MapScreenDrawingActions.kt):
- if currently in draw mode, cache the current draft first
- otherwise ensure the region has at least a blank `CanvasDraft()` entry

### 8.5 When the active region changes

[`MapScreenCanvasRegionEffect`](../../app/src/main/java/com/dmcdev/yama/map/screen/MapScreenEffects.kt):
- if the region changed, cache the old region draft
- cancel active stroke
- refresh saved canvases for the new region
- optionally restore the new region draft

## 9. Entering draw mode vs restoring a draft

These are not the same thing.

`beginDrawingForActiveRegion(...)` in [`MapScreenDrawingActions.kt`](../../app/src/main/java/com/dmcdev/yama/map/screen/MapScreenDrawingActions.kt):

1. resolves `activeCanvasRegionId`
2. calls `loadDraftForRegion(...)`
3. clears tracked line
4. enters `MapActivityState.DRAW`

So draft restore normally happens **when draw mode is explicitly entered**.
Android does not treat region navigation alone as “automatically open the canvas editor.”

## 10. How the canvas picker represents WIP

The picker UI is in [`CanvasDialogs.kt`](../../app/src/main/java/com/dmcdev/yama/draw/CanvasDialogs.kt).

It shows `Open current WIP` when `hasWipCanvas` is true.
That flag is computed in [`MapScreenComposition.kt`](../../app/src/main/java/com/dmcdev/yama/map/screen/MapScreenComposition.kt) as:

- draft has drawings, **or**
- draft has `sourceCanvasId != null`

So a WIP session can exist even if it has no drawings yet, as long as it is linked to a saved canvas.

## 11. Saved canvas persistence model

[`CanvasPersistence.kt`](../../app/src/main/java/com/dmcdev/yama/draw/CanvasPersistence.kt) stores canvases in DataStore.

Persistence scope:
- one key per hashed `(userId, regionId)` pair
- each key stores a JSON array of `SavedCanvas`

Save semantics in `CanvasRepository.saveCanvas(...)`:
- if `canvasId` matches an existing canvas in that user+region bucket, overwrite it
- otherwise create a new UUID canvas
- deep-copy drawings when saving
- update `updatedAtEpochMs`
- keep `createdAtEpochMs` on overwrite

Load semantics:
- `loadCanvases(userId, regionId)` returns saved canvases for one region, newest first
- `loadAllCanvases(userId)` scans all region keys and dedupes by id, taking the newest timestamp

Tests:
- [`CanvasPersistenceTest.kt`](../../app/src/test/java/com/dmcdev/yama/draw/CanvasPersistenceTest.kt)

## 12. Unsaved-change detection

The dirty-check logic is in [`MapScreenCanvasCloseSupport.kt`](../../app/src/main/java/com/dmcdev/yama/map/screen/MapScreenCanvasCloseSupport.kt).

`hasUnsavedCanvasChanges(...)` does this:

1. `currentDraft = drawingCanvasSession.snapshotCurrentDraft()`
2. `baseline = resolveCanvasBaselineDraft(...)`
3. compare only:
   - `currentDraft.drawings != baseline.drawings`
   - `currentDraft.info != baseline.info`

Baseline rules:
- if `currentCanvasSourceId` matches a saved canvas in the current saved list, baseline is that saved canvas's drawings/info
- otherwise baseline is blank `CanvasDraft()`

Important parity details:

- undo/redo history does **not** affect dirty detection
- selection state does not affect dirty detection
- active stroke does not affect dirty detection
- metadata-only changes *do* make the draft dirty
- per-drawing metadata changes count because they change the `drawings` snapshot

Tests locking this:
- [`MapScreenCanvasCloseSupportTest.kt`](../../app/src/test/java/com/dmcdev/yama/map/screen/MapScreenCanvasCloseSupportTest.kt)

## 13. "Close draw mode" is not "close the canvas"

This distinction is easy to miss.

`onCloseDrawing` in [`MapScreenEventBuilder.kt`](../../app/src/main/java/com/dmcdev/yama/map/screen/MapScreenEventBuilder.kt):

- caches current draft
- sets activity back to default
- does **not** show save/discard UI

So closing the drawing UI means:
- keep WIP
- leave editor mode
- come back later and restore from region draft

The save/discard prompt is for flows that would replace or abandon the current logical canvas session.

## 14. In-map close / discard / save prompt flow

The reusable close gate is `requestCanvasCloseIfDirty(...)` in [`MapScreenCanvasCloseSupport.kt`](../../app/src/main/java/com/dmcdev/yama/map/screen/MapScreenCanvasCloseSupport.kt).

Behavior:
- if clean -> run `continueClose()` immediately
- if dirty -> store `PendingCanvasCloseAction(continueClose)` and show unsaved-changes dialog

Dialog UI is wired in [`MapScreenDialogs.kt`](../../app/src/main/java/com/dmcdev/yama/map/screen/MapScreenDialogs.kt):
- title: `Save canvas changes?`
- body: `Current draft has unsaved changes. Save before closing it?`

`continuePendingCanvasClose(...)`:
- clears pending action
- hides dialog
- runs the stored continuation

`cancelPendingCanvasClose(...)`:
- clears pending action
- hides dialog
- does not continue

## 15. Where the in-map close gate is used

### 15.1 Back navigation from the map

[`MapScreenComposition.kt`](../../app/src/main/java/com/dmcdev/yama/map/screen/MapScreenComposition.kt) installs a `BackHandler` that calls:

- `drawingCallbacks.requestCanvasCloseIfDirty(recordingCallbacks.navigateBackToMainMenu)`

So pressing back from the map checks canvas dirtiness before leaving to the main menu.

### 15.2 Creating a new canvas from the picker

`requestNewCanvasWithCloseCheck(...)` in [`MapScreenCanvasCloseSupport.kt`](../../app/src/main/java/com/dmcdev/yama/map/screen/MapScreenCanvasCloseSupport.kt):

after confirmation it:
- clears tracked line
- clears the active canvas session
- replaces the current region WIP draft with blank `CanvasDraft()`
- dismisses picker
- enters draw mode

So “New canvas” is not just clearing the live editor; it also resets that region’s WIP bucket.

### 15.3 Opening a saved canvas from the picker

`requestSavedCanvasOpenWithCloseCheck(...)`:

- if chosen canvas id equals `currentCanvasSourceId`, skip prompt and just re-enter draw mode
- otherwise dirty-check first
- after confirmation, clear tracked line, load the selected saved canvas, dismiss picker, enter draw mode

### 15.4 Library-triggered canvas open while already on map

[`MapScreenLibraryOpenEffect.kt`](../../app/src/main/java/com/dmcdev/yama/map/screen/MapScreenLibraryOpenEffect.kt) waits until the requested region becomes active, then calls the same save/close support path to open the selected canvas.

## 16. Loading a saved canvas into the active session

`loadSavedCanvasIntoSession(...)` in [`MapScreenCanvasCloseSupport.kt`](../../app/src/main/java/com/dmcdev/yama/map/screen/MapScreenCanvasCloseSupport.kt):

- `canvasState.loadCanvas(savedCanvas.drawings)`
- `currentCanvasSourceId = savedCanvas.id`
- `currentCanvasInfo = savedCanvas.info`
- `wipCanvasesByRegion[regionId] = CanvasDraft(sourceCanvasId, info, drawings)`

Notice that this seeds the region WIP bucket from the saved canvas immediately.
That makes later dirty checks compare against the correct baseline, not against blank.

## 17. Explicit save flow (toolbar / save dialog)

The save dialog UI is [`CanvasSaveDialog`](../../app/src/main/java/com/dmcdev/yama/draw/CanvasDialogs.kt):

- title: `Save canvas`
- text field label: `Canvas name`
- save disabled if trimmed name is empty
- helper text says a different name creates a new canvas

Open behavior:
- `openSaveCanvasDialog(...)` prefills the dialog with `currentCanvasName.orEmpty()`

Confirm behavior in [`MapScreenDialogEventBuilder.kt`](../../app/src/main/java/com/dmcdev/yama/map/screen/MapScreenDialogEventBuilder.kt):

1. trim the requested name
2. if empty, do nothing
3. call `resolveCanvasIdForSave(...)`
4. save via repository
5. update `currentCanvasSourceId`
6. update `currentCanvasInfo`
7. replace the current region draft with `snapshotCurrentDraft(savedCanvas.id, savedCanvas.name)`
8. refresh the saved canvas list
9. hide save dialog
10. continue any pending close action

### 17.1 `resolveCanvasIdForSave(...)` rule

[`CanvasSavePolicy.kt`](../../app/src/main/java/com/dmcdev/yama/draw/CanvasSavePolicy.kt):

- overwrite only if:
  - current canvas id exists
  - current draft name is nonblank
  - requested name equals the current draft name after trim
- otherwise save as a new canvas

This means **explicit Save** can overwrite the currently linked saved canvas using the current draft title as the identity check.

## 18. Close-prompt save flow is stricter than explicit save

When the user chooses **Save** from the unsaved-changes dialog, Android first calls `resolveCanvasCloseSaveDecision(...)` in [`MapScreenCanvasCloseSupport.kt`](../../app/src/main/java/com/dmcdev/yama/map/screen/MapScreenCanvasCloseSupport.kt).

This is stricter than normal save.

It only allows silent overwrite when:
- current canvas id exists
- requested name is nonblank
- saved canvas still exists
- and either:
  - current draft name is blank, or
  - requested name still resolves against the **saved canvas’s original name**

If that safe-overwrite check fails:
- Android closes the unsaved dialog
- opens `CanvasSaveDialog`
- prefills it with current draft name, or the saved canvas name if the draft name is blank

Tests locking this:
- `resolveCanvasCloseSaveDecision_overwritesWhenNameUnchanged`
- `resolveCanvasCloseSaveDecision_usesSavedNameWhenDraftNameBlank`
- `resolveCanvasCloseSaveDecision_blocksOverwriteWhenDraftRenamed`
  in [`MapScreenCanvasCloseSupportTest.kt`](../../app/src/test/java/com/dmcdev/yama/map/screen/MapScreenCanvasCloseSupportTest.kt)

### Why this matters

Android distinguishes between:

- **explicit save**: the user intentionally opened save UI, so overwrite can follow current draft naming
- **save while closing**: the app is protecting against accidental overwrite of a renamed saved canvas, so it may force a “save as” dialog instead

This nuance should be preserved if parity matters.

## 19. Dismissing the save dialog cancels pending close

In [`MapScreenDialogEventBuilder.kt`](../../app/src/main/java/com/dmcdev/yama/map/screen/MapScreenDialogEventBuilder.kt):

- `onDismissSaveCanvas` hides the save dialog
- then calls `cancelPendingCanvasClose()`

So if the save dialog came from a close attempt, pressing cancel aborts the whole close flow.
It does not continue with discard.

## 20. Draft title/notes editing vs saved-canvas info editing

Android has **two canvas info editor targets** in [`CanvasInfoEditorState.kt`](../../app/src/main/java/com/dmcdev/yama/map/screen/CanvasInfoEditorState.kt):

- `Draft`
- `SavedCanvas`

### 20.1 Draft info editor

Opened by `openDraftCanvasInfoEditor(...)` in [`MapScreenDrawingActions.kt`](../../app/src/main/java/com/dmcdev/yama/map/screen/MapScreenDrawingActions.kt).

Rules:
- confirm label is `Close`
- blank title is allowed
- confirming writes directly into the active session via `applyDraftCanvasInfoToSession(...)`
- if a region is active, it also updates that region's WIP draft entry immediately

This does **not** save to persistent storage.
It only mutates the in-memory draft/session metadata.

### 20.2 Saved canvas info editor

Opened by `openSavedCanvasInfoEditor(...)`.

Rules:
- confirm label is `Apply` when changed, otherwise `Close`
- nonblank title is required
- confirming saves back through `CanvasRepository.saveCanvas(...)` with the same canvas id
- `syncSavedCanvasToDrafts(...)` updates any matching WIP draft and the active session if they are linked to that saved canvas id

This is important:
- editing saved-canvas metadata elsewhere can change the active draft metadata if that draft is linked to the same `sourceCanvasId`

## 21. Save/discard prompt for info editors

Dismissing canvas info with changes is a separate save/discard flow from the main canvas close flow.

[`MapScreenDialogEventBuilder.kt`](../../app/src/main/java/com/dmcdev/yama/map/screen/MapScreenDialogEventBuilder.kt):

- `requestCanvasInfoDismiss(...)` checks `hasCanvasInfoChanges(...)`
- if changed, sets `PendingInfoDismissTarget.Canvas`
- otherwise dismisses immediately

`MapScreenDialogs.kt` then shows a generic save-changes dialog:
- `Canvas info has unsaved changes. Save before closing?`

This flow is only for the editor sheet/dialog itself.
It is not the same as “save the canvas document.”

## 22. Region-open reset behavior

When a different map region is opened, Android can fully reset the active drawing session.

The decision point is in:
- `MapScreenOnlineRegionOpenEffect(...)`
- `MapScreenOfflineRegionOpenEffect(...)`
  from [`MapScreenEffects.kt`](../../app/src/main/java/com/dmcdev/yama/map/screen/MapScreenEffects.kt)

They compute:
- `nextMapOpenKey`
- compare against `drawingCanvasSession.lastOpenedMapRegionKey`
- use `shouldDiscardWipForRegionOpen(...)`

`shouldDiscardWipForRegionOpen(...)` in [`MapStylePolicy.kt`](../../app/src/main/java/com/dmcdev/yama/MapStylePolicy.kt) is simple:
- discard when both keys are non-null and different

So changing map-open key means the active drawing session is reset for the region transition path.

## 23. What reset-for-region-open actually clears

`resetDrawingSessionForRegionOpen(...)` in [`MapScreenDrawingActions.kt`](../../app/src/main/java/com/dmcdev/yama/map/screen/MapScreenDrawingActions.kt) does a lot.

If `discardCurrentDraft` is true:
- remove the loaded region's WIP draft from `wipCanvasesByRegion`
- mark `pendingDiscardedCanvasRegionId`

Else:
- cache the current draft for the loaded region

Then always:
- clear tracked line
- cancel active stroke
- clear active canvas session
- set `loadedCanvasRegionId = null`
- `drawingCanvasState.resetToDefaults(resetHistory = true)`
- set activity state to default
- restore overlay visibility from persisted map session value
- hide canvas picker
- dismiss recording picker
- hide save-canvas dialog
- clear export dialog context
- clear pending export requests
- set `skipDraftRestoreForNextRegionLoad = true`

This is the main “hard reset” path for region changes.

## 24. Region effect restore coordination

After region navigation, [`MapScreenCanvasRegionEffect`](../../app/src/main/java/com/dmcdev/yama/map/screen/MapScreenEffects.kt) coordinates the next load.

It:
- optionally removes a discarded region draft
- detects whether the region changed
- caches the previous region if needed
- refreshes saved canvases for the new region
- if region is null, clears active canvas
- if region changed and `skipDraftRestoreForNextRegionLoad == false`, auto-loads the region draft
- sets `loadedCanvasRegionId`
- clears one-shot coordination flags

### Important parity detail

After `resetDrawingSessionForRegionOpen(...)`, the code sets `skipDraftRestoreForNextRegionLoad = true`.
So the next region load intentionally skips one automatic draft restore pass.

In practice this means:
- region navigation resets the live session
- the next region becomes active
- draw mode can later explicitly restore that region’s WIP via `beginDrawingForActiveRegion(...)`

Do not model region change as “always auto-open last draft.”
Android is more conservative than that.

## 25. Library cross-region open uses a shell-level save/discard gate

There is a second close/save/discard flow in [`MapShellScreen.kt`](../../app/src/main/java/com/dmcdev/yama/MapShellScreen.kt).

This exists because the user can be in the main-menu library and request a canvas in another region while a dirty draft still exists in the current map session.

Flow:

1. user taps a library canvas row
2. shell builds `PendingLibraryMapOpenRequest`
3. if target region is unavailable, stop
4. load saved canvases for the current region
5. if current region differs from target region **and** current draft is dirty:
   - store `PendingLibraryCanvasNavigation`
   - prefill `libraryCanvasSaveName`
   - show shell-level `Save canvas changes?` dialog
6. otherwise navigate directly

Important nuance:
- shell only gates the cross-region case here
- same-region canvas switching is handled later by the map-screen close support path

## 26. Library shell save/discard behavior

In [`MapShellScreen.kt`](../../app/src/main/java/com/dmcdev/yama/MapShellScreen.kt):

### Save from shell dialog
- compute `resolveCanvasCloseSaveDecision(...)`
- if safe overwrite allowed:
  - save immediately through repository
  - update session source id/info
  - refresh the current region WIP draft snapshot
  - continue navigation with `discardCurrentDraft = true`
- else:
  - open shell-level `CanvasSaveDialog`

### Discard from shell dialog
- `continuePendingLibraryCanvasNavigation(discardCurrentDraft = true)`

### Cancel
- abandon navigation and close dialogs

### Save from shell save dialog
- save with `resolveCanvasIdForSave(...)`
- update session source id/info
- refresh current region WIP draft snapshot
- continue navigation with discard of the old region draft

This logic intentionally mirrors the in-map save/close rules, but it lives at the shell layer because the app may still be outside the map route.

## 27. How library open waits for the requested region

`PendingLibraryMapOpenRequest` and `resolvePendingLibraryMapOpenAction(...)` live in [`LibraryMapOpenRequest.kt`](../../app/src/main/java/com/dmcdev/yama/library/LibraryMapOpenRequest.kt).

`MapScreenLibraryOpenEffect(...)` waits until:
- `activeCanvasRegionId == request.regionId` for canvases
- `activeRecordingRegionId == request.regionId` for recordings

Only then does it actually open the requested target and consume the request token.

Tests locking this:
- [`LibraryMapOpenRequestTest.kt`](../../app/src/test/java/com/dmcdev/yama/library/LibraryMapOpenRequestTest.kt)

This is important for iOS if map-region switching is async.
The open request should be latched until the correct region is active.

## 28. Deleting or updating a saved canvas while drafts exist

Android keeps drafts and saved canvases loosely linked by `sourceCanvasId`.

### 28.1 Delete case

`detachDeletedCanvasFromDrafts(...)` in [`MapScreenDrawingActions.kt`](../../app/src/main/java/com/dmcdev/yama/map/screen/MapScreenDrawingActions.kt):

- if a region draft points at the deleted canvas id, set `sourceCanvasId = null`
- if the active session points at the deleted canvas id, set `currentCanvasSourceId = null`
- keep the draft drawings/info

So deleting a saved canvas does **not** delete the WIP draft.
It converts the draft into an unlinked unsaved draft.

### 28.2 Saved metadata update case

`syncSavedCanvasToDrafts(...)`:
- if a draft links to that saved canvas id, replace the draft info
- if the active session links to that id in the active region, replace `currentCanvasInfo`

So metadata edits to a saved canvas propagate into linked drafts.

## 29. Behavior locked by tests

Best tests for this slice:

- [`DrawingCanvasSessionStateTest.kt`](../../app/src/test/java/com/dmcdev/yama/draw/DrawingCanvasSessionStateTest.kt)
  - restore source id/info/drawings
  - selection not persisted
- [`MapScreenCanvasCloseSupportTest.kt`](../../app/src/test/java/com/dmcdev/yama/map/screen/MapScreenCanvasCloseSupportTest.kt)
  - dirty-check rules
  - overwrite-vs-save-as rules
  - new/open flows through the close gate
- [`MapScreenDrawingActionsTest.kt`](../../app/src/test/java/com/dmcdev/yama/map/screen/MapScreenDrawingActionsTest.kt)
  - session reset basics
  - draft info application
  - sync-to-drafts behavior
- [`MapScreenDialogEventBuilderTest.kt`](../../app/src/test/java/com/dmcdev/yama/map/screen/MapScreenDialogEventBuilderTest.kt)
  - draft vs saved info editor rules
- [`CanvasPersistenceTest.kt`](../../app/src/test/java/com/dmcdev/yama/draw/CanvasPersistenceTest.kt)
  - persistence shape and compatibility
- [`LibraryMapOpenRequestTest.kt`](../../app/src/test/java/com/dmcdev/yama/library/LibraryMapOpenRequestTest.kt)
  - region-ready gating for library opens

## 30. Porting checklist

Preserve all of these if parity matters:

- one shared in-memory drawing session object
- separate concepts for active session, per-region WIP draft, and persisted saved canvas
- region drafts keyed by online region id / offline `sourceRegionId`
- WIP draft restore preserves drawings + draft info + undo/redo, but not selection/mode/active stroke
- active stroke is discarded when leaving draw mode; it is not cached into WIP
- closing draw mode caches WIP without forcing save/discard
- dirty detection compares current draft against saved baseline by drawings/info only
- metadata-only draft changes count as dirty
- explicit Save and close-prompt Save are **not** the same overwrite policy
- renaming a linked saved canvas can force save-as in close flow
- new canvas replaces the region WIP bucket with a blank draft after confirmation
- opening the same saved canvas id skips the close prompt
- loading a saved canvas seeds the region WIP draft immediately
- deleting a saved canvas unlinks, but does not destroy, matching WIP drafts
- saved-canvas metadata edits propagate into linked drafts
- region change reset is coordinated separately from later draft restore
- library cross-region open has its own shell-level save/discard gate
- library open requests wait until the destination region is actually active before opening the canvas

## 31. Best file reading order for an iOS implementation

Read in this order:

1. [`DrawingCanvasSessionState.kt`](../../app/src/main/java/com/dmcdev/yama/draw/DrawingCanvasSessionState.kt)
2. [`CanvasDraft.kt`](../../app/src/main/java/com/dmcdev/yama/draw/CanvasDraft.kt)
3. [`MapScreenCanvasCloseSupport.kt`](../../app/src/main/java/com/dmcdev/yama/map/screen/MapScreenCanvasCloseSupport.kt)
4. [`MapScreenDrawingActions.kt`](../../app/src/main/java/com/dmcdev/yama/map/screen/MapScreenDrawingActions.kt)
5. [`MapScreenEffects.kt`](../../app/src/main/java/com/dmcdev/yama/map/screen/MapScreenEffects.kt)
6. [`MapScreenDialogEventBuilder.kt`](../../app/src/main/java/com/dmcdev/yama/map/screen/MapScreenDialogEventBuilder.kt)
7. [`CanvasSavePolicy.kt`](../../app/src/main/java/com/dmcdev/yama/draw/CanvasSavePolicy.kt)
8. [`CanvasPersistence.kt`](../../app/src/main/java/com/dmcdev/yama/draw/CanvasPersistence.kt)
9. [`MapShellScreen.kt`](../../app/src/main/java/com/dmcdev/yama/MapShellScreen.kt)
10. [`LibraryMapOpenRequest.kt`](../../app/src/main/java/com/dmcdev/yama/library/LibraryMapOpenRequest.kt)

Then validate behavior with:

- [`DrawingCanvasSessionStateTest.kt`](../../app/src/test/java/com/dmcdev/yama/draw/DrawingCanvasSessionStateTest.kt)
- [`MapScreenCanvasCloseSupportTest.kt`](../../app/src/test/java/com/dmcdev/yama/map/screen/MapScreenCanvasCloseSupportTest.kt)
- [`MapScreenDrawingActionsTest.kt`](../../app/src/test/java/com/dmcdev/yama/map/screen/MapScreenDrawingActionsTest.kt)
- [`MapScreenDialogEventBuilderTest.kt`](../../app/src/test/java/com/dmcdev/yama/map/screen/MapScreenDialogEventBuilderTest.kt)
- [`CanvasPersistenceTest.kt`](../../app/src/test/java/com/dmcdev/yama/draw/CanvasPersistenceTest.kt)
- [`LibraryMapOpenRequestTest.kt`](../../app/src/test/java/com/dmcdev/yama/library/LibraryMapOpenRequestTest.kt)
