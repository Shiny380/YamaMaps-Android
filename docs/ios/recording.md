# Recording

## Purpose

Recording behavior for iOS port.
Code wins if doc and code fight.
Flow detail in [recording-flows.md](./recording-flows.md).

## Main source files

- [`RouteRecordingRuntime.kt`](../../app/src/main/java/com/dmcdev/yama/record/RouteRecordingRuntime.kt)
- [`RouteRecordingSessionState.kt`](../../app/src/main/java/com/dmcdev/yama/record/RouteRecordingSessionState.kt)
- [`RouteRecorder.kt`](../../app/src/main/java/com/dmcdev/yama/record/RouteRecorder.kt)
- [`RouteRecordingCapturePolicy.kt`](../../app/src/main/java/com/dmcdev/yama/record/RouteRecordingCapturePolicy.kt)
- [`RouteRecordingForegroundService.kt`](../../app/src/main/java/com/dmcdev/yama/record/RouteRecordingForegroundService.kt)
- [`RouteRecordingServiceController.kt`](../../app/src/main/java/com/dmcdev/yama/record/RouteRecordingServiceController.kt)
- [`RouteRecordingServicePolicy.kt`](../../app/src/main/java/com/dmcdev/yama/record/RouteRecordingServicePolicy.kt)
- [`RouteGpxRepository.kt`](../../app/src/main/java/com/dmcdev/yama/record/RouteGpxRepository.kt)
- [`MapScreenRecordingSupport.kt`](../../app/src/main/java/com/dmcdev/yama/map/screen/MapScreenRecordingSupport.kt)
- [`MapScreenDialogEventBuilder.kt`](../../app/src/main/java/com/dmcdev/yama/map/screen/MapScreenDialogEventBuilder.kt)
- [`MapScreenContent.kt`](../../app/src/main/java/com/dmcdev/yama/map/screen/MapScreenContent.kt)
- [`MapScreenEffects.kt`](../../app/src/main/java/com/dmcdev/yama/map/screen/MapScreenEffects.kt)
- [`MapRouteDisplayCoordinator.kt`](../../app/src/main/java/com/dmcdev/yama/map/screen/route/MapRouteDisplayCoordinator.kt)
- [`RouteStats.kt`](../../app/src/main/java/com/dmcdev/yama/record/RouteStats.kt)
- [`RecordedRouteDerivedData.kt`](../../app/src/main/java/com/dmcdev/yama/record/RecordedRouteDerivedData.kt)
- [`RecordedRouteElevationProfiles.kt`](../../app/src/main/java/com/dmcdev/yama/record/RecordedRouteElevationProfiles.kt)

## What recording is

Not just location stream.
Whole subsystem.

It includes:

- one global draft session
- live capture engine
- foreground/background service shell
- map-scene recording UI
- GPX save/load/import/export
- saved-route picker/display
- library reopen flows
- stats/elevation/info editor

## Platform facts

Android recording uses:

- coarse/fine location
- foreground service
- foreground service location
- post notifications
- `RouteRecordingForegroundService`

Android GPX stack uses:

- `io.jenetics:jpx`
- `woodstox`

iOS can use different GPX lib. Behavior must match.

## Core ownership

`RouteRecordingRuntime` owns:

- global singleton `session`
- singleton `recorder(context)`

Important rules:

- draft is app-process global
- map screen does not own recorder lifetime
- `MapViewModel` exposes shared global session, not its own copy

## Session model

Main status:

- `IDLE`
- `RECORDING`
- `PAUSED`

Snapshot keeps:

- status
- points
- accumulated recorded millis
- active start elapsed realtime
- `hasStartedRecording`
- region metadata
- warning message
- interruption reason/message

Derived flags:

- `hasDraft`
- `canSave`
- `shouldConfirmCancel`

Interruption reasons include:

- `PERMISSION_LOST`
- `NOTIFICATION_PERMISSION_REQUIRED`
- `LOCATION_UNAVAILABLE`
- `PROVIDER_INTERRUPTED`
- `PROVIDER_CALLBACK_FAILED`
- `LOCATION_REQUEST_FAILED`

## Session rules

### `ensureDraft(regionMetadata)`

- idle + empty -> create `PAUSED` draft
- existing draft with null metadata -> backfill metadata
- metadata alone does not create phantom draft in idle state

### `start(now)` / `resume(now)`

- set status `RECORDING`
- set active timer
- set `hasStartedRecording = true`
- clear warning/interruption

### `pause(...)`

- if recording, fold active elapsed time into accumulated duration
- switch to `PAUSED`
- keep points, metadata, started flag
- may store interruption reason/message

### `clearDraft()`

- full reset

### `appendPoint(point)`

- only while `RECORDING`

Important rule:

- entering record mode creates paused draft first
- active capture starts later

## Region metadata

`RecordingRegionMetadata` keeps:

- `regionId`
- `regionName`
- `regionSlug`
- `source`
- `mapOpenKey`
- `bounds`

Important rules:

- online recording uses online region id
- offline recording prefers canonical offline `sourceRegionId`, not specific pack id
- metadata keeps both canonical region id and concrete map-open key
- bounds are active region bounds snapshot, not route-derived bounds

## Entry guard rules

New recording not allowed everywhere.

Entry guard returns:

- no active region
- allow existing draft
- require fresh location check

Rules:

- no active region -> block
- existing draft -> allow entry without fresh location validation
- new draft -> need fresh location inside active region

Important rule:

- brand-new recording needs user physically inside active region

## Permission pipeline

Two separate gates:

1. notification permission
2. location permission

Pending action token stored as:

- `start`
- `resume`

Flow rules:

- if notification permission missing, store pending token and ask
- if location permission missing, store pending token and ask
- pending action survives across both prompts
- denied notification -> pause with `NOTIFICATION_PERMISSION_REQUIRED`
- denied location -> pause with `PERMISSION_LOST`
- real recorder start/resume happens only after continuation step

## Capture engine

Recorder start/resume does:

1. increment activation token
2. verify permission
3. fetch last-known location
4. reject stale activation callback races
5. if no last-known location -> pause `LOCATION_UNAVAILABLE`
6. else mark session `RECORDING`
7. attach live location updates

Important rule:

- Android refuses active recording start without immediate current location baseline

## Point filter rules

Reject point if:

- lat/lon non-finite
- timestamp `<= 0`
- older than `now - 15s`
- horizontal accuracy missing/non-finite/> `50m`
- timestamp not newer than previous point
- and both:
  - distance from previous `< 3m`
  - time delta `< 1000ms`

Else keep point.

Important rules:

- not every callback becomes point
- stale/inaccurate/duplicate-ish points dropped
- near-duplicate rule is conjunctive

## Warning vs interruption

Keep this split.

- location availability false -> warning only
- harder failures -> pause + interruption reason

Interruption keeps draft recoverable.

## Foreground service

Service actions:

- `ACTION_START`
- `ACTION_RESUME`
- `ACTION_PAUSE`
- `ACTION_STOP`

Restart policy:

- no draft -> stop self
- no notification permission -> stop self
- recording draft -> foreground + sync active capture
- paused draft -> foreground but stay paused

Notification rules:

- ongoing low-importance channel
- tap opens `MainActivity`
- action button toggles pause vs start/resume
- content text depends on status + warning/interruption state

Important rule:

- service also checks notification permission itself
- if not allowed, fail safe into paused draft and stop foreground

## Map-scene UI

Map scene renders:

- live draft route overlay in record mode
- recording status indicator once recording ever started
- `RecordingPalette`
- saved-route palette for displayed saved route

Palette shows:

- idle/active/paused title
- live stats
- warning/interruption text
- primary start/resume/pause
- save
- discard
- close

Live duration uses elapsed-realtime bookkeeping, not point timestamps.

## Close vs discard vs save

Very important.

### Close

- leave record mode UI
- do not stop background capture
- do not clear draft

### Discard

- stop capture
- clear draft
- leave record mode

### Save success

- persist file first
- then stop capture
- clear draft
- leave record mode

Cancel confirm rule:

- confirm only when points exist

## Save rules

Save preconditions:

- file name nonblank
- status `PAUSED`
- points not empty
- signed-in user id exists

Important rule:

- Android requires pause before save

Default file name:

- UTC timestamp
- `_`
- current region slug
- fallback `route`

Save flow:

1. trim/sanitize file name
2. snapshot route from in-memory draft
3. save via repository
4. refresh saved recordings for active recording region
5. show success toast
6. apply save-success exit

## Storage rules

Routes root:

- `<filesDir>/routes`

User folder:

- `<filesDir>/routes/<sha256(userId)>`

Important rules:

- user folders use hashed id, not plaintext id
- region-scoped listing reads legacy shared root + current user folder
- library-wide user listing reads user folder only
- delete/rename/update allowed only for writable user path or legacy shared root

## GPX save contract

Android writes:

- standard GPX metadata name/time/bounds
- standard track name
- optional track description for notes
- track points with lat/lon/time/elevation
- Yama route extensions for region provenance
- Yama point extensions for telemetry when present

Route-level Yama extension data includes:

- region id
- region name
- region slug
- region source
- map open key

Point telemetry may include:

- speed
- bearing
- horizontal accuracy
- vertical accuracy

Important rules:

- bounds go in standard GPX metadata bounds
- Android avoids old obsolete custom extensions on rewrite

## GPX load/list/update/delete

### List by region

- blank region id -> empty
- reads legacy root + current user folder
- keep only valid GPX with recording metadata
- filter by `regionMetadata.regionId`
- dedupe by recording id
- sort newest first

### Library-wide user list

- current user folder only
- sort newest first

### Load route

Name preference:

1. first track name
2. metadata name
3. saved recording name

Exported-at preference:

1. metadata time
2. first valid point time
3. file timestamp

Duration:

- derived from point timestamps
- not trusted from stored duration field

Notes:

- first track description

Region metadata:

- parsed route metadata if present
- else saved recording metadata fallback

### Update info

Editing info rewrites GPX file in place.
It updates:

- file name
- metadata name
- all track names
- track descriptions / notes

May delete old file path after rename.

### Delete

- file delete only
- no separate DB row

## Import rules

Import pipeline:

1. read URI bytes
2. parse GPX
3. extract points
4. require at least one valid point
5. choose route name
6. resolve region metadata
7. normalize document into Yama form
8. save into current user folder
9. reload saved file
10. compute stats and maybe refresh region list

Region metadata precedence:

1. use embedded route region metadata if nonblank region id exists
2. else infer online leaf region from current available-regions tree using route start + end points
3. else fail

Important rules:

- inference uses route start/end points only
- metadata bounds ignored for inference
- inferred source becomes `import_inferred_online_region`
- imported GPX is rewritten into Yama-normalized form, not stored verbatim
- notes prefer first track description, not metadata description

## Export rules

Export does not reserialize route.
It copies saved `.gpx` file bytes to destination URI.

This applies from:

- map picker
- library

## Saved-route display

Map picker is region-scoped.
Not global library.

Opening saved route may:

- show now
- defer until another online region opens
- defer until sibling offline pack opens
- fail

Offline saved-route fallback rules:

- if route fits current offline bounds, keep current pack
- else search sibling offline packs
- sibling must share same canonical source region id
- sibling must contain route start/end bounds
- else error

Tracked saved route can become active tracked line target.

## Library integration

Library groups recordings by `regionMetadata.regionId`.
Labels come from:

1. current online region names
2. offline metadata fallback labels
3. raw id

Library open is region-targeted shell -> map handoff.
Not just file open.

Info editor on map and library shares same rewrite helpers.

## Derived stats and elevation

Derived route data gives:

- start time from first valid point time
- duration from min/max valid timestamps
- bounds from point coords

Duration may be null when:

- fewer than 2 valid timestamps
- negative
- zero and zero-duration not allowed

Stats derive:

- total distance
- ascent/descent
- average pace when duration and distance valid

Elevation profile:

- needs at least 2 valid elevation samples
- keeps cumulative distance across gaps
- uses shared downsampling

Info footer can reuse already displayed route stats instead of reloading.

## Exact behaviors to match

- one global draft session
- entering record mode creates paused draft first
- new draft requires active region + fresh inside-region location
- existing draft can re-enter without fresh location guard
- notification permission and location permission are separate gates
- pending start/resume survives across permission prompts
- start/resume requires last-known location baseline
- keep warning vs interruption split
- close keeps draft
- discard clears draft
- save clears draft only after successful persistence
- save allowed only when paused with points
- recordings are user-scoped in hashed folder
- region list still sees legacy shared root too
- GPX export copies saved file bytes
- import infers region from route start/end, not metadata bounds
- offline saved-route fallback stays inside same canonical source-region family
- library/map reopen stays region-aware

## Tests to port

Port all Android recording tests.
Add more if missing.
Important groups:

- session state machine
- entry guard and permission continuation
- capture filter and recorder interruption behavior
- service restart behavior
- GPX save/load/import/update/delete
- saved-route offline fallback
- info editor reuse/load behavior
