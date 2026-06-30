# Canvases GeoJSON / GPX Import-Export Contract

**Android source code is the source of truth.**
This document is a source-driven porting guide for the current Android behavior.
Use it to understand the exact interchange contract, persistence split, import/export policy, and
routing behavior that the iOS port should match.

## Primary source files

Core interchange + persistence:

- [`CanvasPersistence.kt`](../../app/src/main/java/com/dmcdev/yama/draw/CanvasPersistence.kt)
- [`CanvasExportPolicy.kt`](../../app/src/main/java/com/dmcdev/yama/draw/CanvasExportPolicy.kt)
- [
  `DrawingGeoJsonExporter.kt`](../../app/src/main/java/com/dmcdev/yama/draw/DrawingGeoJsonExporter.kt)
- [
  `DrawingGeoJsonImporter.kt`](../../app/src/main/java/com/dmcdev/yama/draw/DrawingGeoJsonImporter.kt)
- [
  `DrawingGeoJsonFeatureProperties.kt`](../../app/src/main/java/com/dmcdev/yama/draw/DrawingGeoJsonFeatureProperties.kt)
- [
  `DrawingGeoJsonFileNames.kt`](../../app/src/main/java/com/dmcdev/yama/draw/DrawingGeoJsonFileNames.kt)
- [`DrawingGpxExporter.kt`](../../app/src/main/java/com/dmcdev/yama/draw/DrawingGpxExporter.kt)
- [`DocumentUriIo.kt`](../../app/src/main/java/com/dmcdev/yama/draw/DocumentUriIo.kt)
- [`CanvasInfo.kt`](../../app/src/main/java/com/dmcdev/yama/draw/CanvasInfo.kt)
- [`DrawingGeometry.kt`](../../app/src/main/java/com/dmcdev/yama/draw/DrawingGeometry.kt)

Map + library orchestration:

- [
  `MapScreenEventBuilder.kt`](../../app/src/main/java/com/dmcdev/yama/map/screen/MapScreenEventBuilder.kt)
- [
  `MapScreenDrawingActions.kt`](../../app/src/main/java/com/dmcdev/yama/map/screen/MapScreenDrawingActions.kt)
- [
  `MapScreenDialogEventBuilder.kt`](../../app/src/main/java/com/dmcdev/yama/map/screen/MapScreenDialogEventBuilder.kt)
- [`MapScreenDialogs.kt`](../../app/src/main/java/com/dmcdev/yama/map/screen/MapScreenDialogs.kt)
- [
  `MapScreenActivityLaunchers.kt`](../../app/src/main/java/com/dmcdev/yama/map/screen/MapScreenActivityLaunchers.kt)
- [
  `MapScreenSharedImport.kt`](../../app/src/main/java/com/dmcdev/yama/map/screen/MapScreenSharedImport.kt)
- [
  `MapScreenRouteActions.kt`](../../app/src/main/java/com/dmcdev/yama/map/screen/MapScreenRouteActions.kt)
- [`MapScreen.kt`](../../app/src/main/java/com/dmcdev/yama/map/screen/MapScreen.kt)
- [`LibraryRoute.kt`](../../app/src/main/java/com/dmcdev/yama/library/LibraryRoute.kt)
- [
  `LibraryActivityLaunchers.kt`](../../app/src/main/java/com/dmcdev/yama/library/LibraryActivityLaunchers.kt)
- [
  `LibraryImportRouting.kt`](../../app/src/main/java/com/dmcdev/yama/library/LibraryImportRouting.kt)

External file/open routing:

- [
  `ExternalFileOpenRequest.kt`](../../app/src/main/java/com/dmcdev/yama/files/ExternalFileOpenRequest.kt)
- [
  `ExternalFileOpenPolicy.kt`](../../app/src/main/java/com/dmcdev/yama/files/ExternalFileOpenPolicy.kt)

GPX serializer reused by drawing export:

- [`RouteGpxRepository.kt`](../../app/src/main/java/com/dmcdev/yama/record/RouteGpxRepository.kt)
- [`RecordingModels.kt`](../../app/src/main/java/com/dmcdev/yama/record/RecordingModels.kt)

Tests that lock behavior:

- [
  `DrawingGeoJsonExporterTest.kt`](../../app/src/test/java/com/dmcdev/yama/draw/DrawingGeoJsonExporterTest.kt)
- [
  `DrawingGeoJsonImporterTest.kt`](../../app/src/test/java/com/dmcdev/yama/draw/DrawingGeoJsonImporterTest.kt)
- [
  `DrawingGpxExporterTest.kt`](../../app/src/test/java/com/dmcdev/yama/draw/DrawingGpxExporterTest.kt)
- [
  `CanvasExportPolicyTest.kt`](../../app/src/test/java/com/dmcdev/yama/draw/CanvasExportPolicyTest.kt)
- [
  `CanvasPersistenceTest.kt`](../../app/src/test/java/com/dmcdev/yama/draw/CanvasPersistenceTest.kt)
- [
  `DrawingGeometrySerializationTest.kt`](../../app/src/test/java/com/dmcdev/yama/draw/DrawingGeometrySerializationTest.kt)
- [
  `ExternalFileOpenRequestTest.kt`](../../app/src/test/java/com/dmcdev/yama/ExternalFileOpenRequestTest.kt)
- [
  `ExternalFileOpenPolicyTest.kt`](../../app/src/test/java/com/dmcdev/yama/ExternalFileOpenPolicyTest.kt)
- [
  `LibraryImportRoutingTest.kt`](../../app/src/test/java/com/dmcdev/yama/library/LibraryImportRoutingTest.kt)

## 1. Big picture

Android has **three distinct serialization/interchange layers** for canvases/drawings.

Important mode distinction:

- `HAND` and `ERASER` are editing/interaction tools, not persisted/exportable drawing features.
- Only `POI`, `LINE`, `POLYGON`, `RECTANGLE`, and `ELLIPSE` should appear in canvas persistence or
  GeoJSON/GPX drawing interchange.

Android has **three distinct serialization/interchange layers** for canvases/drawings:

1. **Saved-canvas persistence JSON**
    - internal app storage only
    - not GeoJSON
    - stored in DataStore via Gson
2. **GeoJSON canvas interchange**
    - the only canvas import format
    - also the primary canvas export format
3. **GPX drawing export**
    - export-only for drawings
    - limited to a **selected** line or polygon drawing
    - reuses the recording GPX serializer

Important parity boundary:

- **Canvas import is GeoJSON-only**.
- **GPX import belongs to the recordings/activities pipeline, not the canvas pipeline**.
- The UI may present both file types in some places, but only GeoJSON becomes a canvas.

## 2. Internal saved-canvas persistence is a separate contract from GeoJSON

`CanvasPersistence.kt` defines durable saved canvases as:

- `SavedCanvas.id`
- `userId`
- `regionId`
- `info` (`CanvasInfo` title/notes)
- `createdAtEpochMs`
- `updatedAtEpochMs`
- `drawings`

This is encoded into DataStore JSON using `drawingCanvasGson()`.
That Gson instance installs [
`DrawingGeometryTypeAdapter`](../../app/src/main/java/com/dmcdev/yama/draw/DrawingGeometry.kt), so
internal persistence preserves canonical geometry types directly:

- `single_point`
- `point_list`
- `rectangle`
- `ellipse`

That is very different from GeoJSON export, where rectangle/ellipse are emitted as **Polygon render
geometry plus extra properties**.

### Internal persistence properties

Internal saved-canvas persistence preserves:

- canvas title/notes
- per-drawing title/notes
- canonical rectangle geometry
- canonical ellipse geometry
- regular point-list geometry
- drawing colors and measurements

Tests locking this:

- [
  `CanvasPersistenceTest.kt`](../../app/src/test/java/com/dmcdev/yama/draw/CanvasPersistenceTest.kt)
- [
  `DrawingGeometrySerializationTest.kt`](../../app/src/test/java/com/dmcdev/yama/draw/DrawingGeometrySerializationTest.kt)

### Backward compatibility

`StoredCanvasRecord` supports older payloads with:

- legacy top-level `name`
- legacy top-level `notes`
- drawings missing `info`

So the current Android app can read older internal saved-canvas payloads.
This compatibility behavior is **internal persistence only** and should not be confused with GeoJSON
import.

## 3. Export policy before any file is produced

`CanvasExportPolicy.kt` defines the gating rules.

### 3.1 Export is allowed only for committed drawings

`canExportCommittedDrawings(hasCommittedDrawings, hasActiveStroke)` returns true only when:

- there is at least one committed drawing
- there is **no** active stroke

This shows up in both policy tests and UI wiring:

- [
  `CanvasExportPolicyTest.kt`](../../app/src/test/java/com/dmcdev/yama/draw/CanvasExportPolicyTest.kt)
- [`MapScreenContent.kt`](../../app/src/main/java/com/dmcdev/yama/map/screen/MapScreenContent.kt)
- [`CanvasDialogs.kt`](../../app/src/main/java/com/dmcdev/yama/draw/CanvasDialogs.kt)

So iOS parity should not let users export:

- an empty canvas
- a canvas while a live in-progress stroke/shape is still active

### 3.2 Export scopes differ by surface

`ExportScope` has two values:

- `SelectedDrawing` -> metadata value `selected_drawing`
- `EntireCanvas` -> metadata value `entire_canvas`

But Android does **not** expose both scopes everywhere.

From [`CanvasExportPolicy.kt`](../../app/src/main/java/com/dmcdev/yama/draw/CanvasExportPolicy.kt):

- `drawingSessionExportScopes()` -> both scopes
- `savedCanvasExportScopes()` -> only `EntireCanvas`

So:

- live map drawing-session export can export either selected drawing or entire canvas
- library/saved-canvas export is entire-canvas only

Tests:

- [
  `CanvasExportPolicyTest.kt`](../../app/src/test/java/com/dmcdev/yama/draw/CanvasExportPolicyTest.kt)

### 3.3 Initial export scope resolution

`resolveInitialExportScope(...)` preserves a preferred scope only if it is valid for the current
state.
If `SelectedDrawing` is preferred but no selected drawing exists, Android falls back.

This matters because the export dialog is state-sensitive, not just a static form.

## 4. Export dialog behavior and UX constraints

The shared dialog UI is [
`CanvasExportDialog`](../../app/src/main/java/com/dmcdev/yama/draw/CanvasDialogs.kt).

Important behavior:

- confirm requires a nonblank file name
- selected scope must be valid for current available scopes
- export is blocked if an active stroke exists
- export is blocked for `SelectedDrawing` if no drawing is selected
- helper text says the Android document picker opens **after** tapping Save

### 4.1 GPX format options are conditionally shown

The GPX/GeoJSON format radio options are **not always visible**.
They are shown only when:

- current scope is `SelectedDrawing`
- selected drawing exists
- selected drawing supports GPX export

This logic is built from:

- [
  `DrawingGpxExporter.canExportSelectedDrawingAsGpx(...)`](../../app/src/main/java/com/dmcdev/yama/draw/DrawingGpxExporter.kt)
- [`MapScreenDialogs.kt`](../../app/src/main/java/com/dmcdev/yama/map/screen/MapScreenDialogs.kt)
- [`LibraryRoute.kt`](../../app/src/main/java/com/dmcdev/yama/library/LibraryRoute.kt)

So in Android:

- **entire-canvas export is always GeoJSON-only**
- GPX is not a general export format toggle
- GPX is a narrow option surfaced only when the selected drawing is compatible

### 4.2 Scope/format defaults

`openDrawingExportDialog(...)` in [
`MapScreenDrawingActions.kt`](../../app/src/main/java/com/dmcdev/yama/map/screen/MapScreenDrawingActions.kt):

- seeds dialog context from the current drawings + metadata
- chooses initial scope based on selection and allowed scopes
- sets initial format to `GeoJson`
- computes a default file name stem

So GPX is never the initial default format.
It must be explicitly chosen when allowed.

## 5. File names are generated from region + canvas + drawing + date

[
`DrawingGeoJsonFileNames.kt`](../../app/src/main/java/com/dmcdev/yama/draw/DrawingGeoJsonFileNames.kt)
defines the naming rules.

`buildDrawingExportFileName(...)` builds:

- sanitized region id part, fallback `region`
- sanitized canvas name part, fallback `canvas`
- optional `drawing-{id}` suffix for selected-drawing scope
- export date (`YYYY-MM-DD`)
- chosen format extension

Example from tests:

- `region-42_Survey-notes_drawing-12_2026-04-22.geojson`
- `region-42_Survey-notes_drawing-12_2026-04-22.gpx`

Sanitization rules:

- trim input
- replace non `[A-Za-z0-9._-]` runs with `-`
- trim leading/trailing `-`, `_`, `.`
- fallback if empty

During dialog editing Android keeps a **file stem** in state.
On confirm it normalizes the extension based on the chosen format.

Tests:

- [
  `DrawingGeoJsonExporterTest.kt`](../../app/src/test/java/com/dmcdev/yama/draw/DrawingGeoJsonExporterTest.kt)
- [
  `DrawingGpxExporterTest.kt`](../../app/src/test/java/com/dmcdev/yama/draw/DrawingGpxExporterTest.kt)

## 6. GeoJSON export contract: top-level structure

`DrawingGeoJsonExporter.buildGeoJson(...)` produces a pretty-printed JSON string via `toString(2)`.

Top-level shape:

```json
{
  "type": "FeatureCollection",
  "metadata": {
    "regionId": "region-42",
    "canvasName": "Survey notes",
    "notes": "creek by fence",
    "canvasId": "canvas-7",
    "exportedAt": "2026-04-22T12:00:00Z",
    "scope": "entire_canvas"
  },
  "features": [ ... ]
}
```

### 6.1 Metadata fields written by Android

Possible top-level `metadata` keys:

- `regionId`
- `canvasName`
- `notes`
- `canvasId`
- `exportedAt`
- `scope`

Only `exportedAt` and `scope` are always written.
The others are omitted if null.

### 6.2 Metadata fields actually read on import

`DrawingGeoJsonImporter.parseGeoJson(...)` reads only:

- `metadata.regionId` -> required
- `metadata.canvasName` -> optional
- `metadata.notes` -> optional

It ignores:

- `metadata.canvasId`
- `metadata.exportedAt`
- `metadata.scope`

This is a major contract detail:
**export writes more metadata than import consumes**.

## 7. GeoJSON export contract: feature geometry mapping

The exporter maps app drawing modes to GeoJSON geometry types as follows.

### 7.1 POI -> `Point`

For `DrawMode.POI`:

- use `SinglePointGeometry.point` when available
- otherwise fallback to `renderPoints().singleOrNull()`
- require exactly one point

Coordinates are `[longitude, latitude]`.

### 7.2 LINE -> `LineString`

For `DrawMode.LINE`:

- geometry is exported as `LineString`
- at least two points required

`HAND` and `ERASER` are tool modes and should not be exported as GeoJSON features.

### 7.3 POLYGON / RECTANGLE / ELLIPSE -> `Polygon`

For `DrawMode.POLYGON`, `DrawMode.RECTANGLE`, `DrawMode.ELLIPSE`:

- exporter uses `drawing.geometry.renderPoints()`
- requires at least three points
- writes a GeoJSON polygon ring
- closes the ring by repeating the first point if necessary

This means:

- rectangles are **not** exported as canonical rectangles in geometry
- ellipses are **not** exported as analytic ellipses in geometry
- both are exported as polygon approximations

Android relies on extra properties to reconstruct rectangle/ellipse canonically on import.

## 8. GeoJSON export contract: feature properties

Every exported feature gets:

```json
{
  "type": "Feature",
  "geometry": { ... },
  "properties": {
    "drawingId": 1,
    "mode": "LINE",
    "colorLabel": "Red",
    "colorHex": "#FF3B30",
    "name": "Fence line",
    "notes": "Follow creek edge",
    "measurements": {
      "lineDistanceMeters": 123.4,
      "perimeterMeters": 456.7
    },
    "canvasId": "canvas-7",
    "canvasName": "Survey notes"
  }
}
```

### 8.1 Properties written for every feature

Always written:

- `drawingId`
- `mode`
- `colorLabel`
- `colorHex`
- `measurements` object

Conditionally written:

- `name` when nonblank
- `notes` when nonblank
- `canvasId` when top-level metadata has one
- `canvasName` when top-level metadata has one

### 8.2 Measurements are exported but not imported

The exporter writes `measurements`:

- `lineDistanceMeters`
- `perimeterMeters`

The importer does **not** read them.
So measurements are informational in interchange, not authoritative import state.

### 8.3 Canvas linkage fields are exported per feature but not consumed on import

The exporter duplicates `canvasId` and `canvasName` onto each feature.
The importer ignores both.

That means Android treats these as advisory/diagnostic metadata, not as identity inputs.

### 8.4 Drawing info field names

Per-drawing title/notes use generic property names:

- `name`
- `notes`

These helpers live in [
`DrawingGeoJsonFeatureProperties.kt`](../../app/src/main/java/com/dmcdev/yama/draw/DrawingGeoJsonFeatureProperties.kt).

## 9. Rectangle and ellipse shape metadata in GeoJSON

Rectangles and ellipses carry extra per-feature properties.

### 9.1 Rectangle properties

When geometry is `RectangleGeometry`, exporter adds:

- `center`: `[longitude, latitude]`
- `halfWidthMeters`
- `halfHeightMeters`
- `rotationDegrees`

### 9.2 Ellipse properties

When geometry is `EllipseGeometry`, exporter adds:

- `center`: `[longitude, latitude]`
- `radiusXMeters`
- `radiusYMeters`
- `rotationDegrees`

These fields are required for canonical shape reconstruction on import.
Without them, the importer can still accept the polygon ring, but only as a plain polygon fallback.

Tests:

- [
  `DrawingGeoJsonExporterTest.kt`](../../app/src/test/java/com/dmcdev/yama/draw/DrawingGeoJsonExporterTest.kt)
- [
  `DrawingGeoJsonImporterTest.kt`](../../app/src/test/java/com/dmcdev/yama/draw/DrawingGeoJsonImporterTest.kt)

## 10. GeoJSON import contract: top-level validation rules

`DrawingGeoJsonImporter.parseGeoJson(...)` is strict about file shape.

It fails when:

- JSON is invalid -> `Invalid GeoJSON file.`
- top-level `type != FeatureCollection` -> `Only GeoJSON FeatureCollection files can be imported.`
- `features` array missing -> `GeoJSON file is missing a features array.`
- `metadata.regionId` missing or blank -> `GeoJSON import requires metadata.regionId.`
- no supported features survive parsing -> `No supported GeoJSON drawings were found.`

Important: `metadata.regionId` is mandatory even if feature-level properties contain some other
region id.

Tests:

- [
  `DrawingGeoJsonImporterTest.kt`](../../app/src/test/java/com/dmcdev/yama/draw/DrawingGeoJsonImporterTest.kt)

## 11. GeoJSON import contract: canvas-level metadata rules

From `parseGeoJson(...)`:

### 11.1 Region id

`payload.regionId` comes only from `metadata.regionId`.
It is trimmed and must be nonblank.

Feature-level `properties.regionId` is ignored.
There is an explicit test for this.

### 11.2 Canvas name

Canvas title resolution order:

1. trimmed `metadata.canvasName`
2. file display name stem with `.geojson` stripped
3. fallback string `Imported canvas`

So external files without `canvasName` inherit the picked file name.

### 11.3 Canvas notes

Canvas notes come from top-level `metadata.notes`.
If missing, Android uses `""`.

Subtle detail:

- top-level notes are read with `optString(...).orEmpty()`
- unlike per-drawing notes, they are **not** normalized through the drawing-info helper

So the importer is stricter/cleaner for per-drawing notes than for canvas-level notes.

### 11.4 Imported canvas info object

`ImportedCanvasPayload.info` simply exposes:

- `CanvasInfo(title = canvasName, notes = canvasNotes)`

That info is then used by higher layers when saving the imported canvas.

## 12. GeoJSON import contract: feature acceptance, skipping, and id assignment

Android does **partial import**.
It does not fail the whole file because one feature is unsupported or malformed.

For each feature in `features[]`:

- if it is not a valid `Feature` object -> skip
- if geometry type unsupported -> skip
- if geometry malformed -> skip
- if feature-specific semantic rules fail -> skip

Each skipped feature increments `skippedFeatureCount`.
If at least one feature imports successfully, the import succeeds and the skip count is surfaced to
the user.

### 12.1 Imported drawing ids are reassigned

Incoming `properties.drawingId` is ignored.
Imported drawings get fresh ids based on accepted order:

- first accepted feature -> id `0`
- second accepted feature -> id `1`
- etc.

Because skipped features do not increment the accepted list size, imported ids are dense and
recomputed.

This is important: Android treats external GeoJSON as **content**, not as authoritative stable
drawing identity.

## 13. GeoJSON import contract: geometry-type handling

### 13.1 `Point`

`Point` imports only if:

- properties `mode == "POI"`
- coordinates parse successfully

A generic Point without `mode=POI` is skipped.

### 13.2 `LineString`

`LineString` imports when:

- at least two valid coordinate pairs parse

Mode resolution:

- `mode == HAND` -> skip as unsupported tool-mode content
- `mode == ERASER` -> skip as unsupported tool-mode content
- everything else -> import as `DrawMode.LINE`

So a missing or unknown mode on a valid line becomes a regular line, but tool-only modes do not
import as drawing features.

### 13.3 `Polygon`

`Polygon` imports using only the **first ring**.
Rules:

- first ring must exist
- coordinates must parse
- duplicate closing point is dropped if present
- resulting point list must have at least 3 points

Mode resolution:

- `mode == RECTANGLE` -> attempt rectangle reconstruction
- `mode == ELLIPSE` -> attempt ellipse reconstruction
- otherwise -> plain polygon

## 14. Rectangle/ellipse reconstruction and polygon fallback

This is one of the most important GeoJSON parity details.

### 14.1 Rectangle import

If `properties.mode == RECTANGLE`, importer tries to read:

- `center`
- `halfWidthMeters`
- `halfHeightMeters`
- `rotationDegrees`

If any are missing/invalid, or either half-dimension is `<= 0`, rectangle reconstruction fails.

When that happens Android does **not** reject the feature.
It falls back to:

- `PointListGeometry(ringPoints)`
- final mode `POLYGON`

### 14.2 Ellipse import

If `properties.mode == ELLIPSE`, importer tries to read:

- `center`
- `radiusXMeters`
- `radiusYMeters`
- `rotationDegrees`

If any are missing/invalid, or either radius is `<= 0`, ellipse reconstruction fails.

Again, Android falls back to plain polygon import.

### 14.3 Final mode comes from reconstructed geometry, not requested mode

After reconstruction attempt, importer derives final mode from the actual geometry object:

- `RectangleGeometry` -> `RECTANGLE`
- `EllipseGeometry` -> `ELLIPSE`
- `PointListGeometry` -> `POLYGON`

So shape metadata is **advisory until validated**.
The actual imported type depends on successful canonical reconstruction.

## 15. Coordinate parsing rules

GeoJSON coordinate arrays are parsed as:

- index 0 = longitude
- index 1 = latitude

If either is missing or non-finite, the coordinate fails.

So Android is explicit about standard GeoJSON lon/lat ordering.
Tests confirm this for import and export.

## 16. Color import/export rules

### 16.1 Export

Exporter always writes:

- `colorLabel`
- `colorHex`

### 16.2 Import

Importer resolves color as follows:

1. read trimmed `colorHex`
2. normalize to `#RRGGBB` or `#AARRGGBB`
3. if it matches a preset `DrawingColor.options`, use that preset
4. else if it parses as a valid color, create a custom `DrawingColor` using:
    - label = imported label, or hex string if missing
    - hex = normalized hex
    - swatchColor = parsed color
5. else default to `DrawingColor.Red`

So Android supports custom imported colors beyond the built-in presets.

Tests:

- [
  `DrawingGeoJsonImporterTest.kt`](../../app/src/test/java/com/dmcdev/yama/draw/DrawingGeoJsonImporterTest.kt)

## 17. Per-drawing name/notes import/export rules

The shared helpers in [
`DrawingGeoJsonFeatureProperties.kt`](../../app/src/main/java/com/dmcdev/yama/draw/DrawingGeoJsonFeatureProperties.kt)
define this contract.

### 17.1 Export

Exporter writes:

- `name` only when nonblank
- `notes` only when nonblank

Blank per-drawing metadata is omitted entirely.

### 17.2 Import

Importer reads:

- `name` -> trim; blank becomes `null`
- `notes` -> blank becomes `""`

So Android normalizes drawing metadata more aggressively on import than on export.

Tests:

- drawing info round-trip
- missing drawing metadata -> `CanvasInfo()`
- blank drawing notes -> empty string

## 18. Properties exported but ignored on import

Android GeoJSON export includes several fields that the importer ignores:

- `properties.drawingId`
- `properties.measurements`
- `properties.canvasId`
- `properties.canvasName`
- top-level `metadata.canvasId`
- top-level `metadata.exportedAt`
- top-level `metadata.scope`

That means the actual import contract is narrower than the export surface.
If the iOS app writes extra fields for interoperability, Android-style parity says that is fine as
long as the importer still only depends on the narrow required subset.

## 19. What happens after a GeoJSON import succeeds

`importGeoJsonFile(...)` in [
`MapScreenSharedImport.kt`](../../app/src/main/java/com/dmcdev/yama/map/screen/MapScreenSharedImport.kt)
immediately persists the import as a **new saved canvas**.

Behavior:

- current user id required
- parse GeoJSON into `ImportedCanvasPayload`
- save to `CanvasRepository.saveCanvas(...)` with `canvasId = null`
- region = `payload.regionId`
- name = `payload.canvasName`
- notes = `payload.canvasNotes`
- drawings = imported drawings

Critical consequence:

- imported GeoJSON **never overwrites** an existing saved canvas
- exported `canvasId` is ignored for persistence identity
- every import becomes a new saved canvas id

If the imported region matches the active canvas region, Android also refreshes the in-memory
saved-canvas list for that region.

## 20. User-visible import result behavior

`SharedGeoJsonImportResult.successMessage(...)` formats user feedback as:

- `Imported {name}.`
- or `Imported {name} into region {regionId}.`
- plus `Skipped N feature(s).` if partial skips occurred

So partial success is surfaced as success-with-warning, not failure.

## 21. Region routing after external GeoJSON import

When import happens from the map screen or an external open intent, Android may attempt to move the
map to the imported region.

`onExternalGeoJsonImported(...)` in [
`MapScreenRouteActions.kt`](../../app/src/main/java/com/dmcdev/yama/map/screen/MapScreenRouteActions.kt)
does this:

- if imported `regionId == activeCanvasRegionId` -> no region change
- else call `mapViewModel.openRegionById(targetRegionId)`
- interpret result via `resolveExternalGeoJsonImportAction(...)`

From [
`ExternalFileOpenPolicy.kt`](../../app/src/main/java/com/dmcdev/yama/files/ExternalFileOpenPolicy.kt):

- online/offline open resolved -> `OpenTargetRegion`
- unresolved -> show error toast `Imported GeoJSON region not available in app.`

Important nuance:

- the canvas is already imported and saved **before** this routing decision
- routing failure does not undo the imported saved canvas

## 22. Library GeoJSON import behavior

The library uses the same underlying importer/exporter, but the post-import behavior differs.

`rememberLibraryActivityLaunchers(...)` in [
`LibraryActivityLaunchers.kt`](../../app/src/main/java/com/dmcdev/yama/library/LibraryActivityLaunchers.kt):

- imports GeoJSON with `activeCanvasRegionId = null`
- shows success/error toast
- calls `onCanvasImported`

`LibraryRoute.kt` then:

- switches to `LibraryTab.Canvases`
- refreshes the library listing

There is no immediate map-region-open attempt inside the library import flow itself.

## 23. MIME type and file-kind detection rules

Android accepts imperfect MIME reporting and falls back to file extensions.

### 23.1 Picker MIME arrays

From [
`MapScreenActivityLaunchers.kt`](../../app/src/main/java/com/dmcdev/yama/map/screen/MapScreenActivityLaunchers.kt):

- GeoJSON picker types: `application/geo+json`, `application/json`, `*/*`
- GPX picker types: `application/gpx+xml`, `application/xml`, `text/xml`, `*/*`

The library combines both into one import picker via [
`LibraryImportRouting.kt`](../../app/src/main/java/com/dmcdev/yama/library/LibraryImportRouting.kt).

### 23.2 Final file-kind resolution

`resolveExternalFileOpenKind(...)` in [
`ExternalFileOpenRequest.kt`](../../app/src/main/java/com/dmcdev/yama/files/ExternalFileOpenRequest.kt):

- `application/gpx+xml` -> GPX
- `application/xml` / `text/xml` -> GPX only if extension is `.gpx`
- `application/geo+json` -> GeoJSON
- `application/json` -> GeoJSON only if extension is `.geojson`
- otherwise fall back to extension alone

Tests lock this exact behavior.

This means Android is intentionally conservative with generic JSON/XML MIME types.
It requires the expected file extension before deciding the kind.

## 24. Document I/O details

`DocumentUriIo.kt` defines shared Android document I/O.

Rules:

- read import text as UTF-8
- write export text as UTF-8
- use `OpenableColumns.DISPLAY_NAME` for file display name when available
- throw `GeoJsonImportException("Unable to open the selected file.")` if import stream cannot open
- throw `IOException("Unable to open export destination.")` if export destination cannot open

For iOS parity, the exact file-provider APIs will differ, but behaviorally this is:

- text-based formats
- UTF-8
- display-name-aware import fallback naming
- explicit read/write failures surfaced to the user

## 25. Map-screen GeoJSON export plumbing

Live drawing-session export originates from:

- [
  `MapScreenEventBuilder.kt`](../../app/src/main/java/com/dmcdev/yama/map/screen/MapScreenEventBuilder.kt)
- [
  `MapScreenDrawingActions.kt`](../../app/src/main/java/com/dmcdev/yama/map/screen/MapScreenDrawingActions.kt)
- [
  `MapScreenDialogEventBuilder.kt`](../../app/src/main/java/com/dmcdev/yama/map/screen/MapScreenDialogEventBuilder.kt)
- [
  `MapScreenActivityLaunchers.kt`](../../app/src/main/java/com/dmcdev/yama/map/screen/MapScreenActivityLaunchers.kt)

Flow:

1. snapshot committed drawings from `drawingCanvasState.snapshotDrawings()`
2. capture metadata from current active canvas/session
3. open export dialog
4. user confirms scope/format/file name
5. store `PendingDrawingExportRequest`
6. launch Android `CreateDocument`
7. consume pending request when destination URI returns
8. build GeoJSON string
9. write text to destination URI
10. show success/failure toast

Important details:

- live-session export uses the current draft/canvas metadata, not the saved-canvas library row
  metadata
- confirm time updates `metadata.exportedAt = OffsetDateTime.now().toString()`

## 26. Library GeoJSON export plumbing

Library export uses the same exporter and pending-request pattern, but:

- drawings come from a saved canvas row
- available scopes are fixed to `EntireCanvas`
- metadata comes from the saved canvas row and its region

See:

- [`LibraryRoute.kt`](../../app/src/main/java/com/dmcdev/yama/library/LibraryRoute.kt)
- [
  `LibraryActivityLaunchers.kt`](../../app/src/main/java/com/dmcdev/yama/library/LibraryActivityLaunchers.kt)

## 27. GPX export is drawing-to-recorded-route conversion

`DrawingGpxExporter.kt` does **not** write XML directly.
It first converts the selected drawing into a [
`RecordedRoute`](../../app/src/main/java/com/dmcdev/yama/record/RecordingModels.kt), then hands that
route to [
`RouteGpxRepository.serializeRoute(...)`](../../app/src/main/java/com/dmcdev/yama/record/RouteGpxRepository.kt).

This is the central GPX parity rule:

- drawing GPX export is implemented as **route export reuse**, not a separate GPX writer.

## 28. GPX export eligibility rules

`DrawingGpxExporter.canExportSelectedDrawingAsGpx(...)` returns true only when:

- scope is `SelectedDrawing`
- selected drawing exists
- selected drawing mode is `LINE` or `POLYGON`

It returns false for:

- `EntireCanvas`
- `POI`
- `RECTANGLE`
- `ELLIPSE`
- any missing selection

Tests:

- [
  `DrawingGpxExporterTest.kt`](../../app/src/test/java/com/dmcdev/yama/draw/DrawingGpxExporterTest.kt)

This is why the export dialog only exposes GPX for selected line/polygon drawings.

## 29. GPX export route-building rules

`DrawingGpxExporter.buildRoute(...)` enforces:

- scope must be `SelectedDrawing`
- selected drawing must still exist
- selected drawing must support GPX export
- final route must have at least two points

### 29.1 LINE behavior

For a line:

- use render points in their original order

### 29.2 POLYGON behavior

For a polygon:

- use render points
- close the ring by repeating the first point if needed

So polygon GPX export becomes a closed track loop.

### 29.3 Unsupported modes

If the selected drawing is not line/polygon, export fails.
Rectangles and ellipses do not get a GPX approximation path export.

## 30. GPX export metadata rules

`buildRoute(...)` creates:

- `RecordedRoute.name = routeName`
- `exportedAtEpochMillis = now`
- `recordedDurationMillis = 0L`
- `points = converted drawing points`
- `regionMetadata = metadata.toRecordingRegionMetadata()`
- `notes` left at default empty string

Important consequences:

### 30.1 GPX route name comes from the export file name stem

In map/library activity launchers, `routeName` is derived from the chosen file name without `.gpx`.
It is **not** pulled from the drawing name.

### 30.2 GPX export drops per-drawing notes/title metadata

Because `buildRoute(...)` does not populate `RecordedRoute.notes`, the resulting GPX does not carry
drawing notes as route notes.
Any selected drawing name/notes are not mapped into the recorded-route model here.

### 30.3 Region metadata is lossy and recording-shaped

`ExportableCanvasMetadata.toRecordingRegionMetadata()` produces:

- `regionId = metadata.regionId`
- `regionName = metadata.canvasName`
- `regionSlug = null`
- `source = "drawing_export"`

If both `regionId` and `canvasName` are blank/null, region metadata is omitted entirely.

This is another key parity detail:
**drawing GPX export repurposes canvas metadata into recording-region metadata**, and it uses the
canvas name as the route region name.

## 31. What GPX serialization actually writes

`RouteGpxRepository.serializeRoute(...)` builds a GPX document containing:

- `<metadata>`
- `<trk>`
- one `<trkseg>`
- one `<trkpt>` per exported point

Relevant behaviors from [
`RouteGpxRepository.kt`](../../app/src/main/java/com/dmcdev/yama/record/RouteGpxRepository.kt):

- metadata name = route name
- metadata desc built from region metadata (`regionName | id=... | source=...`)
- metadata time = derived start time or exported-at time
- track name = route name
- track description only if route notes nonblank
- Yama-specific metadata extensions added under `<extensions>`

Because drawing GPX export leaves notes blank, GPX drawing exports normally have:

- track name
- metadata description based on region metadata
- **no** track description from drawing notes

Tests:

- [
  `DrawingGpxExporterTest.kt`](../../app/src/test/java/com/dmcdev/yama/draw/DrawingGpxExporterTest.kt)

## 32. Recording GPX import is adjacent, but not canvas import

The map and library import UIs support both GeoJSON and GPX, but GPX files route into the recording
pipeline:

- [
  `MapScreenSharedImport.kt`](../../app/src/main/java/com/dmcdev/yama/map/screen/MapScreenSharedImport.kt)
- [`RouteGpxRepository.kt`](../../app/src/main/java/com/dmcdev/yama/record/RouteGpxRepository.kt)

This matters for the iOS port because a combined import surface may exist, but the behavior should
stay split:

- `.geojson` -> saved canvas import
- `.gpx` -> saved recording import

Do not treat GPX as an alternate canvas import format.
Android does not.

## 33. Round-trip fidelity expectations

The Android source implies these fidelity expectations.

### 33.1 Internal saved-canvas persistence is highest fidelity

It preserves canonical shapes and app-specific data directly.
This is the authoritative durable storage format for app state.

### 33.2 GeoJSON is the canvas interchange format

It round-trips well for:

- lines
- polygons
- POIs
- rectangles/ellipses **when Android-specific shape metadata is preserved**
- per-drawing color
- per-drawing title/notes
- top-level canvas title/notes
- routing region id

But GeoJSON import intentionally ignores:

- saved canvas identity
- drawing identity
- undo/redo history
- measurements
- export scope/export timestamp

### 33.3 GPX is a lossy export path

It preserves:

- point sequence
- polygon closure as a route loop
- route/export timestamp
- some region metadata

It does **not** preserve:

- canvas identity
- drawing identity
- drawing color
- drawing notes/title mapping
- rectangle/ellipse semantics
- multiple drawings
- entire-canvas content

## 34. Porting checklist

If iOS parity matters, preserve all of these:

- internal saved-canvas persistence remains separate from external GeoJSON
- internal persistence preserves canonical rectangle/ellipse geometry
- GeoJSON import requires `FeatureCollection` and `metadata.regionId`
- GeoJSON import accepts partial success and reports skipped feature counts
- imported drawing ids are reassigned sequentially
- imported canvases are always saved as **new** saved canvases, never overwrite by imported
  `canvasId`
- GeoJSON export writes top-level metadata plus per-feature properties
- importer consumes only a subset of those exported fields
- rectangles/ellipses export as polygons plus canonical reconstruction metadata
- rectangle/ellipse import falls back to plain polygon if shape metadata is invalid
- generic Point features without `mode=POI` are skipped
- generic/unknown line modes fall back to `LINE`
- only first polygon ring is imported
- coordinate order is standard GeoJSON `[lon, lat]`
- custom imported colors are supported from valid hex
- per-drawing blank notes normalize to empty
- export is blocked while an active stroke exists
- live session export supports selected drawing or entire canvas
- saved-canvas/library export supports entire canvas only
- GPX export is available only for selected line/polygon drawings
- GPX export uses file-name stem as route name
- GPX export does not carry drawing notes/title into route notes
- drawing GPX export reuses the recording GPX serializer
- file-kind detection uses MIME first but requires `.geojson`/`.gpx` for generic JSON/XML types
- external GeoJSON import may open/switch to the imported region, but the imported canvas is already
  saved even if routing fails

## 35. Best reading order for an iOS implementer

Read in this order:

1. [
   `DrawingGeoJsonExporter.kt`](../../app/src/main/java/com/dmcdev/yama/draw/DrawingGeoJsonExporter.kt)
2. [
   `DrawingGeoJsonImporter.kt`](../../app/src/main/java/com/dmcdev/yama/draw/DrawingGeoJsonImporter.kt)
3. [
   `DrawingGeoJsonFeatureProperties.kt`](../../app/src/main/java/com/dmcdev/yama/draw/DrawingGeoJsonFeatureProperties.kt)
4. [`DrawingGpxExporter.kt`](../../app/src/main/java/com/dmcdev/yama/draw/DrawingGpxExporter.kt)
5. [`CanvasExportPolicy.kt`](../../app/src/main/java/com/dmcdev/yama/draw/CanvasExportPolicy.kt)
6. [
   `DrawingGeoJsonFileNames.kt`](../../app/src/main/java/com/dmcdev/yama/draw/DrawingGeoJsonFileNames.kt)
7. [
   `MapScreenDrawingActions.kt`](../../app/src/main/java/com/dmcdev/yama/map/screen/MapScreenDrawingActions.kt)
8. [
   `MapScreenDialogEventBuilder.kt`](../../app/src/main/java/com/dmcdev/yama/map/screen/MapScreenDialogEventBuilder.kt)
9. [
   `MapScreenActivityLaunchers.kt`](../../app/src/main/java/com/dmcdev/yama/map/screen/MapScreenActivityLaunchers.kt)
10. [
    `MapScreenSharedImport.kt`](../../app/src/main/java/com/dmcdev/yama/map/screen/MapScreenSharedImport.kt)
11. [
    `ExternalFileOpenRequest.kt`](../../app/src/main/java/com/dmcdev/yama/files/ExternalFileOpenRequest.kt)
12. [
    `ExternalFileOpenPolicy.kt`](../../app/src/main/java/com/dmcdev/yama/files/ExternalFileOpenPolicy.kt)
13. [`CanvasPersistence.kt`](../../app/src/main/java/com/dmcdev/yama/draw/CanvasPersistence.kt)
14. [`DrawingGeometry.kt`](../../app/src/main/java/com/dmcdev/yama/draw/DrawingGeometry.kt)
15. [`RouteGpxRepository.kt`](../../app/src/main/java/com/dmcdev/yama/record/RouteGpxRepository.kt)

Then validate behavior with:

- [
  `DrawingGeoJsonExporterTest.kt`](../../app/src/test/java/com/dmcdev/yama/draw/DrawingGeoJsonExporterTest.kt)
- [
  `DrawingGeoJsonImporterTest.kt`](../../app/src/test/java/com/dmcdev/yama/draw/DrawingGeoJsonImporterTest.kt)
- [
  `DrawingGpxExporterTest.kt`](../../app/src/test/java/com/dmcdev/yama/draw/DrawingGpxExporterTest.kt)
- [
  `CanvasExportPolicyTest.kt`](../../app/src/test/java/com/dmcdev/yama/draw/CanvasExportPolicyTest.kt)
- [
  `CanvasPersistenceTest.kt`](../../app/src/test/java/com/dmcdev/yama/draw/CanvasPersistenceTest.kt)
- [
  `DrawingGeometrySerializationTest.kt`](../../app/src/test/java/com/dmcdev/yama/draw/DrawingGeometrySerializationTest.kt)
- [
  `ExternalFileOpenRequestTest.kt`](../../app/src/test/java/com/dmcdev/yama/ExternalFileOpenRequestTest.kt)
- [
  `ExternalFileOpenPolicyTest.kt`](../../app/src/test/java/com/dmcdev/yama/ExternalFileOpenPolicyTest.kt)
- [
  `LibraryImportRoutingTest.kt`](../../app/src/test/java/com/dmcdev/yama/library/LibraryImportRoutingTest.kt)
