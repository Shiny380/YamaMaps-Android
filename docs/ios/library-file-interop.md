# Library and File Interop

## Purpose

Library and file-open behavior for iOS port.
Code wins if doc and code fight.
Related:
- [canvases-geojson-gpx-import-export.md](./canvases-geojson-gpx-import-export.md)
- [canvases-library-reopen-cross-region-navigation.md](./canvases-library-reopen-cross-region-navigation.md)
- [recording-flows.md](./recording-flows.md)

## Main source files

- [`LibraryRoute.kt`](../../app/src/main/java/com/dmcdev/yama/library/LibraryRoute.kt)
- [`LibraryScreen.kt`](../../app/src/main/java/com/dmcdev/yama/library/LibraryScreen.kt)
- [`LibraryModels.kt`](../../app/src/main/java/com/dmcdev/yama/library/LibraryModels.kt)
- [`LibraryActivityLaunchers.kt`](../../app/src/main/java/com/dmcdev/yama/library/LibraryActivityLaunchers.kt)
- [`LibraryImportRouting.kt`](../../app/src/main/java/com/dmcdev/yama/library/LibraryImportRouting.kt)
- [`LibraryMapOpenRequest.kt`](../../app/src/main/java/com/dmcdev/yama/library/LibraryMapOpenRequest.kt)
- [`MapShellScreen.kt`](../../app/src/main/java/com/dmcdev/yama/MapShellScreen.kt)
- [`MapScreenLibraryOpenEffect.kt`](../../app/src/main/java/com/dmcdev/yama/map/screen/MapScreenLibraryOpenEffect.kt)
- [`MapScreenActivityLaunchers.kt`](../../app/src/main/java/com/dmcdev/yama/map/screen/MapScreenActivityLaunchers.kt)
- [`MapScreenSharedImport.kt`](../../app/src/main/java/com/dmcdev/yama/map/screen/MapScreenSharedImport.kt)
- [`CanvasPersistence.kt`](../../app/src/main/java/com/dmcdev/yama/draw/CanvasPersistence.kt)
- [`DrawingGeoJsonImporter.kt`](../../app/src/main/java/com/dmcdev/yama/draw/DrawingGeoJsonImporter.kt)
- [`DrawingGeoJsonExporter.kt`](../../app/src/main/java/com/dmcdev/yama/draw/DrawingGeoJsonExporter.kt)
- [`DrawingGpxExporter.kt`](../../app/src/main/java/com/dmcdev/yama/draw/DrawingGpxExporter.kt)
- [`RouteGpxRepository.kt`](../../app/src/main/java/com/dmcdev/yama/record/RouteGpxRepository.kt)
- [`ExternalFileOpenRequest.kt`](../../app/src/main/java/com/dmcdev/yama/files/ExternalFileOpenRequest.kt)
- [`ExternalFileOpenPolicy.kt`](../../app/src/main/java/com/dmcdev/yama/files/ExternalFileOpenPolicy.kt)
- [`AndroidManifest.xml`](../../app/src/main/AndroidManifest.xml)

## Storage split

Library is projection. Not own DB.

- saved canvases -> internal JSON records in DataStore
- saved recordings -> GPX files under `filesDir/routes/<sha256(userId)>`
- library groups and projects over both stores

## Library surface

Tabs:

- `Activities`
- `Plans`

Top bar:

- one `Import` action

Canvas row:

- tap -> open
- overflow -> export / info / delete

Recording row:

- tap -> open
- overflow -> track / export / info / delete

Import enabled only when:

- signed in
- not loading

## Grouping rules

Canvases come from:

- `loadAllCanvases(userId)`

Recordings come from:

- `listAllSavedRecordingsForUser(userId)`

Rules:

- group by logical region id
- groups sorted by region label
- items sorted newest first
- region label prefers online region tree name, then offline metadata fallback, then raw id

## Reopen from library

Not direct open.
Region-targeted handoff.

Flow:

1. build `PendingLibraryMapOpenRequest`
2. shell may open target region and navigate to map
3. map effect waits until target region active
4. then load canvas or recording

Important rules:

- canvas reopen is draft-gated when region switch risks unsaved work
- recording reopen is not draft-gated
- recording has separate `Track` path -> reopen + start tracking on display
- unresolved region -> toast + abort

## Library import

One combined picker.
Route by file kind.

Detection rules:

- `.gpx` -> Activities
- `.geojson` -> Plans
- generic `application/xml` or `application/json` count only if extension also matches
- unsupported -> `Unsupported file type. Import .gpx or .geojson.`

Import results:

### GeoJSON import

- save new canvas
- switch library to `Plans`
- refresh library
- do not auto-open map

### GPX import

- save new recording
- switch library to `Activities`
- refresh library
- do not auto-open map

## Library export

### Canvas export

- entire canvas only
- no selected-drawing export from library
- exports GeoJSON

### Recording export

- copy stored GPX backing file bytes
- do not reserialize route first
- suggested name prefers existing backing file name, else `${name}.gpx`

## External open from outside app

Manifest registers `ACTION_VIEW` for:

- GPX
- GeoJSON
- `content:` and `file:` schemes

Runtime rules:

1. only `ACTION_VIEW` accepted
2. unsupported type -> `Unsupported file type.`
3. dedupe same open within 1 second
4. shell gates request:
   - signed-in user required
   - root region tree must be loaded
   - explicit confirm dialog shown
5. after confirm, map activity launchers import through shared helpers

## External import outcomes

### GeoJSON external open

- save new canvas first
- if imported region differs, try region switch
- do not auto-open canvas itself
- routing failure does not undo saved import

### GPX external open

- save new recording first
- may show route now
- or queue online/offline region display until target region ready

## GeoJSON rules

- import requires `FeatureCollection`
- import requires `metadata.regionId`
- import always creates new saved canvas id
- imported `canvasId` / `drawingId` do not become persistence identity
- file display name is fallback canvas title

## GPX rules

- use embedded Yama region metadata if present
- else infer region from first and last valid track points inside same leaf region
- imported GPX is normalized before save
- rename/info edit rewrites underlying GPX file and may rename file itself

## Shared document I/O rules

`DocumentUriIo` rules:

- text import/export is UTF-8
- display name prefers `OpenableColumns.DISPLAY_NAME`
- recording export is raw file copy
- destination-open failure is explicit and surfaced

## Exact behaviors to match

- library is projection over canvases + recordings, not separate DB
- tabs stay Activities / Plans
- library import does not auto-open map
- reopen from library is region-targeted shell -> map handoff
- canvas reopen and recording reopen have different gating rules
- `Track` is separate from plain recording open
- file kind detection depends on extension, not MIME alone
- external open is deduped for 1 second
- external open requires sign-in + loaded region tree + confirm dialog
- GeoJSON import saves first, may switch region later, does not auto-open canvas
- GPX import saves first, may display now or defer region open
- library recording export copies saved GPX bytes
- GeoJSON import always creates new canvas id
- GPX import infers region from route endpoints when metadata missing
- info edit rewrites GPX file

## Tests to port

Port all Android library/file-interop tests.
Add more if missing.
Important groups:

- import routing / file-kind detection
- pending library map-open requests
- external open dedupe + gating
- GeoJSON import identity behavior
- GPX region inference behavior
- export-as-file-copy behavior
