# Canvases Shape Geometry + Edit Handles + Parametric Shapes

**Android source code is the source of truth.**
This document is a source-driven iOS porting guide for the current Android implementation.
Use it to understand the exact geometry model, shape-edit semantics, handle taxonomy, measurement rules, and state transitions that the iOS rewrite should match.

## Primary source files

Core geometry + state:
- [`DrawingGeometry.kt`](../../app/src/main/java/com/dmcdev/yama/draw/DrawingGeometry.kt)
- [`DrawingCanvasState.kt`](../../app/src/main/java/com/dmcdev/yama/draw/DrawingCanvasState.kt)
- [`DrawingMeasurements.kt`](../../app/src/main/java/com/dmcdev/yama/draw/DrawingMeasurements.kt)
- [`CanvasInfo.kt`](../../app/src/main/java/com/dmcdev/yama/draw/CanvasInfo.kt)

Handle rendering + hit routing:
- [`DrawingCanvasOverlay.kt`](../../app/src/main/java/com/dmcdev/yama/draw/DrawingCanvasOverlay.kt)
- [`DrawingGestureOverlay.kt`](../../app/src/main/java/com/dmcdev/yama/draw/DrawingGestureOverlay.kt)
- [`DrawingHitTesting.kt`](../../app/src/main/java/com/dmcdev/yama/draw/DrawingHitTesting.kt)
- [`DrawingVisibleHandles.kt`](../../app/src/main/java/com/dmcdev/yama/draw/DrawingVisibleHandles.kt)

Map integration:
- [`MapScreenComposition.kt`](../../app/src/main/java/com/dmcdev/yama/map/screen/MapScreenComposition.kt)
- [`MapScreenEffects.kt`](../../app/src/main/java/com/dmcdev/yama/map/screen/MapScreenEffects.kt)
- [`MapScreenContent.kt`](../../app/src/main/java/com/dmcdev/yama/map/screen/MapScreenContent.kt)

Persistence + interchange files that expose the geometry contract:
- [`CanvasPersistence.kt`](../../app/src/main/java/com/dmcdev/yama/draw/CanvasPersistence.kt)
- [`DrawingGeoJsonExporter.kt`](../../app/src/main/java/com/dmcdev/yama/draw/DrawingGeoJsonExporter.kt)
- [`DrawingGeoJsonImporter.kt`](../../app/src/main/java/com/dmcdev/yama/draw/DrawingGeoJsonImporter.kt)

Tests that lock behavior:
- [`DrawingCanvasStateTest.kt`](../../app/src/test/java/com/dmcdev/yama/draw/DrawingCanvasStateTest.kt)
- [`DrawingMeasurementsTest.kt`](../../app/src/test/java/com/dmcdev/yama/draw/DrawingMeasurementsTest.kt)
- [`DrawingGeometrySerializationTest.kt`](../../app/src/test/java/com/dmcdev/yama/draw/DrawingGeometrySerializationTest.kt)
- [`DrawingHitTestingTest.kt`](../../app/src/test/java/com/dmcdev/yama/draw/DrawingHitTestingTest.kt)
- [`DrawingVisibleHandlesTest.kt`](../../app/src/test/java/com/dmcdev/yama/draw/DrawingVisibleHandlesTest.kt)
- [`DrawingGestureOverlayTest.kt`](../../app/src/test/java/com/dmcdev/yama/draw/DrawingGestureOverlayTest.kt)
- [`DrawingGeoJsonExporterTest.kt`](../../app/src/test/java/com/dmcdev/yama/draw/DrawingGeoJsonExporterTest.kt)
- [`DrawingGeoJsonImporterTest.kt`](../../app/src/test/java/com/dmcdev/yama/draw/DrawingGeoJsonImporterTest.kt)

## 1. Big picture

Android models canvas geometry in **two fundamentally different ways**:

1. **Point-list geometry**
   - used by `LINE`, `POLYGON`, `HAND`, `ERASER`
   - geometry is just a list of `GeoPoint`s
   - editing is vertex/segment/endpoint based
2. **Canonical parametric geometry**
   - used by `RECTANGLE` and `ELLIPSE`
   - geometry is **not** stored as a vertex list
   - geometry is stored as center + size + rotation, then rendered into points on demand

There is also a third simple case:

3. **Single-point geometry**
   - used by `POI`
   - geometry is one `GeoPoint`

This split is the main parity rule.
If iOS collapses everything into plain point arrays, it will lose important Android behavior:

- rectangle corner drags preserving rectangle-ness
- ellipse axis drags preserving ellipse-ness
- rotation handles operating on canonical shape state
- internal persistence round-tripping true rectangle/ellipse parameters
- GeoJSON import/export being able to reconstruct rectangle/ellipse semantics

## 2. The core model types

## 2.1 `GeoPoint`

[`DrawingCanvasState.kt`](../../app/src/main/java/com/dmcdev/yama/draw/DrawingCanvasState.kt) defines:

- `GeoPoint(latitude, longitude)`
- conversion helpers to/from MapLibre `LatLng`

All drawing geometry is ultimately expressed in latitude/longitude.
There is no projected-meters geometry stored persistently.
Meters are only used transiently for local shape math and measurements.

## 2.2 `DrawMode`

The canvas tool modes are:
- `HAND`
- `POI`
- `LINE`
- `POLYGON`
- `RECTANGLE`
- `ELLIPSE`
- `ERASER`

Important modeling rule:

- `HAND` is not a drawable geometry mode.
- `ERASER` uses point-list stroke geometry while active/committed, but its semantic role is destructive rather than representational.

## 2.3 `MapDrawing`

[`MapDrawing`](../../app/src/main/java/com/dmcdev/yama/draw/DrawingCanvasState.kt) is the committed drawing record:

- `id`
- `mode`
- `geometry: DrawingGeometry`
- `color`
- `info`
- `measurements`

Very important derived property:

- `MapDrawing.points` is **always** `geometry.renderPoints()`

That means the rest of the app can render drawings generically from points, while still preserving richer canonical geometry internally for rectangles/ellipses.

## 3. `DrawingGeometry` is the real shape contract

[`DrawingGeometry.kt`](../../app/src/main/java/com/dmcdev/yama/draw/DrawingGeometry.kt) defines the sealed geometry model.
Every geometry must support:

- `renderPoints()`
- `translateBy(deltaLatitude, deltaLongitude)`
- `deepCopy()`

Concrete geometry types:
- `PointListGeometry`
- `SinglePointGeometry`
- `RectangleGeometry`
- `EllipseGeometry`

## 4. Point-list geometry

## 4.1 `PointListGeometry`

Used by:
- `LINE`
- `POLYGON`
- `HAND`
- `ERASER`

Behavior:
- stored as `points: List<GeoPoint>`
- `renderPoints()` returns that list directly
- `translateBy(...)` shifts every point
- `deepCopy()` clones the point list

This is the geometry used by:
- live line editing
- polygon vertex editing
- continuation flows
- eraser intersection testing
- GeoJSON line/polygon interchange

## 4.2 Point-list semantics by mode

Same underlying geometry type, different semantics:

- `LINE`: open path, endpoint-aware, continuation-aware, distance measured as polyline length
- `POLYGON`: closed shape semantically, perimeter closes the loop, body hit supports interior taps
- `HAND`: freehand stroke geometry, but still stored as point list
- `ERASER`: point list used only as eraser path

The iOS port should preserve this distinction at the mode layer, not try to infer behavior purely from geometry type.

## 5. Single-point geometry

## 5.1 `SinglePointGeometry`

Used only by `POI`.
Behavior:
- one `point`
- `renderPoints()` returns a one-item list
- translation just moves the one point
- there are no vertex handles or parametric handles

Tests locking this:
- [`poiMode_placesSinglePointDrawingAndReturnsToHand`](../../app/src/test/java/com/dmcdev/yama/draw/DrawingCanvasStateTest.kt)
- [`translatePoi_updatesSinglePointGeometryAndSupportsUndoRedo`](../../app/src/test/java/com/dmcdev/yama/draw/DrawingCanvasStateTest.kt)

## 5.2 POI edit semantics

POIs are edited by body translation, not by visible point handles.
`resolveSelectedDraggableHandleTarget(...)` in [`DrawingGestureOverlay.kt`](../../app/src/main/java/com/dmcdev/yama/draw/DrawingGestureOverlay.kt) special-cases selected POIs so the drag target is `DrawingHitTarget.DrawingBody`, not vertex/endpoint handles.

## 6. Parametric rectangles

## 6.1 Canonical rectangle state

[`RectangleGeometry`](../../app/src/main/java/com/dmcdev/yama/draw/DrawingGeometry.kt) stores:
- `center: GeoPoint`
- `halfWidthMeters: Double`
- `halfHeightMeters: Double`
- `rotationDegrees: Double`

This is the canonical persisted/editable rectangle representation.
The rectangle is **not** fundamentally stored as 4 corners.
The corners are derived from the canonical parameters.

## 6.2 Rectangle render point order

`renderPoints()` returns rectangle corners in this exact order:
1. `SOUTH_WEST`
2. `SOUTH_EAST`
3. `NORTH_EAST`
4. `NORTH_WEST`

That ordering matters for:
- rendering
- hit testing
- polygon export
- eraser edge testing
- any iOS reimplementation of corner labels/drag directions

## 6.3 Rectangle local-coordinate math

Rectangle corners are produced by:

1. defining local unrotated corner vectors in meters around the center
2. rotating those local vectors by `rotationDegrees`
3. converting the rotated local meter offsets back into lat/lon around the center

Supporting helpers in [`DrawingGeometry.kt`](../../app/src/main/java/com/dmcdev/yama/draw/DrawingGeometry.kt):
- `geoPointToLocalPoint(...)`
- `localPointToGeoPoint(...)`
- `rotateLocalPoint(...)`
- `metersPerDegreeLongitude(latitude)`
- `normalizeRotationDegrees(...)`

Longitude meter scaling uses `cos(latitude)` against the center latitude.
Latitude meter scaling uses a fixed `111_320.0` meters/degree.
This is approximate local planar math, not geodesic shape construction.

## 6.4 Rectangle creation from drag corners

When the user drags out a rectangle, [`DrawingCanvasState.buildActiveDragShapeGeometry()`](../../app/src/main/java/com/dmcdev/yama/draw/DrawingCanvasState.kt) calls:

- `RectangleGeometry.fromCorners(firstCorner, secondCorner, rotationDegrees)`

`fromCorners(...)`:
- computes the midpoint as center
- normalizes rotation into `[0, 360)`
- converts both dragged corners into local shape coordinates using the center
- un-rotates them by `-rotationDegrees`
- derives half-width and half-height from the max absolute x/y extents

That means the drag gesture conceptually defines the bounding box **in the rectangle’s local rotated frame**, not just in raw screen space.

## 6.5 Rectangle corner editing preserves rectangle geometry

`RectangleGeometry.moveCorner(...)` does **not** mutate one corner in a naive polygon sense.
Instead it:
- finds the opposite corner from the current canonical rectangle
- rebuilds a new rectangle through `fromCorners(...)`
- preserves the existing `rotationDegrees`

So corner dragging on Android always preserves:
- center/size-based rectangle representation
- orthogonality
- existing rotation

It does **not** degrade into an arbitrary 4-point polygon.

This is locked by:
- [`updateRectangleCorner_preservesRectangleGeometryAndSupportsUndo`](../../app/src/test/java/com/dmcdev/yama/draw/DrawingCanvasStateTest.kt)

## 6.6 Rectangle rotation handle

Rectangles expose:
- `topAnchorPoint()`
- `rotateHandlePoint()`

The top anchor is the rotated local point `(0, +halfHeightMeters)`.
The rotate handle is farther along the same local axis by an offset.

Rotate-handle offset is:
- `max(max(halfWidthMeters, halfHeightMeters) * 0.35, 48.0 meters)`

So:
- large shapes push the handle farther away proportionally
- small shapes still get at least a 48 m standoff

## 6.7 Rectangle rotation semantics

`RectangleGeometry.rotateTo(handlePoint)`:
- converts the dragged handle point into local coordinates around the center
- computes the angle of that vector
- subtracts `90°` so a point above the center maps to `0°`
- normalizes to `[0, 360)`

If the drag is effectively on top of the center, rotation returns null and the old geometry is preserved.

This is locked by:
- [`updateShapeRotation_rotatesRectangleAndSupportsUndo`](../../app/src/test/java/com/dmcdev/yama/draw/DrawingCanvasStateTest.kt)

The test explicitly shows:
- dragging the rotate handle to the rectangle’s east side yields `270°`
- center and dimensions remain unchanged

## 7. Parametric ellipses

## 7.1 Canonical ellipse state

[`EllipseGeometry`](../../app/src/main/java/com/dmcdev/yama/draw/DrawingGeometry.kt) stores:
- `center: GeoPoint`
- `radiusXMeters: Double`
- `radiusYMeters: Double`
- `rotationDegrees: Double`

This is the authoritative ellipse representation.
Like rectangles, ellipses are not stored canonically as many points.

## 7.2 Ellipse render geometry is an approximation

`EllipseGeometry.renderPoints()` produces a polygon approximation with:
- `ELLIPSE_SEGMENTS = 48`

Each point is:
- sampled from the analytic ellipse in local meters
- rotated by `rotationDegrees`
- converted back to lat/lon

Important parity detail:

- committed ellipse drawings keep canonical ellipse geometry
- but any rendering/hit-testing/export path that uses `points` or `renderPoints()` sees a 48-segment polygon approximation

This approximation is also what hit testing and eraser intersection operate against.

## 7.3 Degenerate ellipses

If either radius is `<= 0`, `renderPoints()` returns `emptyList()`.

There is also a minimum radius guard:
- `MIN_ELLIPSE_RADIUS_METERS = 1e-6`

When an axis handle is dragged inward, Android never allows the stored radius to collapse to zero.
It clamps to that tiny positive minimum.

## 7.4 Ellipse axis handles

Ellipses expose axis handles for:
- `NORTH`
- `SOUTH`
- `EAST`
- `WEST`

`pointFor(axis)` returns the rotated point on the ellipse for that axis.

`moveAxisHandle(handle, newPoint)`:
- projects `newPoint` into the ellipse’s local unrotated frame
- if handle is `NORTH` or `SOUTH`, updates only `radiusYMeters`
- if handle is `EAST` or `WEST`, updates only `radiusXMeters`
- preserves center and rotation

This means:
- north/south drags do not move the center
- east/west drags do not move the center
- one radius changes at a time
- the opposite side is not independently edited; the ellipse remains centered

This is locked by:
- [`ellipseHandleAndTranslationUpdatesCanonicalGeometry`](../../app/src/test/java/com/dmcdev/yama/draw/DrawingCanvasStateTest.kt)

## 7.5 Ellipse center handle

Unlike rectangles, ellipses have an explicit center edit handle:
- `DrawingHitTarget.EllipseCenter`

`parametricEditHandles()` includes the center handle first, then axis handles, then rotate handle.
Dragging the center handle uses translation semantics through `DrawingCanvasState.translateDrawing(...)`.

## 7.6 Ellipse rotation handle

Ellipses expose:
- `topAnchorPoint()` = `pointFor(NORTH)`
- `rotateHandlePoint()` = point above the ellipse by the same standoff formula used for rectangles

Rotation math is shared with rectangles through `rotationDegreesForTopHandle(...)`.
So the iOS port should produce the same angle conventions:
- top = `0°`
- east = `270°`
- normalized into `[0, 360)`

This is locked by:
- [`updateShapeRotation_rotatesEllipseAndSupportsUndo`](../../app/src/test/java/com/dmcdev/yama/draw/DrawingCanvasStateTest.kt)

## 8. Shape creation flow from active stroke

## 8.1 Active stroke is still the creation primitive

Even rectangles and ellipses are initially created from `activeStroke` in [`DrawingCanvasState.kt`](../../app/src/main/java/com/dmcdev/yama/draw/DrawingCanvasState.kt).
For shape modes:
- `startStroke(point, rotationDegrees)` stores the first corner point
- `updateDragPoint(point)` keeps `activeStroke = [start, current]`
- `buildActiveDragShapeGeometry()` converts those two points into canonical shape geometry

So the in-progress authoring gesture is corner-to-corner drag, not center-out drag.

## 8.2 Rotation is seeded from map bearing

In [`DrawingGestureOverlay.kt`](../../app/src/main/java/com/dmcdev/yama/draw/DrawingGestureOverlay.kt), when rectangle or ellipse drag creation actually starts, Android calls:

- `canvasState.startStroke(point = pending.mapPoint, rotationDegrees = -map.cameraPosition.bearing)`

This is a subtle but important parity rule:

- newly created rectangles/ellipses are seeded with the **negative current map bearing**
- creation happens in map-relative visual space rather than always due north in world coordinates

So if the map is rotated, the initial shape is correspondingly rotated.

## 8.3 Shape preview uses render geometry

While dragging a rectangle or ellipse, `activePreviewPoints()` returns:
- `buildActiveDragShapeGeometry()?.renderPoints()`

So the live preview is already the polygonal rendering of the canonical shape geometry, not a separate preview model.

This is locked by:
- [`rectangleMode_commitsClosedFourCornerShape`](../../app/src/test/java/com/dmcdev/yama/draw/DrawingCanvasStateTest.kt)
- [`ellipseMode_commitsPolygonApproximation`](../../app/src/test/java/com/dmcdev/yama/draw/DrawingCanvasStateTest.kt)

Both tests assert that the preview points match the final committed `shape.points`.

## 8.4 Shape commit semantics

`finishStroke()` for `RECTANGLE`/`ELLIPSE`:
- builds canonical geometry from the two active stroke points + stored rotation
- records history
- commits a `MapDrawing` with canonical geometry
- clears the active stroke

The committed drawing retains `RectangleGeometry` or `EllipseGeometry` internally even though the renderer later consumes `drawing.points`.

## 9. `drawingGeometryForMode(...)` is a key conversion seam

[`drawingGeometryForMode(...)`](../../app/src/main/java/com/dmcdev/yama/draw/DrawingGeometry.kt) maps:
- `POI` -> `SinglePointGeometry(points.first())`
- `RECTANGLE` -> `RectangleGeometry.fromRenderPoints(points)`
- `ELLIPSE` -> `EllipseGeometry.fromRenderPoints(points)`
- `HAND` / `LINE` / `POLYGON` / `ERASER` -> `PointListGeometry(points)`

This function is used by the convenience `MapDrawing(... points = ...)` constructor.

Important consequences:

## 9.1 Rectangle/ellipse construction from plain points is lossy

`fromRenderPoints(points)` for rectangles/ellipses:
- does **not** reconstruct rotation from arbitrary rendered points
- just takes the min/max latitude and longitude bounds and builds an axis-aligned shape with `rotationDegrees = 0.0`

So this constructor is fine for:
- test helpers
- simple point-based restoration into a canonical type

But it is **not** the fidelity path for rotated shape persistence or import/export.
True fidelity comes from:
- internal persistence through `DrawingGeometryTypeAdapter`
- GeoJSON import through rectangle/ellipse metadata reconstruction

## 9.2 Do not use point-list reconstruction as the main persistence contract on iOS

If the iOS rewrite serializes rectangles/ellipses purely from rendered polygon points, it will not match Android’s canonical shape model.

## 10. Parametric handle taxonomy

`MapDrawing.parametricEditHandles()` defines the shape-handle contract.

## 10.1 Rectangle handles

Rectangles expose exactly 5 handles:
- `RectangleCorner(SOUTH_WEST)`
- `RectangleCorner(SOUTH_EAST)`
- `RectangleCorner(NORTH_EAST)`
- `RectangleCorner(NORTH_WEST)`
- `ShapeRotateHandle`

Notably absent:
- no dedicated rectangle center handle
- no edge-midpoint handles

Rectangle translation therefore happens by dragging the body/interior, not a center handle.

## 10.2 Ellipse handles

Ellipses expose exactly 6 handles:
- `EllipseCenter`
- `EllipseAxisHandle(NORTH)`
- `EllipseAxisHandle(SOUTH)`
- `EllipseAxisHandle(EAST)`
- `EllipseAxisHandle(WEST)`
- `ShapeRotateHandle`

So ellipses support both:
- body drag translation
- explicit center-handle translation

## 10.3 Rotation connector

`MapDrawing.parametricRotationConnector()` returns:
- `topAnchorPoint()` to `rotateHandlePoint()`

This is rendered as a visible line in [`DrawingCanvasOverlay.kt`](../../app/src/main/java/com/dmcdev/yama/draw/DrawingCanvasOverlay.kt) before the handles themselves.

This connector exists only for parametric shapes.
Point-list drawings do not get an equivalent visual connector.

## 10.4 `isParametricShape()`

Android treats a drawing as parametric based on geometry type:
- `geometry is RectangleGeometry || geometry is EllipseGeometry`

It is not derived from draw mode alone.
That distinction matters for any iOS code that may transform imported or restored drawings.

## 11. Parametric handle rendering

[`DrawingCanvasOverlay.kt`](../../app/src/main/java/com/dmcdev/yama/draw/DrawingCanvasOverlay.kt) renders selected parametric shape handles differently from point-list handles.

## 11.1 Parametric handles are not decluttered via visible-handle snapshots

For selected rectangles/ellipses:
- Android renders all parametric handles directly from `drawing.parametricEditHandles()`
- it does **not** use `DrawingVisibleHandleSnapshot`

This is a major difference from line/polygon vertex handles.
Visible-handle snapshotting/decluttering is only for:
- active line/polygon strokes
- selected committed line/polygon drawings

## 11.2 Parametric handles are fixed-size circles

`DrawingCanvasOverlay.kt` draws parametric handles as:
- white circles
- `EDIT_HANDLE_RADIUS = 10f`

There is no per-handle role color differentiation for shape handles.
By contrast, point-list start/end handles can use special colors.

## 11.3 Rotation connector is always drawn for selected parametric shapes

If selected drawing is parametric:
- draw the connector line
- draw all parametric handles
- return immediately

That means selected rectangle/ellipse editing never falls through to the point-list visible-handle path.

## 12. Point-list visible handle system

Even though this slice is shape-focused, the point-list handle model is part of the editing contract and is heavily intertwined with geometry semantics.

## 12.1 What uses `DrawingVisibleHandles.kt`

[`DrawingVisibleHandles.kt`](../../app/src/main/java/com/dmcdev/yama/draw/DrawingVisibleHandles.kt) only manages visible handles for:
- active `LINE`/`POLYGON` strokes
- selected committed `LINE`/`POLYGON` drawings

It explicitly excludes:
- `RECTANGLE`
- `ELLIPSE`
- `POI`
- any non-selected non-active drawing

## 12.2 Why it exists

It exists to prevent dense line/polygon vertex clouds from becoming uneditable.
Android computes a viewport-aware decluttered subset of visible handles instead of rendering/hit-testing every vertex.

## 12.3 Handle roles

`VisibleHandleRole`:
- `START`
- `END`
- `INTERMEDIATE`

These roles affect:
- color
- endpoint continuation semantics for lines
- which handles are required during decluttering/capping

## 12.4 Decluttering rules

Key constants in [`DrawingVisibleHandles.kt`](../../app/src/main/java/com/dmcdev/yama/draw/DrawingVisibleHandles.kt):
- endpoint radius: `10 px`
- default intermediate radius: `8 px`
- minimum intermediate radius: `4 px`
- minimum visible spacing: `28 px`
- max visible handles: `32`
- viewport margin: `24 px`
- spacing growth factor: `1.35`

Behavior locked by tests:
- sparse handles are all kept
- dense intermediate handles are reduced
- selected line endpoints are always preserved when visible
- offscreen points do not consume the visible-handle cap
- intermediate handle radii shrink when neighbors are dense

See [`DrawingVisibleHandlesTest.kt`](../../app/src/test/java/com/dmcdev/yama/draw/DrawingVisibleHandlesTest.kt).

## 12.5 Active stroke vs selected drawing endpoint rules

`shouldKeepTailEndpoint(...)` differs by context:
- active stroke: `LINE` and `POLYGON` preserve both ends
- selected drawing: only `LINE` preserves the tail endpoint

That means a selected polygon does not receive the same explicit start/end endpoint treatment as a selected line.

## 13. Hit target vocabulary

[`DrawingHitTesting.kt`](../../app/src/main/java/com/dmcdev/yama/draw/DrawingHitTesting.kt) defines the hit-target language used by the editor.
Relevant geometry/edit targets:

- `DrawingBody`
- `Vertex`
- `Segment`
- `Endpoint`
- `RectangleCorner`
- `EllipseCenter`
- `EllipseAxisHandle`
- `ShapeRotateHandle`

This hit-target vocabulary is not just UI metadata.
It is the state machine contract used by:
- selection
- drag routing
- continuation activation
- edit transaction grouping
- undo semantics

## 14. Shape hit testing semantics

## 14.1 Body hits for closed shapes use interior testing

`nearestDrawingBodyHit(...)` returns a body hit with distance `0` when:
- the drawing is a closed shape (`POLYGON`, `RECTANGLE`, `ELLIPSE`)
- the tap lands inside the polygon formed by `renderPoints()`

This is locked by:
- [`nearestDrawingBodyHit_returnsHitForInteriorTapOnClosedShape`](../../app/src/test/java/com/dmcdev/yama/draw/DrawingHitTestingTest.kt)
- [`nearestDrawingBodyHit_returnsHitForInteriorTapOnPolygon`](../../app/src/test/java/com/dmcdev/yama/draw/DrawingHitTestingTest.kt)

Important consequence for ellipses:
- ellipse body hit testing is against the 48-point polygon approximation, not analytic ellipse math

## 14.2 Parametric handle hits are nearest-handle hits

`resolveParametricHandleHit(...)` in [`DrawingGestureOverlay.kt`](../../app/src/main/java/com/dmcdev/yama/draw/DrawingGestureOverlay.kt):
- projects current parametric handles
- runs `DrawingHitTesting.nearestHandleHit(...)`

Default handle-hit radius is `30 px`.
The closest projected parametric handle wins.

Tests:
- [`nearestHandleHit_prefersClosestParametricHandle`](../../app/src/test/java/com/dmcdev/yama/draw/DrawingHitTestingTest.kt)
- [`nearestHandleHit_supportsRotateHandleTargets`](../../app/src/test/java/com/dmcdev/yama/draw/DrawingHitTestingTest.kt)

## 14.3 Selected parametric shape drag target resolution

`resolveSelectedDraggableHandleTarget(...)` special-cases parametric shapes:
1. try parametric handle hit first
2. if no handle hit, try selected shape body hit
3. if body hit succeeds, drag target becomes `DrawingBody`

So selected rectangle/ellipse translation can start from the body interior even without hitting a visible center handle.

## 15. Editing operations in `DrawingCanvasState`

These are the authoritative state mutations.

## 15.1 Vertex edit for point-list drawings

`updateDrawingVertex(...)`:
- only works for `PointListGeometry`
- replaces one point by index
- optionally defers measurement refresh if inside an edit transaction

## 15.2 Whole-point-list replacement

`replaceDrawingPoints(...)`:
- only works for `PointListGeometry`
- replaces the full point list
- used for operations like segment insertion/rewrite flows
- rejects empty lists

## 15.3 Translation

`translateDrawing(...)` works for **all** geometry types via `geometry.translateBy(...)`.
That means:
- POI translation updates the stored point
- line/polygon translation updates all points
- rectangle/ellipse translation updates only the center

This is the canonical translation rule for iOS.
Do not rederive rectangle/ellipse translation by moving individual rendered points.

Tests locking this:
- [`translatePoi_updatesSinglePointGeometryAndSupportsUndoRedo`](../../app/src/test/java/com/dmcdev/yama/draw/DrawingCanvasStateTest.kt)
- [`polygonBodyTranslation_updatesPointsAndSupportsUndo`](../../app/src/test/java/com/dmcdev/yama/draw/DrawingCanvasStateTest.kt)
- [`ellipseHandleAndTranslationUpdatesCanonicalGeometry`](../../app/src/test/java/com/dmcdev/yama/draw/DrawingCanvasStateTest.kt)

## 15.4 Rectangle corner edit

`updateRectangleCorner(...)`:
- requires `RectangleGeometry`
- calls `geometry.moveCorner(...)`
- preserves canonical rectangle form
- records undo via edit transaction or immediate mutation history

## 15.5 Ellipse axis edit

`updateEllipseAxisHandle(...)`:
- requires `EllipseGeometry`
- calls `geometry.moveAxisHandle(...)`
- changes exactly one radius family at a time

## 15.6 Shape rotation edit

`updateShapeRotation(...)`:
- works for `RectangleGeometry` and `EllipseGeometry`
- ignores point-list and single-point geometry
- updates only the rotation-bearing geometry fields

## 16. Edit transactions and undo behavior

Edit transactions are one of the most important parity details.

## 16.1 Purpose

`ActiveEditTransaction` groups a drag/edit so that:
- history is recorded once at drag start
- intermediate drag frames do not create many undo steps
- measurements can be recalculated once at drag end

Fields:
- `drawingId`
- `target`
- `historyRecorded`

## 16.2 How edits get grouped

All main geometry edit methods call `maybeRecordHistoryForEdit(target)`.
That helper:
- records history immediately if there is no active transaction
- otherwise records history only once per transaction
- if target changes mid-edit, begins a new transaction target

## 16.3 Measurement refresh is intentionally deferred during handle drags

Most edit methods compute:
- `refreshMeasurements = activeEditTransaction == null`

So while dragging a handle inside an active transaction:
- geometry updates live
- measurements stay stale
- `endEditTransaction()` later calls `refreshMeasurementsForDrawing(drawingId)`

This is locked by:
- [`updateDrawingVertex_refreshesMeasurementWhenEditTransactionEnds`](../../app/src/test/java/com/dmcdev/yama/draw/DrawingCanvasStateTest.kt)
- [`updateDrawingVertex_multipleChangesInEditTransactionUndoAsSingleStep`](../../app/src/test/java/com/dmcdev/yama/draw/DrawingCanvasStateTest.kt)

This same pattern also governs rectangle/ellipse handle drags and shape rotation drags.

## 16.4 End-of-drag behavior

`endEditTransaction()`:
- refreshes measurements for the transaction drawing id
- clears the transaction

So iOS should mirror:
- one undo step per drag interaction
- final measurement recompute at drag end

## 17. Gesture-to-edit routing for handles

[`DrawingGestureOverlay.kt`](../../app/src/main/java/com/dmcdev/yama/draw/DrawingGestureOverlay.kt) is the authoritative interaction router.
`DrawingCanvasOverlay.kt` renders handles, but richer drag semantics are owned by the gesture overlay.

## 17.1 `updateDrawingForHandleDrag(...)`

This is the central drag dispatch function.
It routes:
- `Vertex` -> `updateDrawingVertex(...)`
- `Endpoint` -> vertex update or continuation append
- `RectangleCorner` -> `updateRectangleCorner(...)`
- `EllipseAxisHandle` -> `updateEllipseAxisHandle(...)`
- `ShapeRotateHandle` -> `updateShapeRotation(...)`
- `EllipseCenter` / `DrawingBody` -> `translateDrawing(...)`

This is the clearest single place to match on iOS when implementing handle drag behavior.

## 17.2 Rectangle translation target

Rectangles do not have a center handle.
Translation happens from `DrawingBody` interior drag.

## 17.3 Ellipse translation targets

Ellipses support two translation paths:
- `EllipseCenter` handle drag
- `DrawingBody` interior drag

Both route to `translateDrawing(...)`.

## 17.4 Multi-touch cancellation during shape creation/editing

During drag shape gestures in [`DrawingGestureOverlay.kt`](../../app/src/main/java/com/dmcdev/yama/draw/DrawingGestureOverlay.kt), a second pointer:
- cancels active shape stroke
- ends active handle edit transaction
- clears pending drag state
- delegates to the map

So iOS parity should treat a two-finger interruption as map takeover, not continue partial shape editing.

## 18. Continuation is point-list only

The slice title mentions continuation, but Android continuation is **not** a parametric-shape feature.
It applies only to line/polygon point-list drawings.

## 18.1 Supported continuation targets

`beginContinuation(target)` accepts only:
- `DrawingHitTarget.Endpoint` for `LINE`
- `DrawingHitTarget.Vertex` for `POLYGON`

It rejects everything else, including rectangles and ellipses.

## 18.2 Line continuation behavior

For a line:
- continuing from the end uses the current point order
- continuing from the start reverses the point order first

Tests:
- [`beginContinuation_fromLineEndExtendsExistingLine`](../../app/src/test/java/com/dmcdev/yama/draw/DrawingCanvasStateTest.kt)
- [`beginContinuation_fromLineStartReversesStrokeBeforeExtending`](../../app/src/test/java/com/dmcdev/yama/draw/DrawingCanvasStateTest.kt)

## 18.3 Polygon continuation behavior

For a polygon:
- continuing from a vertex rotates the point list so the chosen vertex becomes the tail of the resumed active stroke
- the eventual committed polygon is the rotated original list plus new appended points

Test:
- [`beginContinuation_fromPolygonVertexRotatesPolygonBeforeExtending`](../../app/src/test/java/com/dmcdev/yama/draw/DrawingCanvasStateTest.kt)

## 18.4 Continuation rewrites the original drawing

When `finishStroke()` sees `continuedDrawingSession != null`, Android:
- updates the existing drawing in place
- preserves the original drawing id
- reselects that drawing in `HAND` mode

It does **not** create a second drawing.

## 19. Measurement rules

[`DrawingMeasurements.kt`](../../app/src/main/java/com/dmcdev/yama/draw/DrawingMeasurements.kt) defines the derived-measurement contract.

## 19.1 POI

POI measurements are empty by default:
- no line distance
- no perimeter
- optional elevation stored separately via `withPoiElevationMeters(...)`

## 19.2 Line

`LINE` stores:
- `lineDistanceMeters =` sum of segment distances

Only lines use `lineDistanceMeters`.

## 19.3 Polygon

`POLYGON` stores:
- `perimeterMeters =` closed perimeter of the point list

The loop is explicitly closed from last point back to first.

## 19.4 Rectangle

`RECTANGLE` stores:
- `perimeterMeters = 4 * (halfWidthMeters + halfHeightMeters)`

This is derived from canonical rectangle parameters, not from rendered polygon edges.

Test:
- [`rectangleMeasurement_usesStoredHalfDimensions`](../../app/src/test/java/com/dmcdev/yama/draw/DrawingMeasurementsTest.kt)

## 19.5 Ellipse

`ELLIPSE` stores:
- `perimeterMeters =` Ramanujan-style ellipse circumference approximation

Implementation uses:
- semi-major axis = `max(radiusXMeters, radiusYMeters)`
- semi-minor axis = `min(radiusXMeters, radiusYMeters)`
- standard approximation formula over `h`

Test:
- [`ellipseMeasurement_matchesCircleCircumferenceWhenRadiiMatch`](../../app/src/test/java/com/dmcdev/yama/draw/DrawingMeasurementsTest.kt)

## 19.6 Translation should preserve distances/perimeters

Because translation does not alter local dimensions, recomputed measurements should remain the same after translation.
The geometry mutation path still refreshes or preserves measurements through the standard edit/update pipeline.

## 20. Rendering model

[`DrawingCanvasOverlay.kt`](../../app/src/main/java/com/dmcdev/yama/draw/DrawingCanvasOverlay.kt) is the main rendering layer.

## 20.1 Point-list drawing render rules

- `LINE` / `ERASER` -> polyline only
- `POLYGON` -> filled polygon plus border polyline (closed when size >= 3)
- `POI` -> symbol pin

## 20.2 Rectangle/ellipse render rules

Both `RECTANGLE` and `ELLIPSE` render as:
- filled polygon using `drawing.points`
- closed border polyline using `drawing.points + firstPoint`

Important parity rule:
- the map renderer does not have a native rectangle or ellipse primitive here
- Android always renders them as polygons derived from canonical geometry

## 20.3 Selection halo behavior

For selected non-POI drawings:
- Android first renders a white halo version of the drawing
- then renders the colored drawing itself
- then overlays edit handles

This applies to selected parametric shapes too.

## 21. Viewport-driven handle snapshot rebuilding

This is a cross-cutting detail that matters for point-list editing parity.

## 21.1 Snapshot rebuild inputs

`MapScreenComposition.kt` builds a `DrawingVisibleHandleSnapshotRebuildRequest` keyed by:
- `drawingHandleViewportVersion`
- `drawings`
- `selectedDrawingId`
- `selectedMode`
- `activeStroke`

## 21.2 Camera idle invalidates handle snapshot version

`MapScreenCameraListenersEffect(...)` in [`MapScreenEffects.kt`](../../app/src/main/java/com/dmcdev/yama/map/screen/MapScreenEffects.kt) increments:
- `drawingHandleViewportVersion.intValue += 1`

on every camera idle.

So line/polygon visible handles are not only geometry-driven; they are also viewport-driven.

## 21.3 Snapshot rebuild effect

`MapScreenDrawingHandleSnapshotEffect(...)` rebuilds the snapshot after a frame and posted map task using:
- `buildDrawingVisibleHandleSnapshot(inputs, map)`

This makes the line/polygon handle set synchronized with the current projection.

Tests lock request stability/change behavior in:
- [`DrawingVisibleHandlesTest.kt`](../../app/src/test/java/com/dmcdev/yama/draw/DrawingVisibleHandlesTest.kt)
- [`DrawingGestureOverlayTest.kt`](../../app/src/test/java/com/dmcdev/yama/draw/DrawingGestureOverlayTest.kt)

## 22. Persistence and interchange implications

## 22.1 Internal saved-canvas persistence preserves canonical shape geometry

`CanvasPersistence.kt` uses `drawingCanvasGson()`, which registers [`DrawingGeometryTypeAdapter`](../../app/src/main/java/com/dmcdev/yama/draw/DrawingGeometry.kt).
That means internal saved canvases serialize:
- `single_point`
- `point_list`
- `rectangle`
- `ellipse`

For rectangles and ellipses, the persisted fields are the canonical parameters:
- rectangle center/halfWidth/halfHeight/rotation
- ellipse center/radiusX/radiusY/rotation

This is locked by:
- [`DrawingGeometrySerializationTest.kt`](../../app/src/test/java/com/dmcdev/yama/draw/DrawingGeometrySerializationTest.kt)

## 22.2 GeoJSON interchange is a derived shape contract

For external GeoJSON export/import, see:
- [`docs/ios/canvases-geojson-gpx-import-export.md`](./canvases-geojson-gpx-import-export.md)

Key geometry implications:
- rectangles export as polygon rings plus rectangle metadata
- ellipses export as polygon rings plus ellipse metadata
- import reconstructs canonical rectangle/ellipse geometry when metadata is valid
- otherwise shapes fall back to plain polygon geometry

Tests:
- [`parseGeoJson_importsRectanglePolygonWithRectangleMetadata`](../../app/src/test/java/com/dmcdev/yama/draw/DrawingGeoJsonImporterTest.kt)
- [`parseGeoJson_importsEllipsePolygonWithEllipseMetadata`](../../app/src/test/java/com/dmcdev/yama/draw/DrawingGeoJsonImporterTest.kt)

## 23. What is *not* part of the parametric shape model

To avoid over-porting or inventing behavior, Android currently does **not** have:
- rectangle edge midpoint handles
- rectangle center handle
- arbitrary Bezier/curved ellipse editing
- free rotation for point-list polygons/lines
- continuation for rectangles/ellipses
- decluttered visible-handle snapshots for parametric handles
- analytic ellipse hit testing independent of polygon approximation

## 24. Porting checklist

If the iOS rewrite needs behavior parity, preserve all of these:

- keep `RectangleGeometry` and `EllipseGeometry` as canonical shape types
- do not reduce parametric shapes to plain point arrays internally
- keep point-list vs single-point vs parametric geometry as distinct model classes
- derive `MapDrawing.points` from `geometry.renderPoints()`
- rectangle render point order stays `SW -> SE -> NE -> NW`
- ellipse render geometry stays a 48-segment polygon approximation
- rectangle/ellipse creation is corner-to-corner drag, not center-out
- initial rectangle/ellipse rotation is seeded from `-map.cameraPosition.bearing`
- rectangle corner drags preserve rectangle-ness and preserve rotation
- ellipse axis drags preserve ellipse-ness, center, and existing rotation
- ellipse center is a real edit handle; rectangle has no center handle
- both parametric shapes expose a rotate handle and connector
- rotate-handle angle convention stays top=`0°`, east=`270°`, normalized to `[0, 360)`
- translation for parametric shapes updates the center only
- body hit for closed shapes uses interior polygon testing
- ellipse body hit uses the polygon approximation, not analytic ellipse math
- selected parametric shapes resolve handle hits first, then body drag
- point-list visible handles remain viewport-aware and decluttered
- parametric handles remain direct/current-geometry handles, not snapshot-decluttered
- continuous drags use `ActiveEditTransaction` so undo is one step and measurement refresh happens at drag end
- line/polygon continuation rewrites the original drawing in place; rectangles/ellipses do not support continuation
- internal persistence serializes canonical rectangle/ellipse parameters via `DrawingGeometryTypeAdapter`
- GeoJSON export/import treats rectangle/ellipse render rings as derived from canonical shape metadata

## 25. Best reading order for an implementer

Read these in order:

1. [`DrawingGeometry.kt`](../../app/src/main/java/com/dmcdev/yama/draw/DrawingGeometry.kt)
2. [`DrawingCanvasState.kt`](../../app/src/main/java/com/dmcdev/yama/draw/DrawingCanvasState.kt)
3. [`DrawingMeasurements.kt`](../../app/src/main/java/com/dmcdev/yama/draw/DrawingMeasurements.kt)
4. [`DrawingCanvasOverlay.kt`](../../app/src/main/java/com/dmcdev/yama/draw/DrawingCanvasOverlay.kt)
5. [`DrawingGestureOverlay.kt`](../../app/src/main/java/com/dmcdev/yama/draw/DrawingGestureOverlay.kt)
6. [`DrawingHitTesting.kt`](../../app/src/main/java/com/dmcdev/yama/draw/DrawingHitTesting.kt)
7. [`DrawingVisibleHandles.kt`](../../app/src/main/java/com/dmcdev/yama/draw/DrawingVisibleHandles.kt)
8. [`MapScreenComposition.kt`](../../app/src/main/java/com/dmcdev/yama/map/screen/MapScreenComposition.kt)
9. [`MapScreenEffects.kt`](../../app/src/main/java/com/dmcdev/yama/map/screen/MapScreenEffects.kt)
10. [`CanvasPersistence.kt`](../../app/src/main/java/com/dmcdev/yama/draw/CanvasPersistence.kt)
11. [`DrawingGeoJsonExporter.kt`](../../app/src/main/java/com/dmcdev/yama/draw/DrawingGeoJsonExporter.kt)
12. [`DrawingGeoJsonImporter.kt`](../../app/src/main/java/com/dmcdev/yama/draw/DrawingGeoJsonImporter.kt)

Then validate with:
- [`DrawingCanvasStateTest.kt`](../../app/src/test/java/com/dmcdev/yama/draw/DrawingCanvasStateTest.kt)
- [`DrawingMeasurementsTest.kt`](../../app/src/test/java/com/dmcdev/yama/draw/DrawingMeasurementsTest.kt)
- [`DrawingGeometrySerializationTest.kt`](../../app/src/test/java/com/dmcdev/yama/draw/DrawingGeometrySerializationTest.kt)
- [`DrawingHitTestingTest.kt`](../../app/src/test/java/com/dmcdev/yama/draw/DrawingHitTestingTest.kt)
- [`DrawingVisibleHandlesTest.kt`](../../app/src/test/java/com/dmcdev/yama/draw/DrawingVisibleHandlesTest.kt)
- [`DrawingGestureOverlayTest.kt`](../../app/src/test/java/com/dmcdev/yama/draw/DrawingGestureOverlayTest.kt)
- [`DrawingGeoJsonExporterTest.kt`](../../app/src/test/java/com/dmcdev/yama/draw/DrawingGeoJsonExporterTest.kt)
- [`DrawingGeoJsonImporterTest.kt`](../../app/src/test/java/com/dmcdev/yama/draw/DrawingGeoJsonImporterTest.kt)
