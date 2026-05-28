# Canvases Line Tracking + Selected-Drawing Stats / Elevation

**Android source code is the source of truth.**
This doc is a source-driven porting guide for the current Android behavior.
Match the code, not this summary.

## Primary source files

Core stat derivation:
- [`DrawingSelectedStats.kt`](../../app/src/main/java/com/dmcdev/yama/draw/DrawingSelectedStats.kt)
- [`DrawingMeasurements.kt`](../../app/src/main/java/com/dmcdev/yama/draw/DrawingMeasurements.kt)
- [`ElevationProfile.kt`](../../app/src/main/java/com/dmcdev/yama/elevation/ElevationProfile.kt)

Selected POI effects + sheet loading:
- [`MapScreenSelectedPoiDistance.kt`](../../app/src/main/java/com/dmcdev/yama/map/screen/MapScreenSelectedPoiDistance.kt)
- [`MapScreenSelectedPoiElevation.kt`](../../app/src/main/java/com/dmcdev/yama/map/screen/MapScreenSelectedPoiElevation.kt)
- [`MapScreenDrawingStatsSheetEffect.kt`](../../app/src/main/java/com/dmcdev/yama/map/screen/MapScreenDrawingStatsSheetEffect.kt)
- [`DrawingStatsSheetState.kt`](../../app/src/main/java/com/dmcdev/yama/map/screen/DrawingStatsSheetState.kt)
- [`DrawingStatsSheet.kt`](../../app/src/main/java/com/dmcdev/yama/draw/DrawingStatsSheet.kt)
- [`MapScreenStyleLoader.kt`](../../app/src/main/java/com/dmcdev/yama/map/screen/MapScreenStyleLoader.kt)

UI surfaces + orchestration:
- [`DrawingControls.kt`](../../app/src/main/java/com/dmcdev/yama/draw/DrawingControls.kt)
- [`MapScreenDialogs.kt`](../../app/src/main/java/com/dmcdev/yama/map/screen/MapScreenDialogs.kt)
- [`MapScreenEventBuilder.kt`](../../app/src/main/java/com/dmcdev/yama/map/screen/MapScreenEventBuilder.kt)
- [`MapScreenComposition.kt`](../../app/src/main/java/com/dmcdev/yama/map/screen/MapScreenComposition.kt)
- [`MapChrome.kt`](../../app/src/main/java/com/dmcdev/yama/map/chrome/MapChrome.kt)
- [`MapActionDock.kt`](../../app/src/main/java/com/dmcdev/yama/map/chrome/MapActionDock.kt)

Line tracking:
- [`LineTracking.kt`](../../app/src/main/java/com/dmcdev/yama/draw/LineTracking.kt)
- [`MapRouteDisplayState.kt`](../../app/src/main/java/com/dmcdev/yama/map/screen/route/MapRouteDisplayState.kt)
- [`MapRouteDisplayEffects.kt`](../../app/src/main/java/com/dmcdev/yama/map/screen/route/MapRouteDisplayEffects.kt)
- [`MapRouteDisplayRender.kt`](../../app/src/main/java/com/dmcdev/yama/map/screen/route/MapRouteDisplayRender.kt)

Tests that lock behavior:
- [`DrawingSelectedStatsTest.kt`](../../app/src/test/java/com/dmcdev/yama/draw/DrawingSelectedStatsTest.kt)
- [`LineTrackingTest.kt`](../../app/src/test/java/com/dmcdev/yama/draw/LineTrackingTest.kt)
- [`MapScreenDrawingStatsSheetEffectTest.kt`](../../app/src/test/java/com/dmcdev/yama/map/screen/MapScreenDrawingStatsSheetEffectTest.kt)
- [`MapScreenSelectedPoiDistanceTest.kt`](../../app/src/test/java/com/dmcdev/yama/map/screen/MapScreenSelectedPoiDistanceTest.kt)
- [`MapScreenLineTrackingTest.kt`](../../app/src/test/java/com/dmcdev/yama/map/screen/MapScreenLineTrackingTest.kt)

## 1. Data split

Android uses **two different kinds of derived data** here:

1. **Stored on the drawing**
   - `measurements.lineDistanceMeters`
   - `measurements.perimeterMeters`
   - `measurements.poiElevationMeters`
2. **Ephemeral UI/session state**
   - selected POI distance display string
   - line elevation profile / ascent / descent in `DrawingStatsSheetState`
   - active line-tracking target + current start/end distances

Important parity rule:
- line distance/perimeter are part of the drawing model
- POI elevation is cached onto the drawing model
- POI distance is **not** stored on the drawing
- line elevation profile is **not** stored on the drawing

## 2. What stats exist per drawing type

`buildDrawingBasicStats(...)` is the source of truth.

Always shown:
- `Type`

Shown by mode:
- `LINE`: `Points`, `Distance`
- `POLYGON`: `Points`, `Perimeter`
- `RECTANGLE`: `Perimeter`
- `ELLIPSE`: `Perimeter`
- `POI`: `Elevation`, `Lat/Lng`

Notes:
- POI coordinates are formatted to 5 decimals and are copyable from the selected-drawing preview row.
- Distance/perimeter strings use `formatMeasurementDistance(...)`.
- POI elevation uses `formatMeasurementElevation(...)` or `--`.

## 3. Where the user sees this

There are **two** selected-drawing stat surfaces.

### 3.1 Palette preview row
Source: [`DrawingControls.kt`](../../app/src/main/java/com/dmcdev/yama/draw/DrawingControls.kt)

When a drawing is selected, the palette shows:
- drawing name
- preview stats from `buildDrawingBasicStats(...)`
- `Info`
- `Track` / `Tracking` for trackable lines
- `Deselect`

Extra POI-only behavior:
- the preview row injects a live `Distance` stat at index 1
- this distance comes from `selectedPoiDistanceDisplay`
- this is **not** part of `buildDrawingBasicStats(...)`

### 3.2 Drawing info sheet
Sources:
- [`DrawingStatsSheet.kt`](../../app/src/main/java/com/dmcdev/yama/draw/DrawingStatsSheet.kt)
- [`DrawingStatsSheetState.kt`](../../app/src/main/java/com/dmcdev/yama/map/screen/DrawingStatsSheetState.kt)

The sheet always shows the basic stats section.
If the drawing is a line, it also shows an `Elevation` section.

Important:
- opening the sheet snapshots the selected `MapDrawing`
- line elevation state starts at `Idle`
- async line-elevation results are only applied if the current sheet still matches the original drawing snapshot

## 4. Measurement ownership

Sources:
- [`DrawingMeasurements.kt`](../../app/src/main/java/com/dmcdev/yama/draw/DrawingMeasurements.kt)
- [`DrawingCanvasState.kt`](../../app/src/main/java/com/dmcdev/yama/draw/DrawingCanvasState.kt)

`DrawingMeasurements.from(...)` defines the stored geometry-derived values:
- line distance = sum of segment lengths
- polygon perimeter = closed loop length
- rectangle perimeter = `4 * (halfWidth + halfHeight)`
- ellipse perimeter = Ramanujan-style approximation

These values are recalculated when drawing geometry changes via `withUpdatedShape(...)` / `recalculateMeasurements()`.
The selected-drawing stats UI reads the already-stored measurement values; it does not recompute them at sheet-open time.

## 5. Selected POI distance behavior

Source: [`MapScreenSelectedPoiDistance.kt`](../../app/src/main/java/com/dmcdev/yama/map/screen/MapScreenSelectedPoiDistance.kt)

Behavior:
- only applies when the selected drawing is a `POI`
- uses current resolved user location if it is fresh
- otherwise falls back to `locationClient.getLastKnownLocation(...)`
- if neither fix is fresh, shows `--`

Freshness rules come from [`MapScreenLocationController.kt`](../../app/src/main/java/com/dmcdev/yama/map/location/MapScreenLocationController.kt):
- provider must be non-null
- accuracy must exist and be finite
- accuracy must be `<= 100m`
- age must be `<= 15s`

Distance calculation:
- straight segment distance from user fix to POI via `segmentDistanceMeters(...)`
- formatted with `formatMeasurementDistance(...)`

Current Android nuance:
- the `LaunchedEffect` is keyed by selected drawing id + selected POI point
- user-location changes alone do **not** restart this effect
- so the displayed POI distance is refreshed on selection/point changes, not continuously as the user moves

## 6. Selected POI elevation behavior

Sources:
- [`MapScreenSelectedPoiElevation.kt`](../../app/src/main/java/com/dmcdev/yama/map/screen/MapScreenSelectedPoiElevation.kt)
- [`DrawingCanvasState.kt`](../../app/src/main/java/com/dmcdev/yama/draw/DrawingCanvasState.kt)
- [`MapScreenStyleLoader.kt`](../../app/src/main/java/com/dmcdev/yama/map/screen/MapScreenStyleLoader.kt)

Behavior:
- only applies when the selected drawing is a `POI`
- queries `MapLibreMap.queryRasterDEMElevation(...)`
- requires both:
  - live `MapLibreMap`
  - current style `rasterDemSourceId`
- non-finite query results are discarded
- missing map/style DEM source resolves to `null`

Writeback behavior:
- result is pushed into `DrawingCanvasState.updatePoiElevation(drawingId, elevationMeters)`
- only the selected POI is queried
- elevation is cached onto `drawing.measurements.poiElevationMeters`

UI consequence:
- POI elevation can appear in both the palette preview stats and the info sheet because both read the drawing measurement model

## 7. Line elevation profile behavior

Sources:
- [`DrawingSelectedStats.kt`](../../app/src/main/java/com/dmcdev/yama/draw/DrawingSelectedStats.kt)
- [`MapScreenDrawingStatsSheetEffect.kt`](../../app/src/main/java/com/dmcdev/yama/map/screen/MapScreenDrawingStatsSheetEffect.kt)
- [`DrawingStatsSheet.kt`](../../app/src/main/java/com/dmcdev/yama/draw/DrawingStatsSheet.kt)
- [`ElevationProfile.kt`](../../app/src/main/java/com/dmcdev/yama/elevation/ElevationProfile.kt)

This runs **only** for line drawings and only from the info sheet flow.

### 7.1 Load state machine

`DrawingStatsLineElevationState` is:
- `Idle`
- `Loading`
- `Loaded(profile, stats, partialFailureCount)`
- `Failed(reason)`

`shouldLoadDrawingStatsLineElevation(...)` only starts loading when:
- sheet exists
- drawing mode is `LINE`
- state is `Idle`

So reopen starts a new load; loaded state is not persisted onto the drawing.

### 7.2 DEM sampling rules

Default sampling config:
- minimum spacing: `10m`
- target sample count: `10,000`
- max displayed profile samples after downsample: `200`

Sampling behavior:
- non-line or `< 2` points => no samples
- always includes distance `0`
- always includes total line distance
- long lines increase spacing adaptively via `max(minSpacing, totalDistance / targetSampleCount)`
- intermediate samples are interpolated along each segment
- total distance comes from stored line measurement when present, else last sampled distance

### 7.3 Failure policy

Failure reasons:
- `MissingMap`
- `MissingRasterDemSource`
- `MajorityQueryFailure`
- `NoData`

Rules:
- if more than half the DEM queries fail -> `MajorityQueryFailure`
- if fewer than 2 valid elevation samples remain -> `NoData`
- minority failures are allowed
- when minority failures happen, Android still shows the profile and a note: `Some elevation samples unavailable.`

### 7.4 Ascent / descent policy

Ascent/descent are derived only from the surviving valid elevation samples:
- positive delta contributes to ascent
- negative delta contributes to descent
- missing samples simply drop out

This means Android preserves cumulative distance for the profile samples that survive, but ascent/descent are computed across adjacent valid samples only.

### 7.5 Sheet UI behavior

`DrawingStatsSheet.kt` renders:
- `Loading`: spinner + `Loading elevation profile...`
- `Loaded`: ascent, descent, chart, optional partial-failure note
- `Failed(MissingMap)`: `Map not ready. Reopen stats after map finishes loading.`
- `Failed(MissingRasterDemSource)`: `Elevation data unavailable for current map style.`
- `Failed(MajorityQueryFailure)`: explicit failure message
- `Failed(NoData)`: empty profile content, no hard error text

## 8. Line tracking behavior

Sources:
- [`LineTracking.kt`](../../app/src/main/java/com/dmcdev/yama/draw/LineTracking.kt)
- [`MapRouteDisplayState.kt`](../../app/src/main/java/com/dmcdev/yama/map/screen/route/MapRouteDisplayState.kt)
- [`MapRouteDisplayEffects.kt`](../../app/src/main/java/com/dmcdev/yama/map/screen/route/MapRouteDisplayEffects.kt)
- [`MapRouteDisplayRender.kt`](../../app/src/main/java/com/dmcdev/yama/map/screen/route/MapRouteDisplayRender.kt)
- [`MapChrome.kt`](../../app/src/main/java/com/dmcdev/yama/map/chrome/MapChrome.kt)
- [`MapActionDock.kt`](../../app/src/main/java/com/dmcdev/yama/map/chrome/MapActionDock.kt)

### 8.1 What can be tracked

Trackable targets are:
- committed drawing lines with at least 2 points
- displayed saved routes, converted into a synthetic `MapDrawing` line

Starting drawing tracking:
- sets `trackedLineTarget = Drawing(drawingId)`
- clears previous `trackedLineDistances`
- forces map activity state back to `DEFAULT`

Starting saved-route tracking:
- stores `recordingId`, `routeRegionId`, and raw route points
- clears previous `trackedLineDistances`

`TrackedLineTarget` is saved/restored with `rememberSaveable`.

### 8.2 Auto-stop / auto-clear rules

Tracking distances are recalculated only when all of this is true:
- there is a tracked target
- the tracked drawing still resolves
- the tracked saved route still belongs to the active region / current saved-route set
- user location has a provider

Otherwise Android does one of two things:
- clear distances only
- clear tracking entirely

Examples that clear tracking entirely:
- tracked drawing deleted
- tracked drawing no longer valid as a line
- tracked saved route no longer available
- tracked saved route region no longer matches current active recording region

### 8.3 Geometry algorithm

`calculateLineTrackingResult(...)`:
- converts all points into a local meter plane using the first line point as origin
- uses average latitude for longitude scaling
- projects the user point onto every segment
- clamps projection to segment endpoints
- picks the closest projected point across all segments

Returned result:
- `closestPoint`
- `distanceToStartMeters`
- `distanceToEndMeters`

Important parity detail:
- `distanceToStartMeters = off-line distance to the projected point + along-line distance from start`
- `distanceToEndMeters = off-line distance to the projected point + remaining along-line distance to end`

So these are **not** pure chainage splits.
They include the lateral approach distance from the user to the line.

### 8.4 Presentation

When tracking is active:
- selected line row shows `Tracking` instead of enabled `Track`
- map chrome shows `start: X, end: Y, total: Z`
- action dock shows a stop-tracking FAB

`total` comes from `drawing.measurements.lineDistanceMeters`.
If no current tracking result exists yet, `start` and `end` render as `--`.

## 9. Tests worth porting first

If iOS needs parity checks first, start with these:
- [`DrawingSelectedStatsTest.kt`](../../app/src/test/java/com/dmcdev/yama/draw/DrawingSelectedStatsTest.kt) for sample spacing, failure thresholds, ascent/descent, POI elevation stat formatting
- [`LineTrackingTest.kt`](../../app/src/test/java/com/dmcdev/yama/draw/LineTrackingTest.kt) for projection math and returned start/end distances
- [`MapScreenSelectedPoiDistanceTest.kt`](../../app/src/test/java/com/dmcdev/yama/map/screen/MapScreenSelectedPoiDistanceTest.kt) for fresh-vs-stale location fallback
- [`MapScreenLineTrackingTest.kt`](../../app/src/test/java/com/dmcdev/yama/map/screen/MapScreenLineTrackingTest.kt) for start/stop, saved-route reuse, invalidation, saver behavior
- [`MapScreenDrawingStatsSheetEffectTest.kt`](../../app/src/test/java/com/dmcdev/yama/map/screen/MapScreenDrawingStatsSheetEffectTest.kt) for the sheet-load gate
