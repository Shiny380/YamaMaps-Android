# Canvases Gesture Model + Hit Testing

**Android source code is the source of truth.**
This document is a porting guide for the current Android implementation and should be read alongside the source.

## Primary source files

Core implementation:
- [`DrawingGestureOverlay.kt`](../../app/src/main/java/com/dmcdev/yama/draw/DrawingGestureOverlay.kt)
- [`DrawingHitTesting.kt`](../../app/src/main/java/com/dmcdev/yama/draw/DrawingHitTesting.kt)
- [`DrawingVisibleHandles.kt`](../../app/src/main/java/com/dmcdev/yama/draw/DrawingVisibleHandles.kt)
- [`DrawingCanvasState.kt`](../../app/src/main/java/com/dmcdev/yama/draw/DrawingCanvasState.kt)
- [`DrawingCanvasOverlay.kt`](../../app/src/main/java/com/dmcdev/yama/draw/DrawingCanvasOverlay.kt)
- [`DrawingGeometry.kt`](../../app/src/main/java/com/dmcdev/yama/draw/DrawingGeometry.kt)
- [`DrawingMeasurements.kt`](../../app/src/main/java/com/dmcdev/yama/draw/DrawingMeasurements.kt)
- [`DrawingPathSnap.kt`](../../app/src/main/java/com/dmcdev/yama/draw/DrawingPathSnap.kt)
- [`PathSnapModels.kt`](../../app/src/main/java/com/dmcdev/yama/draw/snap/PathSnapModels.kt)

Map integration:
- [`MapScreenContent.kt`](../../app/src/main/java/com/dmcdev/yama/map/screen/MapScreenContent.kt)
- [`MapScreenComposition.kt`](../../app/src/main/java/com/dmcdev/yama/map/screen/MapScreenComposition.kt)
- [`MapScreenEffects.kt`](../../app/src/main/java/com/dmcdev/yama/map/screen/MapScreenEffects.kt)

Tests that lock behavior:
- [`DrawingGestureOverlayTest.kt`](../../app/src/test/java/com/dmcdev/yama/draw/DrawingGestureOverlayTest.kt)
- [`DrawingHitTestingTest.kt`](../../app/src/test/java/com/dmcdev/yama/draw/DrawingHitTestingTest.kt)
- [`DrawingVisibleHandlesTest.kt`](../../app/src/test/java/com/dmcdev/yama/draw/DrawingVisibleHandlesTest.kt)
- [`DrawingCanvasStateTest.kt`](../../app/src/test/java/com/dmcdev/yama/draw/DrawingCanvasStateTest.kt)
- [`DrawingPathSnapTest.kt`](../../app/src/test/java/com/dmcdev/yama/draw/DrawingPathSnapTest.kt)

## 1. Big picture

There are **three separate layers** involved in canvas gestures:

1. **Persistent canvas model** in [`DrawingCanvasState.kt`](../../app/src/main/java/com/dmcdev/yama/draw/DrawingCanvasState.kt)
   - owns drawings, active in-progress stroke, selection, continuation state, undo/redo, and edit transactions.
2. **Visual map overlay** in [`DrawingCanvasOverlay.kt`](../../app/src/main/java/com/dmcdev/yama/draw/DrawingCanvasOverlay.kt)
   - draws committed drawings, previews, and edit handles on the map.
3. **Touch ownership overlay** in [`DrawingGestureOverlay.kt`](../../app/src/main/java/com/dmcdev/yama/draw/DrawingGestureOverlay.kt)
   - sits above the map and decides whether a gesture belongs to the map or to the drawing system.

In [`MapScreenContent.kt`](../../app/src/main/java/com/dmcdev/yama/map/screen/MapScreenContent.kt), `DrawingCanvasOverlay(...)` is rendered **inside** the `MapLibre` composable, while `DrawingGestureOverlay(...)` is rendered **above** the map view.
That means the gesture overlay is the main authority for touch routing.

## 2. Core state model

The key state in [`DrawingCanvasState.kt`](../../app/src/main/java/com/dmcdev/yama/draw/DrawingCanvasState.kt):

- `selectedMode`: current tool mode (`HAND`, `POI`, `LINE`, `POLYGON`, `RECTANGLE`, `ELLIPSE`, `ERASER`)
- `drawings`: committed drawings
- `activeStroke`: in-progress geometry being drawn or edited before commit
- `selectedDrawingId`: currently selected committed drawing
- `selectedHitTarget`: which part of the selected drawing was hit
- `activeEditTransaction`: groups a drag/edit into one undoable mutation
- `continuedDrawingSession`: marks that an active stroke is editing/extending an existing drawing instead of creating a new one
- `isFreehandContinuationActive`: UI/state flag for long-press freehand line continuation
- `isPathSnapEnabled` + `lastPathSnapAnchor`: path-snap state for line/polygon tap-add and continuation

Important mode transitions:

- Selecting any committed drawing forces `selectedMode = HAND`.
- Starting continuation switches back into the source drawing mode (`LINE` or `POLYGON`) and clears selection.
- POI placement immediately creates a committed drawing, switches back to `HAND`, and selects the new drawing.
- Completing a continuation writes back into the original drawing, then reselects it in `HAND` mode.
- Switching tools cancels active stroke and clears selection.

## 3. Gesture ownership model

The main design goal is:

- let the map keep pan/pinch/rotate when appropriate
- let the canvas take over when the user is drawing, selecting, dragging handles, or deselecting

[`DrawingGestureOverlay.kt`](../../app/src/main/java/com/dmcdev/yama/draw/DrawingGestureOverlay.kt) keeps a `GestureForwardingState` with:

- `isDelegatingToMap`
- `ignoreSinglePointerUntilUp`
- `pendingStroke`
- `pendingLineFreehandStart`
- `pendingHandleDrag`
- `activeHandleDrag`
- `lineFreehandStartActivated`

The overlay uses a common pattern:

1. On `ACTION_DOWN`, resolve what was touched.
2. If the overlay should not own it, return `false` so the map can handle it.
3. If the overlay tentatively owns it, wait for either:
   - tap/up
   - drag past touch slop
   - long-press timeout
   - second finger / multi-touch
4. If the user actually starts a map pan/gesture, the overlay synthesizes a down event into the map and starts forwarding events.

That synthetic handoff is implemented by:
- `dispatchSyntheticDownToMap(...)`
- `forwardMotionEventToMap(...)`
- `dispatchCancelToMap(...)`

This is one of the most important parity details for iOS: **ownership is not decided only on touch-down; it can switch mid-gesture once intent becomes clear.**

## 4. Action-down hit resolution

`resolveActionDown(...)` is the central touch classification function.
It returns:

- `activeStrokeDraggableTarget`
- `selectedDrawingDraggableTarget`
- `completedDrawingHit`
- `shouldHandleInOverlay`

Its input pipeline is:

1. project all committed drawings to screen space
2. compute visible-handle overrides for the selected drawing
3. try active-stroke handle hit
4. try selected-drawing draggable hit
5. try general completed-drawing hit
6. decide whether the overlay or the map owns the touch

Miss policy:

- `HAND` + no selection -> blank touch passes through to map
- `HAND` + selection -> blank touch stays in overlay so tap can deselect
- all drawing modes -> blank touch stays in overlay because it may start drawing

The pass-through hook exists in `shouldPassTouchThroughToHitTarget(...)`, but the current policy is effectively conservative: the overlay keeps ownership for edit-relevant hits.
`PASS_THROUGH_BODY_DRAGGABLE_MODES` is currently empty.

## 5. Hit target types

[`DrawingHitTesting.kt`](../../app/src/main/java/com/dmcdev/yama/draw/DrawingHitTesting.kt) defines the semantic targets:

- `DrawingBody`
- `Vertex`
- `Segment`
- `Endpoint`
- `RectangleCorner`
- `EllipseCenter`
- `EllipseAxisHandle`
- `ShapeRotateHandle`
- `LocationPuck`

`LocationPuck` exists in the model, but the current gesture overlay does not route normal drawing selection through a puck-specific hit path.
The active implementation focus is drawing geometry and edit handles.

## 6. Screen-space hit testing rules

All hit testing is done in **screen space**, not geographic space.
The map projection converts `GeoPoint -> ScreenPoint`, then hit testing works in pixels.

Default hit radii in [`DrawingHitTesting.kt`](../../app/src/main/java/com/dmcdev/yama/draw/DrawingHitTesting.kt):

- drawing body: `28px`
- vertex / endpoint handle: `30px`
- segment: `22px`
- location puck: `28px`

### Body hits

`nearestDrawingBodyHit(...)` behaves differently by geometry shape:

- single-point drawings (POI) -> distance to the projected point
- open lines -> minimum distance to any segment
- polygon / rectangle / ellipse -> `0px` if the tap is inside the filled shape, else nearest edge distance

Important parity detail:

- rectangle body hit uses the rectangle render polygon
- ellipse body hit uses the ellipse render polygon
- ellipse render geometry is a **48-segment polygon approximation**, not an analytic ellipse

So if the iOS port uses a perfect ellipse for hit testing, it may not match Android edge cases.

### Segment list generation

Closed shapes explicitly add the last-to-first segment for hit testing:

- `POLYGON`
- `RECTANGLE`
- `ELLIPSE`

Open shapes do not.

## 7. Hit priority

The main priority function is `resolvePreferredHitTarget(...)`.
Current order:

1. **endpoint hits**
2. **vertex hits**
3. **segment hits**
4. **body hit**

This priority is critical.
A tap near a line endpoint should resolve as endpoint continuation/edit, not as generic body drag or generic segment selection.

Visible-handle overrides are applied first when available, then the code falls back to the full geometry hit tests.
Those overrides matter because they map visible line endpoints to semantic `Endpoint` targets instead of generic `Vertex` targets.

## 8. Visible handle decluttering

[`DrawingVisibleHandles.kt`](../../app/src/main/java/com/dmcdev/yama/draw/DrawingVisibleHandles.kt) computes a reduced, viewport-aware handle set for:

- active line/polygon stroke
- selected committed line/polygon drawing

This is not just rendering polish; it directly affects interaction semantics.

Constants:

- viewport margin: `24px`
- minimum spacing: `28px`
- max visible handles per shape: `32`
- endpoint radius: `10px`
- intermediate radius: `8px`, shrinking down to `4px`
- spacing growth factor when too dense: `1.35x`

Algorithm:

1. project points
2. discard offscreen points, but keep a `24px` viewport margin
3. mark required handles
   - first point always when visible
   - last point when mode/context requires tail preservation
4. keep points only if they are at least `minSpacingPx` apart
5. if too many survive, increase spacing iteratively
6. if still too many, cap to `32` and sample optional handles
7. assign role/radius

Role rules:

- `START`
- `END`
- `INTERMEDIATE`

Context rules:

- active stroke: preserve both ends for line and polygon
- selected committed drawing: preserve both ends only for line
- selected polygon uses vertices, not a semantic end handle

Porting note: visible handle density affects both what the user sees **and** what the gesture overlay classifies as a draggable/continuable handle.

## 9. Handle snapshot lifecycle

The visible-handle snapshot is rebuilt from map viewport + canvas inputs.

Relevant integration:
- [`MapScreenComposition.kt`](../../app/src/main/java/com/dmcdev/yama/map/screen/MapScreenComposition.kt)
- [`MapScreenEffects.kt`](../../app/src/main/java/com/dmcdev/yama/map/screen/MapScreenEffects.kt)

Key behavior:

- `MapScreenCameraListenersEffect` increments `drawingHandleViewportVersion` on every camera idle.
- `MapScreenDrawingHandleSnapshotEffect` waits for a frame and a posted map task, then rebuilds the handle snapshot.
- the rebuild request keys off viewport version + drawings + selected drawing + selected mode + active stroke.

This is important because the gesture overlay does **not** trust stale handle positions.
Even the tests in [`DrawingGestureOverlayTest.kt`](../../app/src/test/java/com/dmcdev/yama/draw/DrawingGestureOverlayTest.kt) verify that action-down uses the **current** projection.

## 10. Per-mode gesture behavior

### 10.1 Hand mode

Handled by `handleHandGesture(...)`.

Behavior:

- cancels any active stroke immediately
- tap on drawing -> select it
- tap blank with selection -> deselect
- drag selected editable target -> edit/move in overlay
- drag blank past touch slop -> hand off to map pan
- second finger -> hand off to map multi-touch

Blank hand touch with no selection passes through to the map from the start.

### 10.2 POI mode

Handled through `handleTapToAddGesture(...)`, but POI is special in state:

- tap on map -> `startStroke(point)`
- `startStroke(...)` in POI mode immediately creates a committed POI drawing
- mode returns to `HAND`
- newly created POI becomes selected

Selected POI drag uses `DrawingBody`, not vertex handles.
Tests explicitly assert that selected POI should not resolve to vertex/endpoint handle targets.

### 10.3 Line mode

Handled through `handleTapToAddGesture(...)`.

There are **three distinct line creation flows**:

1. **tap-add line**
   - each tap appends a point
   - points closer than `20m` to the previous point are ignored
2. **long-press blank map to start freehand line**
   - only allowed when there is no active stroke and no handle target
   - on activation: starts stroke, begins freehand history group, enables freehand continuation flag, triggers haptic
   - move events append points continuously
3. **long-press line endpoint to continue existing line**
   - works for active stroke endpoints and selected committed line endpoints
   - on activation: may reverse the line, begins freehand history group, enables continuation flag, triggers haptic
   - move events append points continuously

If a drag exceeds touch slop before long-press wins, the same touch becomes a normal drag/edit or a map pan instead.
That drag-vs-long-press race is core behavior.

### 10.4 Polygon mode

Also handled by `handleTapToAddGesture(...)`.

Behavior:

- tap-add only
- no blank-map freehand long-press start
- continuation exists, but from a selected committed vertex, not from a semantic endpoint
- continuation rotates the polygon point list so the tapped vertex becomes the tail
- commit requires at least `3` points

Selected polygon supports:
- vertex dragging
- body dragging/translation
- segment/body/vertex selection

### 10.5 Rectangle / ellipse mode

Handled by `handleDragShapeGesture(...)`.

Behavior:

- touch-down stores pending stroke
- once drag exceeds touch slop, `startStroke(...)` begins using the down point
- shape preview is driven by `updateDragPoint(...)`
- on up, `finishStroke()` commits the parametric geometry

Critical parity detail:

- initial shape rotation is seeded from `-map.cameraPosition.bearing`

So rectangle/ellipse creation is screen-oriented relative to the current map bearing, not world-north oriented.

### 10.6 Eraser mode

Handled by `handleDragStrokeGesture(...)`.

Behavior:

- drag beyond touch slop starts eraser stroke
- move appends eraser points
- on up, `finishStroke()` erases intersecting drawings instead of creating a drawing
- if no stroke was actually started, tap can still select a completed drawing

Eraser specifics in [`DrawingCanvasState.kt`](../../app/src/main/java/com/dmcdev/yama/draw/DrawingCanvasState.kt):

- committed eraser stroke must have at least `2` points
- eraser hit radius is `8m`
- for non-line closed shapes, any eraser point inside the polygon counts as a hit
- otherwise it uses segment-to-segment proximity/intersection
- erasing deletes the **entire drawing**, not a partial segment

## 11. Selected drawing drag/edit semantics

`updateDrawingForHandleDrag(...)` is the main edit dispatcher.

### Active stroke editing

For active line/polygon stroke:

- visible endpoint handle on line -> `ActiveStrokeEndpoint`
- visible intermediate point -> `ActiveStrokeVertex`
- normal endpoint drag edits the endpoint in place
- long-press endpoint continuation appends new points instead of moving the endpoint
- dragging the start endpoint of an active line can reverse the stroke before continuation

### Committed line / polygon editing

- line endpoint -> `Endpoint`
- line interior vertex -> `Vertex`
- polygon vertex -> `Vertex`
- polygon body -> `DrawingBody` translation
- line body is **not** draggable as body

### Rectangle editing

- corner handles -> `RectangleCorner`
- rotate handle -> `ShapeRotateHandle`
- body -> `DrawingBody` translation

`moveCorner(...)` preserves rotation and rebuilds the rectangle from the moved corner and its opposite corner.

### Ellipse editing

- center handle -> `EllipseCenter` translation
- cardinal axis handles -> `EllipseAxisHandle`
- rotate handle -> `ShapeRotateHandle`
- body can also translate as a generic body drag

Axis handle edits happen in the ellipse's local rotated coordinate system:
- north/south adjust only `radiusYMeters`
- east/west adjust only `radiusXMeters`

### Rotation handle math

For both rectangle and ellipse:

- rotate handle sits above the shape's top anchor
- offset is `max(shapeDimension * 0.35, 48m)`
- new rotation is derived from the vector from center to handle, normalized to `[0, 360)`
- tests confirm that dragging the top handle around to the east resolves to `270°`

## 12. Continuation semantics

Continuation is model-level, not just a gesture trick.

`beginContinuation(...)` in [`DrawingCanvasState.kt`](../../app/src/main/java/com/dmcdev/yama/draw/DrawingCanvasState.kt):

- line continuation requires selected committed line + endpoint target
- polygon continuation requires selected committed polygon + vertex target
- line continuation from the start endpoint reverses point order before editing
- polygon continuation rotates the point list so extension appends at the tapped vertex
- continuation clears selection and creates `continuedDrawingSession`
- `finishStroke()` overwrites the source drawing instead of appending a new drawing entry

This overwrite behavior is easy to miss and must be preserved.

## 13. Undo/redo semantics tied to gestures

Gesture behavior is tightly coupled to undo history.

There are **two histories**:

1. committed drawing history
2. active-stroke history

Important rules:

- active line/polygon editing can undo before commit
- active-stroke handle drag records one grouped edit step via `beginActiveStrokeEdit()`
- committed drawing drag/edit records history once per edit transaction via `activeEditTransaction`
- long-press freehand line runs are grouped into one undo step using `beginFreehandHistoryGroup()` / `endFreehandHistoryGroup()`
- continuation freehand runs use the same grouping behavior

If an iOS port records history per move event instead of per transaction/run, it will feel very different.

## 14. Path snap integration

Path snap lives in [`DrawingPathSnap.kt`](../../app/src/main/java/com/dmcdev/yama/draw/DrawingPathSnap.kt) and the snap models under [`draw/snap`](../../app/src/main/java/com/dmcdev/yama/draw/snap/PathSnapModels.kt).

Current gesture integration:

- only line and polygon support tap path snap
- `resolveTapAddPathAction(...)` returns:
  - `AppendRaw`
  - `AppendSnapped`
  - `NoOp`
- `NoOp` is used for zero-length continuation snaps
- continuation can seed a snap anchor from the current tail point via `seedContinuationPathSnapAnchor(...)`
- that seed is only kept if the snapped anchor reprojects back within `1m` of the tail

Hidden-but-real detail:

- the path snap toggle row logic exists
- but the actual toggle button in [`DrawingControls.kt`](../../app/src/main/java/com/dmcdev/yama/draw/DrawingControls.kt) is currently guarded by `if (false)`

So the snap code path exists and is tested, but the current Android UI does not visibly expose the toggle button.

## 15. Rendering vs gesture source of truth

[`DrawingCanvasOverlay.kt`](../../app/src/main/java/com/dmcdev/yama/draw/DrawingCanvasOverlay.kt) renders edit handles and, for selected point-list drawings, also marks some handle circles as draggable map annotations.

However, the higher-level touch ownership and the more complete edit/continuation behavior live in [`DrawingGestureOverlay.kt`](../../app/src/main/java/com/dmcdev/yama/draw/DrawingGestureOverlay.kt).
For parity, treat the gesture overlay logic as the primary behavioral source of truth.

In practice the iOS port does not need to copy Android's exact layering implementation, but it **does** need to preserve these outcomes:

- selection vs map-pass-through rules
- drag-vs-long-press disambiguation
- line endpoint continuation semantics
- freehand history grouping
- visible-handle decluttering and role assignment
- screen-space hit priority

## 16. Porting checklist

Preserve all of the following if the goal is behavior parity:

- touch ownership can switch from overlay to map after touch-down
- blank hand-mode tap passes through unless a drawing is selected
- blank selected-hand-mode tap deselects
- line endpoints outrank vertices/segments/body in hit priority
- ellipse body hit uses polygon approximation, not analytic ellipse math
- selected line body is not draggable, but polygon/POI body is
- rectangle/ellipse creation seeds rotation from negative map bearing
- long-press blank map starts freehand **line only**
- long-press line endpoint starts continuation freehand
- polygon continuation rotates point order before extension
- line continuation from the start endpoint reverses point order before extension
- continuation overwrites the original drawing on commit
- active-stroke freehand runs undo as grouped chunks
- committed drag edits undo once per edit transaction
- point insertion is filtered by the `20m` minimum spacing rule
- eraser deletes whole drawings using `8m` geometric proximity/intersection tests
- visible handle density is viewport-aware and capped

## 17. Best files to read first when implementing on iOS

Read in this order:

1. [`DrawingGestureOverlay.kt`](../../app/src/main/java/com/dmcdev/yama/draw/DrawingGestureOverlay.kt)
2. [`DrawingCanvasState.kt`](../../app/src/main/java/com/dmcdev/yama/draw/DrawingCanvasState.kt)
3. [`DrawingHitTesting.kt`](../../app/src/main/java/com/dmcdev/yama/draw/DrawingHitTesting.kt)
4. [`DrawingVisibleHandles.kt`](../../app/src/main/java/com/dmcdev/yama/draw/DrawingVisibleHandles.kt)
5. [`DrawingGeometry.kt`](../../app/src/main/java/com/dmcdev/yama/draw/DrawingGeometry.kt)
6. [`DrawingPathSnap.kt`](../../app/src/main/java/com/dmcdev/yama/draw/DrawingPathSnap.kt)
7. [`MapScreenContent.kt`](../../app/src/main/java/com/dmcdev/yama/map/screen/MapScreenContent.kt)
8. [`MapScreenEffects.kt`](../../app/src/main/java/com/dmcdev/yama/map/screen/MapScreenEffects.kt)

Then validate your understanding against:

- [`DrawingGestureOverlayTest.kt`](../../app/src/test/java/com/dmcdev/yama/draw/DrawingGestureOverlayTest.kt)
- [`DrawingHitTestingTest.kt`](../../app/src/test/java/com/dmcdev/yama/draw/DrawingHitTestingTest.kt)
- [`DrawingVisibleHandlesTest.kt`](../../app/src/test/java/com/dmcdev/yama/draw/DrawingVisibleHandlesTest.kt)
- [`DrawingCanvasStateTest.kt`](../../app/src/test/java/com/dmcdev/yama/draw/DrawingCanvasStateTest.kt)
- [`DrawingPathSnapTest.kt`](../../app/src/test/java/com/dmcdev/yama/draw/DrawingPathSnapTest.kt)
