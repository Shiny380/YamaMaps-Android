# Map Planning Tools Roadmap

## Purpose
This document is the canonical long-form handoff for implementing the map planning tool improvements over multiple days, sessions, and context windows.

It captures the decisions already made during planning so future workers do not need to rediscover the architecture, tradeoffs, or sequencing.

Unless product requirements change, implementation should follow this document rather than re-planning the same work.

## Source Request
The requested roadmap items are:

1. highlight points in incomplete line/shape
2. make lines/shapes selectable
3. show points for lines/shapes and be able to move them
4. add new points to line and polygon
5. remove points from line and polygon
6. ability to continue line/freehand line from last point
7. ability to combine freehand and line tool lines in the same shape/line
8. be able to start line/freehand from current location
9. set segment points in a line

Additional original notes:

- `pencil` should henceforth be called `freehand`
- each improvement will eventually be implemented sequentially by separate workers
- the plan needs to preserve enough context that later workers can continue without the original planning session

## Current Repo Context

### Relevant Files
- Drawing state: `app/src/main/java/com/example/mapapp/draw/DrawingCanvasState.kt`
- Session-scoped draft owner: `app/src/main/java/com/example/mapapp/draw/DrawingCanvasSessionState.kt`
- In-memory draft model: `app/src/main/java/com/example/mapapp/draw/CanvasDraft.kt`
- Saved canvas persistence: `app/src/main/java/com/example/mapapp/draw/CanvasPersistence.kt`
- Drawing gestures: `app/src/main/java/com/example/mapapp/draw/DrawingGestureOverlay.kt`
- Drawing rendering: `app/src/main/java/com/example/mapapp/draw/DrawingCanvasOverlay.kt`
- Drawing palette / tool controls: `app/src/main/java/com/example/mapapp/draw/DrawingControls.kt`
- Save/picker dialogs: `app/src/main/java/com/example/mapapp/draw/CanvasDialogs.kt`
- Main map and draw wiring: `app/src/main/java/com/example/mapapp/Map.kt`
- Existing unit tests:
  - `app/src/test/java/com/example/mapapp/draw/DrawingCanvasStateTest.kt`
  - `app/src/test/java/com/example/mapapp/draw/DrawingCanvasSessionStateTest.kt`
  - `app/src/test/java/com/example/mapapp/draw/DrawingGestureOverlayTest.kt`

### Important Current-State Limitations
- `MapDrawing` is currently only:
  - `id`
  - `mode`
  - `points`
  - `color`
- There is no selected drawing state, selected vertex state, selected segment state, or edit transaction state.
- `DrawingCanvasState.activeStroke` is the only in-progress edit concept.
- Rectangle and ellipse are currently committed as derived vertex lists, not canonical editable shape models.
- Save/load is Gson-backed through `SavedCanvas` and `CanvasDraft`.
- `CanvasDraft` and `SavedCanvas` currently persist drawings and history only.
- Selection state is not persisted today.
- `DrawMode.PENCIL` still exists and is threaded through state, gestures, rendering, controls, and tests.

### Current Behavior Notes From Repo Inspection
- `DrawingGestureOverlay` fully sits on top of the map while in draw mode and owns gesture arbitration.
- `DrawingCanvasOverlay` currently renders:
  - committed drawings
  - one active preview
- Only polygons currently render visible point circles.
- Lines and freehand strokes are both rendered as plain polylines.
- `LINE` and `POLYGON` have special in-progress undo/redo support.
- Existing post-commit edits do not exist; history is snapshot-based at the whole-canvas level.

## Decisions Already Made
These decisions were made during planning and should be treated as locked unless product requirements explicitly change.

### Selection Defaults
- Selection is single-select only.
- Overlapping hits use nearest-hit behavior.
- Selection clears on:
  - tool change
  - `loadCanvas`
  - `clear`
  - region/canvas switch
  - target drawing disappearance

### Location Start
- Starting from current location should use location-puck hit-testing as the primary interaction.
- A required explicit toggle is not part of the first implementation.

### Compatibility / Migration
- No backward-compatibility work is required for old local drawing saves or drafts.
- It is acceptable for old saved canvases/drafts to stop loading after schema and enum changes.

### Shape Editing Model
- Rectangle and ellipse editing should use a parametric internal model.
- Ramani/MapLibre only need final render vertices, so parametric source data should be converted to renderable point lists.
- Raw vertices remain fine for rendering but are the wrong source of truth for constrained editing.

### Mixed Paths
- Mixed freehand/line paths must preserve per-segment provenance.
- Provenance is not just for rendering; it must support future edits and hit-testing behavior.

### Segment Points
- Segment points are metadata for future measurement.
- Segment points are not geometry-splitting points.

### Undo
- One completed edit gesture equals one undo step.
- Undo/redo should restore geometry/data changes, not transient selection state.

## Why Parametric Rectangle/Ellipse Models Were Chosen
This was explicitly questioned during planning.

Ramani/MapLibre do not force one model or the other here. They only need final vertices to render.

The reason to prefer a parametric internal model is the requested edit behavior:

- rectangle must remain constrained as a rectangle while handles move
- ellipse must support center dragging plus four one-axis resize handles

If rectangle/ellipse remain raw vertex clouds as the canonical editable source, later tasks would have to repeatedly reverse-engineer:

- what the intended rectangle bounds were
- what the intended ellipse center/radii were
- which vertices are true control handles versus just sampled render vertices

That creates repeated reconstruction bugs across:

- selection
- dragging
- add/remove-point rules
- continuation rules
- undo
- hit-testing

The better fit is:

- keep a parametric edit model internally
- derive the render vertices for Ramani/MapLibre when drawing

## Shared Architecture Foundations
Several roadmap items overlap on the same seams. These foundations should exist before the later feature tasks pile more logic onto the draw stack.

### 1. Screen-Space Hit Testing
Add a reusable hit-testing module under `draw/` that operates in screen space.

It should support these target types:
- drawing body
- vertex handle
- segment
- endpoint
- location puck

It should be reusable across:
- drawing selection
- vertex selection
- endpoint continuation
- plus action for inserting points
- slash action for segment points
- current-location start

Reason:
- existing geometry helpers are mostly eraser-oriented and meter-based
- endpoint/segment selection is more stable in screen space than geodesic thresholding
- the location puck is also fundamentally a screen-space target

### 2. Transient Edit State
Add ephemeral selection/edit state beside the existing drawing/session state.

This state should include at minimum:
- selected drawing id
- selected vertex/segment/endpoint target
- pending contextual action target
- active edit transaction state

This state must not be serialized into:
- `CanvasDraft`
- `SavedCanvas`

Reason:
- many roadmap items need a common selected target
- selection is a UI/session concept, not saved geometry
- persisting it would create stale state across sessions and canvases

### 3. Canonical Geometry Models
Open paths and parametric shapes need better source models.

#### Open Paths
Open-path drawings need canonical geometry plus per-segment provenance so a single path can mix:
- `FREEHAND`
- `LINE`

#### Rectangle / Ellipse
Rectangle and ellipse need canonical parametric source data for editing.

Render vertices should remain derived.

### 4. Atomic Post-Commit Edit Transactions
Post-commit edits must go through centralized mutation APIs in `DrawingCanvasState`.

Each completed edit should become one history entry:
- one drag
- one point insertion
- one point deletion
- one continuation action
- one segment-point add/remove action

Reason:
- current history is snapshot-based
- later edit features will become inconsistent if they bypass the same mutation path

## Recommended Implementation Order
The original roadmap was 1 through 9, but the technical dependency order should be:

1. foundation epic: shared selection/edit state + shared hit-testing + clear rules
2. improvement 2: select completed lines/shapes
3. improvement 1: highlight points in incomplete line/shape
4. improvement 3: show and move points
5. improvement 5: remove points from line/polygon
6. improvement 4: add points to line/polygon
7. improvement 6: continue line/freehand from endpoints
8. improvement 8: start line/freehand from current location
9. improvement 7: combine freehand and line segments, and rename `PENCIL` to `FREEHAND`
10. improvement 9: add segment points

### Why This Order
- Selection must exist before post-commit edit workflows are sane.
- Highlighting incomplete shapes can reuse the new visual/edit conventions without introducing deeper model changes.
- Moving points establishes the real edit semantics before add/remove/continue build on them.
- Delete and insert point features depend on selected vertex/segment targeting.
- Continuation depends on endpoint targeting and stable open-path editing.
- Current-location start is mostly an input-routing layer and can come after the generic hit-test foundation.
- Mixed-path provenance should arrive once continuation is real, because continuation is where mixed-path data becomes valuable.
- Segment points should come after segment selection and contextual action patterns already exist.

## Useful Repeated Findings From Planning
These points were repeated independently by multiple planning passes and should be treated as strong signals.

- Do not bolt features directly onto `MapDrawing` without first adding shared edit state and hit-testing.
- Rectangle/ellipse editing should not use raw render vertices as the canonical editable source.
- Selection should remain ephemeral.
- Current-location start is best implemented as puck hit-testing, not a mode toggle.
- The `PENCIL` rename should be folded into the mixed-path work rather than handled as a standalone cleanup.
- Segment points should be modeled as durable line-child metadata, not a transient palette toggle.
- Segment-point references must not rely only on mutable point indexes.

## Task Briefs For Workers
Each task below is written to be handed directly to a future worker/sub-agent.

---

## Task 1: Foundation Epic

### Goal
Create the shared selection/edit foundation the later roadmap items depend on.

### Likely Files Touched
- `app/src/main/java/com/example/mapapp/draw/DrawingCanvasState.kt`
- `app/src/main/java/com/example/mapapp/draw/DrawingCanvasSessionState.kt`
- new helper file(s) under `app/src/main/java/com/example/mapapp/draw/`
- `app/src/main/java/com/example/mapapp/Map.kt`
- tests under `app/src/test/java/com/example/mapapp/draw/`

### Required Changes
- Add transient selection/edit state.
- Add reusable screen-space hit-testing API and target types.
- Add clear/reset rules for selection/edit state.
- Add centralized mutation entry points for future post-commit edits.

### Required State Additions
- selected drawing id
- selected hit target
- pending contextual action target
- active edit transaction marker

### Required Reset Rules
Selection/edit state must clear on:
- tool change
- `loadCanvas`
- `clear`
- region switch
- canvas switch
- target removal

### Explicit Non-Goals
- no final rectangle/ellipse editing yet
- no continuation yet
- no segment points yet
- no freehand rename yet

### Tests Required
- selection clear-on-reset rules
- state not persisted with drafts
- hit-test output contract

### Acceptance Criteria
- later tasks can target a selected drawing/vertex/segment without inventing their own state
- selection does not leak across tools or canvases
- no selection/edit state is serialized

### Before Coding, Read These Files First
- `DrawingCanvasState.kt`
- `DrawingCanvasSessionState.kt`
- `DrawingGestureOverlay.kt`
- `Map.kt`

### Do Not Change
- persistence schemas yet unless absolutely necessary for this foundation
- rectangle/ellipse geometry behavior yet

### Escalate Immediately If
- the selection state seems impossible to keep ephemeral without breaking existing flows
- the chosen hit-testing abstraction cannot support both drawing hits and location-puck hits

---

## Task 2: Improvement 2 - Select Completed Shapes

### Goal
Allow completed lines/shapes to be selected by tap, show a selected halo, and open a minimized bottom sheet.

### Requirements
- selection only when a new shape is not currently being made
- single nearest-hit selection
- selected halo around the chosen drawing
- minimized modal bottom sheet shown when selected

### Likely Files Touched
- `DrawingCanvasState.kt`
- `DrawingCanvasOverlay.kt`
- `DrawingGestureOverlay.kt`
- `CanvasDialogs.kt` or a new selection-sheet file
- `Map.kt`

### Interaction Rules
- if `activeStroke` exists, do not allow selecting a completed drawing
- tapping empty space clears selection
- selection is session-only
- selection clears on tool change/load/clear

### Sheet Rules
- minimized by default
- dismissing the sheet clears selection
- no complex edit actions need to ship here yet; this task establishes the selection UI shell

### Tests Required
- tap selects nearest drawing
- selection blocked while building a new shape
- selection clears on dismiss/tool change/load/clear

### Acceptance Criteria
- completed shapes can be selected
- only one drawing is selected at a time
- the sheet appears for the selected drawing

### Before Coding, Read These Files First
- `DrawingCanvasState.kt`
- `DrawingCanvasOverlay.kt`
- `DrawingGestureOverlay.kt`
- `CanvasDialogs.kt`
- `Map.kt`

### Do Not Change
- persistence for selection
- advanced edit behavior

### Escalate Immediately If
- nearest-hit behavior is unstable for overlapping shapes
- the minimized sheet blocks the map interaction model in a way that breaks draw mode

---

## Task 3: Improvement 1 - Highlight Incomplete Shape Points

### Goal
Highlight key points while an incomplete line/shape is still being created.

### Requirements
- last-added point highlighted
- start point shown with a green halo

### Shape-Specific Rules
- line/freehand/polygon: highlight the actual authored points in `activeStroke`
- rectangle/ellipse: highlight the control points, not every derived render vertex

### Likely Files Touched
- `DrawingCanvasState.kt`
- `DrawingCanvasOverlay.kt`
- maybe `DrawingGestureOverlay.kt` if preview timing needs adjustment

### Tests Required
- derived preview/control-point helpers
- start/last point role logic

### Acceptance Criteria
- users can clearly identify start point and latest point while building incomplete geometry

### Before Coding, Read These Files First
- `DrawingCanvasState.kt`
- `DrawingCanvasOverlay.kt`
- `DrawingGestureOverlay.kt`

### Do Not Change
- committed-drawing rendering semantics
- post-commit editing

### Escalate Immediately If
- the required preview behavior forces a change in tap-to-add timing beyond a simple visual overlay

---

## Task 4: Improvement 3 - Show and Move Points

### Goal
Expose editable points/handles for selected shapes and support moving them.

### Required Per-Shape Behavior
- freehand:
  - show only start and end points
  - do not allow dragging
- line:
  - show endpoints
  - allow dragging endpoints
- polygon:
  - show vertices
  - allow dragging vertices
- rectangle:
  - preserve rectangle semantics
  - moving one handle must update connected geometry consistently
- ellipse:
  - allow dragging center
  - add four axis handles
  - axis handles only resize in one direction each

### Required Model Changes
- rectangle/ellipse canonical parametric source models
- shared handle target types
- edit transaction support

### Gesture Rules
- dragging a selected handle enters edit transaction mode
- one completed drag = one undo step
- map panning should not steal an active handle drag

### Tests Required
- rectangle constraint preservation
- ellipse center/axis transforms
- polygon vertex move
- line endpoint move
- freehand remains read-only
- one drag equals one undo step

### Acceptance Criteria
- selected shapes show the right handles
- edits behave per shape rules
- rectangle/ellipse remain valid shapes after editing

### Before Coding, Read These Files First
- `DrawingCanvasState.kt`
- `DrawingCanvasOverlay.kt`
- `DrawingGestureOverlay.kt`
- `Map.kt`

### Do Not Change
- freehand into a fully vertex-editable path
- segment-point metadata yet

### Escalate Immediately If
- the chosen parametric model cannot support the requested ellipse-handle semantics cleanly

---

## Task 5: Improvement 5 - Remove Points From Line/Polygon

### Goal
Allow removing vertices from selected line/polygon geometry.

### Scope
- line only
- polygon only

### Rules
- use selected vertex + contextual delete affordance
- line must remain at least 2 points
- polygon must remain at least 3 points
- hide delete action when the minimum would be violated

### Likely Files Touched
- `DrawingCanvasState.kt`
- hit-testing/contextual action helpers
- `DrawingGestureOverlay.kt`
- `Map.kt`

### Tests Required
- delete middle line vertex
- delete polygon vertex
- minimum rules enforced
- undo/redo

### Acceptance Criteria
- users can remove valid vertices
- invalid deletes are not offered

### Before Coding, Read These Files First
- `DrawingCanvasState.kt`
- `DrawingGestureOverlay.kt`
- `Map.kt`

### Do Not Change
- rectangle/ellipse vertices
- persistence of selection state

### Escalate Immediately If
- delete behavior appears to require auto-converting shapes rather than simply enforcing minima

---

## Task 6: Improvement 4 - Add New Points To Line/Polygon

### Goal
Allow inserting vertices into selected line/polygon geometry.

### Scope
- line only
- polygon only

### Rules
- user taps selected segment/perimeter edge
- contextual `+` action appears
- insertion happens between neighboring vertices
- polygon closing edge must be handled correctly

### Likely Files Touched
- hit-testing helpers
- `DrawingCanvasState.kt`
- `DrawingGestureOverlay.kt`
- `Map.kt`

### Tests Required
- insert into middle of line
- insert into polygon perimeter
- polygon closing edge insertion
- undo/redo

### Acceptance Criteria
- `+` action appears on valid selected segments
- inserted vertex lands between the expected neighbors

### Before Coding, Read These Files First
- `DrawingCanvasState.kt`
- `DrawingGestureOverlay.kt`
- `Map.kt`

### Do Not Change
- rectangle/ellipse insertion rules

### Escalate Immediately If
- insertion target identity cannot stay stable enough for later segment-point work

---

## Task 7: Improvement 6 - Continue Line/Freehand From Endpoints

### Goal
Allow continuing an existing open path from one of its endpoints.

### Scope
- open paths only
- line and freehand only

### Rules
- line requires prior drawing selection
- freehand can continue directly from an endpoint
- preserve drawing id and color
- mutate the existing drawing rather than creating a sibling drawing
- do not duplicate the shared endpoint

### Required Append/Prepend Semantics
- append from end:
  - `existing + continuation.drop(1)`
- prepend from start:
  - reverse/normalize new stroke so the geometry order remains correct
  - drop the duplicated shared endpoint

### Tests Required
- append continuation
- prepend continuation
- selection gating for line
- undo/redo

### Acceptance Criteria
- users can continue open paths from endpoints without creating duplicate shapes

### Before Coding, Read These Files First
- `DrawingCanvasState.kt`
- `DrawingGestureOverlay.kt`
- selection/hit-testing foundation files

### Do Not Change
- closed-shape continuation

### Escalate Immediately If
- endpoint selection and continuation state fight each other in the gesture layer

---

## Task 8: Improvement 8 - Start From Current Location

### Goal
Allow line/freehand to start exactly from the current location when the gesture begins on the location puck.

### Scope
- line
- freehand

### Rules
- use location-puck hit-testing in screen space
- first point snaps exactly to current location
- use the valid current fix at gesture start
- block when:
  - location unavailable
  - location outside active region
  - fix is not valid enough for use

### Likely Files Touched
- `Map.kt`
- `DrawingGestureOverlay.kt`
- shared hit-testing helpers
- maybe small helper file for puck hit radius logic

### Tests Required
- puck hit starts from location
- nearby non-hit behaves normally
- invalid/out-of-region location is blocked

### Manual Verification Required
- drag from puck
- drag near but not on puck
- pan near puck
- pinch near puck

### Acceptance Criteria
- first point starts at the exact current location when the puck is hit
- map gesture behavior is not regressed

### Before Coding, Read These Files First
- `Map.kt`
- `DrawingGestureOverlay.kt`
- `DrawingCanvasState.kt`

### Do Not Change
- save/draft persistence for this feature
- add a mandatory toggle

### Escalate Immediately If
- there is no stable single source of truth for puck position at gesture start

---

## Task 9: Improvement 7 - Combine Freehand And Line Segments

### Goal
Support open paths that mix freehand and line segments in one drawing, and rename `PENCIL` to `FREEHAND`.

### Requirements
- rename `PENCIL` to `FREEHAND`
- add per-segment provenance for open paths
- tool switches during continuation create provenance boundaries, not new drawings
- keep one drawing entity, not multiple merged children

### Model Direction
- canonical geometry remains ordered points
- add compact per-segment provenance metadata
- provenance must support future edits, not just rendering

### Tests Required
- mixed-path round-trip
- provenance-aware continuation
- enum rename updates all affected code paths

### Acceptance Criteria
- a single open path can contain both freehand and line segments
- the mode rename is completed across state, gestures, rendering, controls, and tests

### Before Coding, Read These Files First
- `DrawingCanvasState.kt`
- `DrawingGestureOverlay.kt`
- `DrawingCanvasOverlay.kt`
- `CanvasPersistence.kt`

### Do Not Change
- multi-style segments unless explicitly added later

### Escalate Immediately If
- the chosen per-segment metadata is insufficient for later per-segment edits

---

## Task 10: Improvement 9 - Segment Points

### Goal
Allow attaching measurement-oriented segment points to a selected line segment via a contextual `/` action.

### Scope
- line/open-path drawings only

### Rules
- contextual `/` action appears on selected segment
- adding a segment point must not alter line geometry
- segment points are stable drawing-child metadata
- continuation or vertex insertion must update references deterministically

### Model Direction
- use stable ids
- do not rely only on mutable point order
- segment points should be stored on the drawing, not as transient UI state

### Tests Required
- add/remove segment point
- segment-point persistence
- undo/redo
- recomputation or invalidation after line mutation

### Acceptance Criteria
- segment points are durable metadata and survive normal canvas persistence
- they do not accidentally mutate visible path geometry

### Before Coding, Read These Files First
- `DrawingCanvasState.kt`
- `CanvasPersistence.kt`
- contextual action/hit-testing foundation files

### Do Not Change
- treat segment points as geometry vertices

### Escalate Immediately If
- the chosen reference model cannot survive continuation/insertion/deletion safely

## Known Risks
- The current drawing model is too simple to absorb selection/edit workflows without a shared foundation first.
- Rectangle/ellipse raw-vertex editing would create repeated reconstruction bugs.
- Mixed freehand/line support is mostly a model/history problem, not a renderer problem.
- Location puck interaction is approximate and needs careful threshold tuning.
- Segment-point metadata must not be keyed only by mutable point order.
- Many roadmap items overlap on the same gesture-routing seam in `DrawingGestureOverlay.kt`.
- `DrawingGestureOverlay` already arbitrates map pan/zoom versus draw gestures, so later edit features must integrate there instead of bypassing it.

## Test Strategy
The roadmap needs a broader test matrix than the current repo has.

### State Tests
- selection clear rules
- transient edit state not persisted
- mutation APIs and transaction boundaries

### Hit-Test Tests
- nearest drawing
- nearest vertex
- nearest segment
- nearest endpoint
- location puck threshold

### Geometry / Shape Tests
- rectangle constraint preservation
- ellipse center/axis-handle transforms
- vertex insert/delete
- endpoint continuation prepend/append
- mixed-path provenance behavior

### Persistence Tests
- new schema round-trips
- segment-point round-trips
- mixed-path round-trips

### Gesture Tests
- selection blocked while active stroke exists
- contextual actions appear only when appropriate
- location-puck start vs normal draw
- drag/cancel clears pending contextual targets

### Manual Device Checks
- handle dragging while map is otherwise pannable
- selection + sheet behavior
- location puck interaction
- continuation from endpoints

## Additional Useful Notes For Future Sessions
- Several independent planning passes all converged on the same need for shared selection/edit state.
- Several independent planning passes all converged on parametric rectangle/ellipse editing rather than raw-vertex editing.
- Several independent planning passes all flagged the `PENCIL` rename as something best folded into mixed-path work.
- Several independent planning passes all concluded the location-start feature should use puck hit-testing rather than a required toggle.
- Multiple passes independently flagged that segment-point metadata must survive later line mutation cleanly.

## Suggested Next Practical Step
Start with:

1. `Task 1: Foundation Epic`
2. then `Task 2: Select Completed Shapes`

Do not begin:
- vertex editing
- continuation
- segment metadata

before the foundation epic exists.
