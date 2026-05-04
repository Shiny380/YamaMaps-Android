# Open-With Support for `.gpx` and `.geojson`

## Summary
Goal: add Android system “Open with” support for `.gpx` and `.geojson`, reuse existing import logic, require confirmation before import, fail fast when logged out, queue when logged in but app not ready, then open map after success.

Hard rule:
- Use `caveman:caveman` skill for all work on this repo unless user says `stop caveman` or `normal mode`.

Chosen behavior:
- External file open always enters confirm flow first.
- Logged out: reject immediately, show sign-in-required message, drop request.
- Logged in but app/regions not ready: keep one pending request in memory, wait until ready.
- GPX success: do normal route import/open flow, show route, fit camera.
- GeoJSON success: import canvas, switch to target region from file metadata, open map there.
- If app already on map and GeoJSON imports into current region, keep current camera/view.
- If app already on map and GeoJSON imports into different region, switch to target region using normal region-open flow.

## Agent Breakdown
### ~~Agent 1: Android Intent + Activity~~
~~Owner:~~
- ~~`app/src/main/AndroidManifest.xml`~~
- ~~`app/src/main/java/com/example/mapapp/MainActivity.kt`~~

~~Tasks:~~
- ~~Add `VIEW` intent filters for `.gpx` and `.geojson`.~~
- ~~Cover `content` and `file` schemes.~~
- ~~Cover MIME variants already used by picker import:~~
  - ~~GPX: `application/gpx+xml`, `application/xml`, `text/xml`~~
  - ~~GeoJSON: `application/geo+json`, `application/json`~~
- ~~Add path/extension match for `.gpx` and `.geojson`.~~
- ~~Keep launcher intent filter unchanged.~~
- ~~Parse external `ACTION_VIEW` in `onCreate`.~~
- ~~Parse replacement intents in `onNewIntent`.~~
- ~~Normalize incoming intent into internal pending-open model.~~
- ~~Prevent duplicate processing of same intent/request token.~~
- ~~Pass pending request into shell layer; do not import inside activity.~~

~~Deliverables:~~
- ~~Manifest filters complete.~~
- ~~Activity intent parsing complete.~~
- ~~One internal request model defined and handed off.~~

### ~~Agent 2: App Shell Pending Request Flow~~
~~Owner:~~
- ~~`app/src/main/java/com/example/mapapp/MapShellScreen.kt`~~
- ~~small supporting internal model/helper file if needed~~

~~Tasks:~~
- ~~Accept pending external file request from activity.~~
- ~~Hold one in-memory pending request in shell state.~~
- ~~Add readiness gate:~~
  - ~~if `user == null` → reject, toast, clear~~
  - ~~if logged in but not ready → retain pending request~~
- ~~Define readiness precisely:~~
  - ~~GPX requires `uiState.rootNavRegion != null`~~
  - ~~GeoJSON requires logged-in state and region tree available before post-import navigation~~
- ~~Show confirmation UI once ready.~~
- ~~Confirmation UI must display:~~
  - ~~filename if known~~
  - ~~file type~~
  - ~~confirm action~~
  - ~~cancel action~~
- ~~Cancel must only clear pending request.~~
- ~~Confirm must dispatch to shared import handler.~~
- ~~After import success, navigate to map screen.~~
- ~~Ensure foreground `onNewIntent` while app already open still triggers confirm flow once.~~

~~Deliverables:~~
- ~~Pending-request state machine complete.~~
- ~~Confirm/cancel UX complete.~~
- ~~Logged-out fail-fast behavior complete.~~

### ~~Agent 3: Shared Import Logic~~
~~Owner:~~
- ~~`app/src/main/java/com/example/mapapp/MapScreenActivityLaunchers.kt`~~
- ~~new internal import helper file if needed~~

~~Tasks:~~
- ~~Extract current picker import bodies into reusable suspend/helper functions.~~
- ~~Keep picker launchers thin; they should only obtain `Uri`, then call shared helpers.~~
- ~~Shared GeoJSON import helper must:~~
  - ~~call `DrawingGeoJsonImporter.importFromUri`~~
  - ~~save canvas through `canvasRepository.saveCanvas`~~
  - ~~return enough result data for post-import navigation~~
  - ~~preserve current toast/error text behavior~~
- ~~Shared GPX import helper must:~~
  - ~~call `routeGpxRepository.importRouteFromUri`~~
  - ~~return enough result data for post-import navigation/open~~
  - ~~preserve current toast/error text behavior~~
- ~~Keep one source of truth for import error mapping.~~
- ~~Keep one source of truth for import success toast builders.~~

~~Deliverables:~~
- ~~Picker import and external open use same import code path.~~
- ~~No duplicated import body left in launcher callbacks.~~

### ~~Agent 4: Region Resolution + Navigation/Open Flow~~
~~Owner:~~
- ~~`app/src/main/java/com/example/mapapp/MapViewModel.kt`~~
- ~~`app/src/main/java/com/example/mapapp/MapScreen.kt`~~
- ~~`app/src/main/java/com/example/mapapp/MapScreenEffects.kt`~~
- ~~small helper file if needed~~

~~Tasks:~~
- ~~Add internal helper to open/select region by `regionId`.~~
- ~~Reuse existing region history / selected-region mechanisms; do not invent parallel navigation state.~~
- ~~Region resolution rules:~~
  - ~~prefer online region tree when region id exists there~~
  - ~~use existing offline route-open behavior where already supported~~
- ~~GPX success flow:~~
  - ~~navigate to map~~
  - ~~open target region from imported recording metadata~~
  - ~~refresh recordings for that region~~
  - ~~select imported recording~~
  - ~~make route visible~~
  - ~~trigger existing camera-fit/open behavior~~
- ~~GeoJSON success flow:~~
  - ~~navigate to map~~
  - ~~open target region from imported payload `regionId`~~
  - ~~refresh saved canvases for that region~~
  - ~~do not add new camera-fit behavior~~
  - ~~if same region already open, keep current camera~~
- ~~Failure cases:~~
  - ~~if target region cannot be resolved after import, show clear toast and do not crash~~
  - ~~if unsupported external type, show unsupported-file toast and clear request~~

~~Deliverables:~~
- ~~Region-open-by-id path complete.~~
- ~~GPX post-import open behavior matches existing manual/open route behavior.~~
- ~~GeoJSON region-switch behavior matches chosen product rule.~~

### ~~Agent 5: Tests~~
~~Owner:~~
- ~~`app/src/test/java/com/example/mapapp/...`~~

~~Tasks:~~
- ~~Add intent parsing tests:~~
  - ~~GPX by MIME~~
  - ~~GPX by extension fallback~~
  - ~~GeoJSON by MIME~~
  - ~~GeoJSON by extension fallback~~
  - ~~unsupported type rejected~~
- ~~Add pending-flow tests:~~
  - ~~logged out rejects immediately~~
  - ~~logged in but not ready queues~~
  - ~~ready state shows confirm~~
  - ~~cancel clears pending request~~
  - ~~duplicate request token ignored~~
- ~~Add shared import tests where feasible:~~
  - ~~GeoJSON external path preserves current importer/save behavior~~
  - ~~GPX external path preserves current repository import behavior~~
- ~~Add post-import behavior tests:~~
  - ~~GPX success requests map open + route open + camera fit~~
  - ~~GeoJSON success requests map open + target region switch~~
- ~~Add regression tests:~~
  - ~~picker-based GPX import still wired~~
  - ~~picker-based GeoJSON import still wired~~

~~Deliverables:~~
- ~~New tests cover parser, queueing, confirm flow, post-import navigation.~~
- ~~Existing import flows protected from regression.~~

## Extensive To-Do List
### Phase 0: Ground Truth
- Read `AGENTS.md` and obey `caveman:caveman` always.
- Inspect `AndroidManifest.xml` current activity filters.
- Inspect `MainActivity.kt` current startup flow.
- Inspect `MapShellScreen.kt` navigation entry and map navigation.
- Inspect `MapScreenActivityLaunchers.kt` current GPX/GeoJSON import callbacks.
- Inspect `DrawingGeoJsonImporter.kt` constraints, especially `metadata.regionId`.
- Inspect `RouteGpxRepository.kt` import result and fallback region behavior.
- Inspect `MapScreen.kt` saved-route open flow and camera-fit path.
- Inspect `MapViewModel.kt` existing region selection APIs and state.

### Phase 1: External Intent Contract
- ~~Define internal `ExternalFileOpenRequest` model.~~
- ~~Define enum for supported kinds: `GPX`, `GEOJSON`.~~
- ~~Define unique request token strategy.~~
- ~~Define parser from `Intent` to request model.~~
- ~~Define extension fallback when MIME unreliable.~~
- ~~Define unsupported/empty-intent handling.~~

### Phase 2: Android Manifest
- ~~Add `VIEW` intent filter for GPX.~~
- ~~Add `VIEW` intent filter for GeoJSON.~~
- ~~Add `DEFAULT` category.~~
- ~~Add `BROWSABLE` category.~~
- ~~Add `content` scheme.~~
- ~~Add `file` scheme.~~
- ~~Add MIME coverage for expected providers.~~
- ~~Add path matching for `.gpx`.~~
- ~~Add path matching for `.geojson`.~~
- ~~Verify launcher filter unchanged.~~

### Phase 3: Activity Intake
- ~~Handle initial launch intent in `onCreate`.~~
- ~~Handle fresh open-with while app alive in `onNewIntent`.~~
- ~~Call `setIntent(intent)` where needed so current intent stays accurate.~~
- ~~Convert intent to normalized request.~~
- ~~Drop duplicates.~~
- ~~Expose pending request into Compose shell state.~~
- ~~Ensure no import work occurs directly in activity.~~

### Phase 4: Pending Request State Machine
- ~~Add shell state for current pending external request.~~
- ~~Add shell state for confirm dialog visibility.~~
- ~~Add shell state for in-flight import if needed.~~
- ~~Logged-out branch:~~
  - ~~toast sign-in required~~
  - ~~clear request~~
- ~~Logged-in not-ready branch:~~
  - ~~retain request~~
  - ~~wait for readiness~~
- ~~Ready branch:~~
  - ~~show confirm UI~~
- ~~Cancel branch:~~
  - ~~clear request~~
- ~~Confirm branch:~~
  - ~~launch shared import~~
- ~~Post-success branch:~~
  - ~~navigate to map~~
- ~~Post-failure branch:~~
  - ~~show mapped error~~
  - ~~clear request~~

### Phase 5: Shared Import Refactor
- ~~Extract GeoJSON import body from launcher callback.~~
- ~~Extract GPX import body from launcher callback.~~
- ~~Define return type for shared import result.~~
- ~~Reuse existing repository/importer code only.~~
- ~~Reuse existing toasts/error mapping only.~~
- ~~Rewire picker launchers to call shared helpers.~~
- ~~Rewire external open flow to call same helpers.~~
- ~~Confirm no duplicated import code remains.~~

### Phase 6: Post-Import Navigation
- ~~Add helper to resolve/open region by region id.~~
- ~~GPX:~~
  - ~~import~~
  - ~~navigate to map~~
  - ~~open target region~~
  - ~~refresh recordings~~
  - ~~select imported route~~
  - ~~set visible~~
  - ~~fit camera~~
- ~~GeoJSON:~~
  - ~~import~~
  - ~~navigate to map~~
  - ~~if target region same as current map region and map already open, keep current view~~
  - ~~if target region differs, switch region using normal open flow~~
  - ~~refresh canvases~~
- ~~Handle unresolved target region safely.~~
- ~~Handle unsupported file safely.~~

### Phase 7: Tests
- ~~Add parser tests.~~
- ~~Add queueing/readiness tests.~~
- ~~Add logged-out rejection test.~~
- ~~Add confirm/cancel tests.~~
- ~~Add duplicate-intent suppression test.~~
- Add shared-import behavior tests.
- Add GPX post-import open-flow test.
- Add GeoJSON post-import region-switch test.
- Add picker regression tests.

### Phase 8: Manual Verification
- From Files app, open `.gpx` into MapApp while logged out.
- From Files app, open `.gpx` into MapApp while logged in and app cold-started.
- From Files app, open `.geojson` into MapApp while logged in and app cold-started.
- Trigger open-with while app already foregrounded.
- Verify confirm dialog appears once.
- Verify cancel does nothing.
- Verify GPX ends on map with route visible and camera fit.
- Verify GeoJSON ends on correct region.
- Verify current camera preserved for same-region GeoJSON when already on map.
- Verify bad file shows error, no crash.

## Public / Internal Interface Changes
- `MainActivity` gains external intent parsing in `onCreate` and `onNewIntent`.
- `MainScreen` gains pending external-open input/callback plumbing.
- New internal external-open request model.
- New shared import helper API used by both picker flow and external-open flow.
- New internal region-open-by-id helper.

## Assumptions / Defaults
- One pending external file only. No batch import in v1.
- Pending request stored in memory only. Process death drops it.
- Confirmation UI can be simple dialog/sheet in existing app style.
- Logged-out behavior intentionally rejects request immediately.
- GeoJSON import still requires file `metadata.regionId`.
- GPX route-open behavior must reuse current imported/saved route display path, not custom one.
