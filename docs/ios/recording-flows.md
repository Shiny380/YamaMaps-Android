# Recording Flows

## Purpose

Step flows for recording port.
Read with [recording.md](./recording.md).
Code wins if doc and code fight.

## Main source files

- [`RouteRecordingRuntime.kt`](../../app/src/main/java/com/dmcdev/yama/record/RouteRecordingRuntime.kt)
- [`RouteRecordingSessionState.kt`](../../app/src/main/java/com/dmcdev/yama/record/RouteRecordingSessionState.kt)
- [`RouteRecorder.kt`](../../app/src/main/java/com/dmcdev/yama/record/RouteRecorder.kt)
- [`RouteRecordingCapturePolicy.kt`](../../app/src/main/java/com/dmcdev/yama/record/RouteRecordingCapturePolicy.kt)
- [`RouteRecordingForegroundService.kt`](../../app/src/main/java/com/dmcdev/yama/record/RouteRecordingForegroundService.kt)
- [`RouteRecordingServiceController.kt`](../../app/src/main/java/com/dmcdev/yama/record/RouteRecordingServiceController.kt)
- [`MapScreenRecordingSupport.kt`](../../app/src/main/java/com/dmcdev/yama/map/screen/MapScreenRecordingSupport.kt)
- [`MapScreenDialogEventBuilder.kt`](../../app/src/main/java/com/dmcdev/yama/map/screen/MapScreenDialogEventBuilder.kt)
- [`MapScreenActivityLaunchers.kt`](../../app/src/main/java/com/dmcdev/yama/map/screen/MapScreenActivityLaunchers.kt)
- [`MapRouteDisplayCoordinator.kt`](../../app/src/main/java/com/dmcdev/yama/map/screen/route/MapRouteDisplayCoordinator.kt)
- [`RouteGpxRepository.kt`](../../app/src/main/java/com/dmcdev/yama/record/RouteGpxRepository.kt)
- [`ExternalFileOpenPolicy.kt`](../../app/src/main/java/com/dmcdev/yama/files/ExternalFileOpenPolicy.kt)

## Flow 1: app exposes one global recording session

1. `RouteRecordingRuntime` owns singleton session
2. `MapViewModel` exposes same session
3. map screen collects session snapshot
4. all recording UI reads same global draft state

Rule: one app-process draft, not one per screen.

## Flow 2: user taps record on map

1. map action dock calls record entry callback
2. location controller evaluates entry guard using:
   - active region presence
   - existing draft presence
3. outcomes:
   - no active region -> block
   - existing draft -> enter record mode now
   - new draft -> do permission/location validation first

## Flow 3: new draft validates user location inside active region

1. if location permission missing -> request and stop
2. else resolve fresh usable current location
3. compare location to active region bounds
4. outcomes:
   - inside region -> enter record mode
   - outside region -> show outside-region notice
   - unavailable -> show unavailable notice

Rule: new recording is region-gated by real user location.

## Flow 4: enter record mode creates paused draft

1. `ensureDraft(resolveCurrentRecordingRegionMetadata())`
2. idle empty state becomes `PAUSED` draft
3. map activity mode becomes `RECORD`
4. UI shows recording overlay + palette

Rule: opening recording UI does not start capture yet.

## Flow 5: user taps start/resume

1. primary palette button decides `start` vs `resume`
2. choose `resume` when paused or recording had started before
3. both routes go through same permission pipeline

## Flow 6: notification permission gate

1. start/resume checks notification permission first
2. if missing:
   - store pending action token `start` or `resume`
   - request notification permission
   - stop
3. if granted later:
   - if location still missing, ask location
   - else continue pending action
4. if denied:
   - clear pending token
   - pause with `NOTIFICATION_PERMISSION_REQUIRED`
   - show toast

Rule: notification permission is real recording gate.

## Flow 7: location permission gate

1. if notification permission okay, check location permission
2. if missing:
   - store pending token
   - request location permission
   - stop
3. if granted later:
   - continue pending action
4. if denied:
   - clear pending token
   - pause with `PERMISSION_LOST`

Rule: pending intent survives across both permission prompts.

## Flow 8: continuation reaches recorder

1. read pending token
2. re-run `ensureDraft(resolveCurrentRecordingRegionMetadata())`
3. get singleton recorder
4. call `start()` or `resume()`
5. clear pending token

Rule: region metadata resolved again right before capture.

## Flow 9: recorder activation needs last-known location

1. increment activation token
2. verify permission still exists
3. request last-known location
4. reject stale callback races by activation token
5. re-check permission
6. if no location -> pause `LOCATION_UNAVAILABLE`
7. else mark session `RECORDING`
8. attach live updates

Rule: Android will not actively record without baseline location.

## Flow 10: foreground service starts

1. start/resume action launches foreground service
2. service checks notification permission again
3. if missing:
   - pause recorder/session
   - stop foreground
   - stop self
4. else:
   - enter foreground with notification
   - call recorder start/resume
5. service stays sticky

Rule: service does not trust UI permission check alone.

## Flow 11: live updates append filtered points

1. live location updates arrive
2. clear warning state on good callback
3. convert each location to `RecordedTrackPoint`
4. compare to previous point
5. run capture filter
6. append accepted points only
7. availability false -> warning only
8. callback/request failures -> pause with interruption reason

## Flow 12: live UI updates while recording

1. clock effect ticks every second while `RECORDING`
2. duration comes from elapsed realtime bookkeeping
3. stats derive from current points + current duration
4. map shows:
   - live route overlay
   - status indicator if recording ever started
   - warning/interruption text in palette

Rule: live stats come from in-memory draft, not file.

## Flow 13: user pauses recording

1. palette or notification sends pause
2. recorder increments activation token
3. recorder folds active elapsed time into accumulated duration
4. session becomes `PAUSED`
5. live location updates stop
6. draft points stay in memory
7. notification refreshes to paused state

Rule: pause preserves draft.

## Flow 14: interruption pauses but keeps draft recoverable

Examples:

- permission lost
- last-known location unavailable
- provider callback failed
- request failed
- notification permission denied

Steps:

1. pause session with interruption reason/message
2. stop updates if recorder involved
3. palette shows interruption text
4. notification text also reflects interruption
5. user may resume later

Rule: interruption != discard.

## Flow 15: app resume rechecks permission

1. map screen resumes
2. if draft not idle and location permission gone:
   - pause with `PERMISSION_LOST`
   - stop recording service

Rule: Android tears down background capture when permission disappears.

## Flow 16: close recording mode

1. user taps close
2. exit policy `CLOSE` says:
   - leave record UI
   - keep draft
   - keep background capture state
3. palette hides

Rule: close is not discard.

## Flow 17: discard recording

1. if points exist, show confirm dialog
2. if no points, discard now
3. confirm discard applies `DISCARD` exit
4. exit policy says:
   - stop capture
   - clear draft
   - leave record mode

Rule: discard is destructive path.

## Flow 18: open save dialog

1. user taps save
2. save only valid when draft paused and has points
3. dialog seeds default file name from:
   - timestamp
   - region slug
   - fallback `route`
4. dialog opens

Rule: Android expects pause before save.

## Flow 19: confirm save

1. trim requested file name
2. re-check save preconditions
3. require signed-in user id
4. snapshot route from current draft
5. save via repository
6. refresh saved recordings for active recording region
7. show success toast
8. apply `SAVE_SUCCESS` exit
9. exit stops capture, clears draft, leaves record mode

## Flow 20: repository writes user-scoped GPX file

1. build hashed user folder under `<filesDir>/routes`
2. sanitize file name
3. build GPX document from `RecordedRoute`
4. write file

Document includes:

- standard metadata name/time/bounds
- track name
- optional notes as track description
- points with lat/lon/time/elevation
- Yama route provenance extensions
- Yama point telemetry extensions when present

Rule: recording persistence is file-first.

## Flow 21: region-scoped saved recordings refresh

Triggers:

- save
- import
- delete
- region change

Steps:

1. list saved recordings for current recording region id
2. replace UI list
3. picker shows refreshed region-local list

Rule: map picker is region-scoped, not global.

## Flow 22: open recordings picker on map

1. user opens recordings picker
2. sheet title uses current recording-region label
3. sheet lists recordings only for current region id
4. actions available:
   - open
   - track
   - export
   - info
   - delete
   - import

## Flow 23: open saved recording from picker

1. start async load
2. capture stale-protection token + current region context
3. load GPX file
4. if context stale while loading -> abort
5. compute stats
6. decide:
   - show now
   - defer until other online/offline region opens
   - error
7. if defer, queue pending request and switch region first

Rule: saved-route open is async and region-aware.

## Flow 24: offline saved recording may switch sibling offline pack

1. opening route while offline checks whether route fits current offline bounds
2. if yes -> show now
3. else search sibling offline packs with:
   - different concrete offline pack id
   - same canonical source region id
   - bounds containing route start/end
4. if found -> queue pending offline-open request and switch pack
5. else -> show error

Rule: offline fallback stays inside same canonical source-region family.

## Flow 25: library open request goes through region handoff

1. library builds pending open request with target recording + region id
2. shell navigates back to map
3. map waits until active recording region id matches request region id
4. then opens saved route
5. consume request token

Rule: library reopen is shell -> region -> route flow.

## Flow 26: info editor lazy-loads stats

1. user opens info editor
2. if same route already displayed, reuse displayed stats/elevation
3. else start unloaded
4. on load:
   - go loading
   - load route from repo
   - compute stats/elevation
   - show loaded or failed state

Rule: avoid unnecessary GPX reload when same displayed route already present.

## Flow 27: rename/info update rewrites GPX file

1. user edits title/notes
2. repository sanitizes file name
3. repository rewrites:
   - file name
   - metadata name
   - all track names
   - track descriptions / notes
4. delete old file if renamed
5. refresh UI lists

Rule: info edit is file rewrite, not sidecar metadata patch.

## Flow 28: delete saved recording

1. validate user can mutate file path
2. delete file only
3. refresh affected list

Rule: GPX file is source of truth. No separate DB row.

## Flow 29: import GPX

1. read URI bytes
2. parse GPX
3. require valid route points
4. choose route name
5. use embedded region metadata if present
6. else infer region from current online region tree using route start/end points
7. if no region contains route -> error
8. normalize document into Yama form
9. save into current user folder
10. reload saved file
11. compute stats
12. decide whether to show now, defer region open, or error

Rule: metadata bounds do not drive inference. Start/end points do.

## Flow 30: export saved recording

1. user picks export from map picker or library
2. app gets destination URI
3. copy saved GPX file bytes to destination
4. show success/failure toast

Rule: export copies saved artifact. No fresh serialization.

## Flow 31: service restart recovery

1. service restarts with no explicit action
2. evaluate restart policy from session snapshot + notification permission
3. outcomes:
   - no draft or no permission -> stop self
   - paused draft -> foreground, stay paused
   - recording draft -> foreground, sync recorder with session
4. recorder reattaches location updates only if session status still `RECORDING`

Rule: recovery is status-sensitive.

## Port order

1. global session state machine
2. region-gated entry
3. permission continuation flow
4. capture controller + point filter
5. foreground/background service shell
6. close/discard/save semantics
7. GPX repository behavior
8. map picker + saved-route display
9. library reopen + info editor
10. import/export + deferred region switching
