# Agent Breakdown

Use this to split work.
Small tasks. One agent per checkbox.

## Read first always

- [overview.md](./overview.md)
- [guidelines.md](./guidelines.md)

## Build order

1. Auth
2. Networking
3. Map core shell
4. Layer/style behavior
5. Location and map chrome
6. Offline regions
7. Recording
8. Library and file interop
9. Settings and onboarding
10. Canvases later

## Which doc to use when

- app direction -> [overview.md](./overview.md)
- strict port rules -> [guidelines.md](./guidelines.md)
- auth/session/login -> [auth.md](./auth.md)
- HTTP/client/cache/server URL -> [networking.md](./networking.md)
- map scene/runtime/open/camera -> [map-core.md](./map-core.md) + [map-core-flows.md](./map-core-flows.md)
- styles/layers/legends/logo -> [layer-settings-and-style-policy.md](./layer-settings-and-style-policy.md)
- location/follow/dock/bearing box -> [location-and-map-chrome.md](./location-and-map-chrome.md)
- offline packs/open/progress -> [offline-regions.md](./offline-regions.md) + [offline-regions-flows.md](./offline-regions-flows.md)
- recording/save/import/export -> [recording.md](./recording.md) + [recording-flows.md](./recording-flows.md)
- library/import/export/external open -> [library-file-interop.md](./library-file-interop.md)
- settings/intro/prefs -> [settings-and-onboarding.md](./settings-and-onboarding.md)

## Domain split rule

Break big feature into small domain tasks:

- **Model/State** -> data models, state machines, stores
- **Service/API** -> backend, SDK, platform client, parser
- **Coordinator/Effects** -> glue, lifecycle, routing, async flow
- **UI/View** -> screens, sheets, dialogs, chrome
- **Persistence** -> disk, prefs, secure store, metadata
- **Integration** -> feature-to-feature handoff
- **Tests** -> port tests, add missing ones

## Simple workflow

For each agent:

1. read [overview.md](./overview.md)
2. keep [guidelines.md](./guidelines.md) open
3. read the feature deep-dive doc
4. if feature has `-flows` doc, read that too while implementing
5. use Android source as final truth
6. port tests for the area touched

## 1. Auth

Docs:
- [auth.md](./auth.md)

Recommended: **12 agents**

### Model/State
- [ ] **AUTH-M1** Auth state model: signed-out, signing-in, signed-in, logging-out, error
- [ ] **AUTH-M2** User model + session token model

### Persistence
- [ ] **AUTH-P1** Secure token store: access token, refresh token, clear flow
- [ ] **AUTH-P2** Cached user store: load/save/clear, separate from token store

### Service/API
- [ ] **AUTH-S1** Google local sign-in flow: client id, nonce, cancel/error mapping
- [ ] **AUTH-S2** Google backend exchange: `/v0/auth/signinup`, payload shape, response parse
- [ ] **AUTH-S3** Email OTP start flow: request code, challenge parse fallback keys
- [ ] **AUTH-S4** Email OTP verify flow: payload with `otp` + `code` + `userInputCode`, response parse
- [ ] **AUTH-S5** Logout API + best-effort Google cleanup

### Coordinator/Effects
- [ ] **AUTH-C1** App startup auth gate: cached user -> app, no user -> login
- [ ] **AUTH-C2** Unauthorized/session-expired handling path into app shell logout

### UI/View
- [ ] **AUTH-U1** Login UI state and flows: Google, email, OTP, debug skip-login if kept

### Tests
- [ ] **AUTH-T1** Auth parity tests

## 2. Networking

Docs:
- [networking.md](./networking.md)
- [auth.md](./auth.md)

Recommended: **13 agents**

### Model/State
- [ ] **NET-M1** Server environment model + mutable runtime override state
- [ ] **NET-M2** Connection issue state model

### Service/API
- [ ] **NET-S1** Base URL validation + normalization rules
- [ ] **NET-S2** Endpoint builder for auth, regions, styles, filtered styles, feedback
- [ ] **NET-S3** Shared authenticated client shell
- [ ] **NET-S4** Auth header injection + token update from normal responses
- [ ] **NET-S5** Single-flight refresh flow + retry rules
- [ ] **NET-S6** Connection issue monitor + tracked-host rules
- [ ] **NET-S7** Base styles fetch + parse
- [ ] **NET-S8** Available regions fetch + parse
- [ ] **NET-S9** Feedback API

### Persistence
- [ ] **NET-P1** Base styles cache + hash skip-write
- [ ] **NET-P2** Available regions cache + changed-payload handling

### Tests
- [ ] **NET-T1** Networking parity tests

## 3. Map core shell

Docs:
- [map-core.md](./map-core.md)
- [map-core-flows.md](./map-core-flows.md)

Recommended: **18 agents**

### Model/State
- [ ] **MAP-M1** Selected target model: online vs offline
- [ ] **MAP-M2** Durable map session store: selected targets, last-open key, saved cameras
- [ ] **MAP-M3** Runtime scene state shell: mode, style buckets, map refs, camera refs
- [ ] **MAP-M4** Transient map scene UI state shell
- [ ] **MAP-M5** Map-open key policy + same-map vs different-map restore behavior

### Coordinator/Effects
- [ ] **MAP-C1** App-shell selected target -> map scene handoff
- [ ] **MAP-C2** Online region open effect
- [ ] **MAP-C3** Offline region open effect shell hook only
- [ ] **MAP-C4** Camera listener bridge: move, idle, gesture-start
- [ ] **MAP-C5** Per-map camera save/restore rules
- [ ] **MAP-C6** Route-display runtime shell hook points
- [ ] **MAP-C7** File/library open hook points into map scene

### UI/View
- [ ] **MAP-U1** Map render surface embedding in SwiftUI
- [ ] **MAP-U2** Base map scene container view shell
- [ ] **MAP-U3** Overlay stack order shell

### Integration
- [ ] **MAP-I1** Shared map networking hook into map resource loading
- [ ] **MAP-I2** Map scene seam for offline region definition injection
- [ ] **MAP-I3** Map scene seam for recording/drawing/runtime children

### Tests
- [ ] **MAP-T1** Map-core parity tests

## 4. Layer/style behavior

Docs:
- [layer-settings-and-style-policy.md](./layer-settings-and-style-policy.md)
- [map-core.md](./map-core.md)

Recommended: **15 agents**

### Model/State
- [ ] **STYLE-M1** Base-style model + backend styles list parse
- [ ] **STYLE-M2** Online style selection priority rules
- [ ] **STYLE-M3** Offline style selection rules, including metadata `style_id`
- [ ] **STYLE-M4** Requested-style vs loaded-style bucket state machine
- [ ] **STYLE-M5** Layer group override model + allow-layering state

### Service/API
- [ ] **STYLE-S1** Style-loaded callback + stale callback guard
- [ ] **STYLE-S2** Parse custom `layer-groups` contract from style JSON
- [ ] **STYLE-S3** Parse source metadata, legends, providers, raster-dem retention
- [ ] **STYLE-S4** Live layer apply by concrete layer id

### Persistence
- [ ] **STYLE-P1** Override persistence by map-open key + style
- [ ] **STYLE-P2** Preferred online style persistence by region

### UI/View
- [ ] **STYLE-U1** Layer sheet shell UI
- [ ] **STYLE-U2** Expand/collapse + opacity slider UI
- [ ] **STYLE-U3** Legends + logo visibility UI

### Tests
- [ ] **STYLE-T1** Style/layer parity tests

## 5. Location and map chrome

Docs:
- [location-and-map-chrome.md](./location-and-map-chrome.md)
- [map-core.md](./map-core.md)

Recommended: **16 agents**

### Model/State
- [ ] **LOC-M1** Current location model + permission state
- [ ] **LOC-M2** Passive health + restart-token state
- [ ] **LOC-M3** Follow-mode state model
- [ ] **LOC-M4** Bearing-box state model

### Service/API
- [ ] **LOC-S1** Fresh-fix validation rules (`<=100m`, `<=15s`, etc.)
- [ ] **LOC-S2** Passive location feed + restart-token behavior
- [ ] **LOC-S3** Location button decision tree
- [ ] **LOC-S4** Follow-mode cycle `NONE -> TRACKING -> TRACKING_COMPASS -> NONE`
- [ ] **LOC-S5** Tracking reset rules: gesture, drift, outside-region, failure, permission loss
- [ ] **LOC-S6** Bearing-box data providers: compass, camera target, DEM, user location

### UI/View
- [ ] **LOC-U1** Center crosshair + chrome placement rules
- [ ] **LOC-U2** Bearing box collapsed/expanded UI + copy actions
- [ ] **LOC-U3** Action dock expanded panel UI
- [ ] **LOC-U4** Collapsed utility button row, exact order
- [ ] **LOC-U5** Overlay visibility toggle + recording/freehand chips + line-tracking chrome hooks

### Integration
- [ ] **LOC-I1** Dock-side preference propagation into map scene

### Tests
- [ ] **LOC-T1** Location/chrome parity tests

## 6. Offline regions

Docs:
- [offline-regions.md](./offline-regions.md)
- [offline-regions-flows.md](./offline-regions-flows.md)
- [layer-settings-and-style-policy.md](./layer-settings-and-style-policy.md)

Recommended: **19 agents**

### Model/State
- [ ] **OFF-M1** Available-regions provider/tree models needed for offline create
- [ ] **OFF-M2** Offline region item model + visible/hidden split model
- [ ] **OFF-M3** Rectangle selection model + axis-aligned geometry rules
- [ ] **OFF-M4** Tile-count estimation model + max-tile limit guard

### Persistence
- [ ] **OFF-P1** Existing pack bootstrap + metadata parse + visible/hidden split
- [ ] **OFF-P2** Auto-resume existing downloads on startup
- [ ] **OFF-P3** Hidden default pack metadata contract
- [ ] **OFF-P4** Visible user pack metadata contract

### Service/API
- [ ] **OFF-S1** Offline region list repository shell
- [ ] **OFF-S2** Gesture arbitration: one-finger select, two-finger hand-back to map
- [ ] **OFF-S3** Default selected offline sources from current visible layers
- [ ] **OFF-S4** Hidden default pack creation rules
- [ ] **OFF-S5** Visible user pack creation + filtered style URL
- [ ] **OFF-S6** Progress observer + percent display rules
- [ ] **OFF-S7** Rename flow
- [ ] **OFF-S8** Delete flow + hidden-default cascade delete

### UI/View
- [ ] **OFF-U1** Save dialog UI: label, zoom, source selection, limit state
- [ ] **OFF-U2** Offline region list UI shell

### Tests
- [ ] **OFF-T1** Offline-region parity tests

## 7. Recording

Docs:
- [recording.md](./recording.md)
- [recording-flows.md](./recording-flows.md)
- [location-and-map-chrome.md](./location-and-map-chrome.md)

Recommended: **20 agents**

### Model/State
- [ ] **REC-M1** Global recording session store singleton
- [ ] **REC-M2** Session state machine: idle/paused/recording, warnings, interruptions
- [ ] **REC-M3** Recording region metadata resolver from map state
- [ ] **REC-M4** Saved recording model + display payload model

### Service/API
- [ ] **REC-S1** Entry guard: active region + fresh in-region fix for new drafts
- [ ] **REC-S2** Pending action pipeline: notification permission + location permission
- [ ] **REC-S3** Recorder activation + last-known-location requirement
- [ ] **REC-S4** Live point capture filter rules
- [ ] **REC-S5** Recorder pause/resume/stop wiring + interruption handling
- [ ] **REC-S6** Background service / foreground notification shell
- [ ] **REC-S7** GPX repository save
- [ ] **REC-S8** GPX repository load/list/delete/update-info
- [ ] **REC-S9** GPX import behavior + normalization rules
- [ ] **REC-S10** GPX export behavior
- [ ] **REC-S11** Saved-route display decisions + offline sibling fallback

### UI/View
- [ ] **REC-U1** Recording palette UI + close/discard/save semantics
- [ ] **REC-U2** Recording picker sheet UI
- [ ] **REC-U3** Recording info editor UI and lazy stats footer

### Integration
- [ ] **REC-I1** Live recording overlay + map integration
- [ ] **REC-I2** Library/map reopen handoff for saved recordings

### Tests
- [ ] **REC-T1** Recording parity tests

## 8. Library and file interop

Docs:
- [library-file-interop.md](./library-file-interop.md)
- [recording.md](./recording.md)
- [offline-regions.md](./offline-regions.md)

Recommended: **15 agents**

### Model/State
- [ ] **LIB-M1** Library grouping projection over canvases + recordings stores
- [ ] **LIB-M2** Region label resolution for library groups
- [ ] **LIB-M3** Pending library map-open request model
- [ ] **LIB-M4** External file-open request model + dedupe state

### Service/API
- [ ] **LIB-S1** Library import routing by extension/kind
- [ ] **LIB-S2** External file-open gating, dedupe, confirm flow
- [ ] **LIB-S3** Canvas export flow: GeoJSON
- [ ] **LIB-S4** Recording export flow: GPX file copy
- [ ] **LIB-S5** GeoJSON external import behavior
- [ ] **LIB-S6** GPX external import behavior

### UI/View
- [ ] **LIB-U1** Library tab shell: Activities / Plans
- [ ] **LIB-U2** Library list UI shell
- [ ] **LIB-U3** Import/export dialog + picker handoff UI

### Integration
- [ ] **LIB-I1** Canvas reopen handoff rules
- [ ] **LIB-I2** Recording reopen + track-on-open handoff rules

### Tests
- [ ] **LIB-T1** Library/file-interop parity tests

## 9. Settings and onboarding

Docs:
- [settings-and-onboarding.md](./settings-and-onboarding.md)
- [auth.md](./auth.md)

Recommended: **13 agents**

### Model/State
- [ ] **SET-M1** Settings screen state shell
- [ ] **SET-M2** Intro seen-state store: per-user, per-device
- [ ] **SET-M3** Debug server override runtime state

### Persistence
- [ ] **SET-P1** Dock-side preference persistence
- [ ] **SET-P2** Active-color preset persistence
- [ ] **SET-P3** Intro completion and reset persistence

### UI/View
- [ ] **SET-U1** Settings tab shell and one-screen layout
- [ ] **SET-U2** Dock-side preference UI
- [ ] **SET-U3** Active-color preset UI
- [ ] **SET-U4** Intro dialog UI: 8 pages, hard modal, gated rendering
- [ ] **SET-U5** Feedback dialog UI + validation states

### Service/API
- [ ] **SET-S1** Feedback submit flow
- [ ] **SET-S2** Logout entry + debug server override behavior

### Tests
- [ ] **SET-T1** Settings/onboarding parity tests

## 10. Canvases later

Docs:
- canvas docs later

Recommended now: **do not assign yet**

Wait until canvas docs done.
Then split same way:
- model/state
- service/tool logic
- coordinator/effects
- UI/views
- import/export
- library reopen
- stats
- tests
