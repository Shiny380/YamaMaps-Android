# GeoJSON Private Doc Sync Plan

## Purpose

Branch catch-up plan for iOS.
This covers private GeoJSON doc sync, local plan cloud state, library sync UI, and conflict handling.
API endpoint detail lives in `docs/client-geojson-api.md`.
Android source code wins if doc and code disagree.

## Main source files

- `app/src/main/java/com/dmcdev/yama/draw/CanvasCloudModels.kt`
- `app/src/main/java/com/dmcdev/yama/draw/CanvasPersistence.kt`
- `app/src/main/java/com/dmcdev/yama/draw/DrawingCanvasSessionState.kt`
- `app/src/main/java/com/dmcdev/yama/draw/cloud/GeoJsonCloudApi.kt`
- `app/src/main/java/com/dmcdev/yama/draw/cloud/GeoJsonCloudModels.kt`
- `app/src/main/java/com/dmcdev/yama/draw/cloud/GeoJsonSyncCoordinator.kt`
- `app/src/main/java/com/dmcdev/yama/library/LibraryViewModel.kt`
- `app/src/main/java/com/dmcdev/yama/library/LibraryModels.kt`
- `app/src/main/java/com/dmcdev/yama/library/LibraryCanvasSyncUi.kt`
- `app/src/main/java/com/dmcdev/yama/library/LibraryCanvasSyncMessages.kt`
- `app/src/main/java/com/dmcdev/yama/library/LibraryRoute.kt`
- `app/src/main/java/com/dmcdev/yama/MapShellScreen.kt`
- `app/src/main/java/com/dmcdev/yama/utils/Server.kt`

Key tests:

- `app/src/test/java/com/dmcdev/yama/draw/CanvasPersistenceTest.kt`
- `app/src/test/java/com/dmcdev/yama/draw/DrawingCanvasSessionStateTest.kt`
- `app/src/test/java/com/dmcdev/yama/draw/cloud/GeoJsonCloudModelsTest.kt`
- `app/src/test/java/com/dmcdev/yama/draw/cloud/GeoJsonSyncCoordinatorTest.kt`
- `app/src/test/java/com/dmcdev/yama/library/LibraryModelsTest.kt`
- `app/src/test/java/com/dmcdev/yama/utils/ServerGeoJsonRoutesTest.kt`

## What changed on Android

- saved plans now carry cloud sync state and publish state
- private GeoJSON docs can be created, updated, restored, downloaded, and deleted
- library load now reconciles local plans against server private doc list
- missing remote docs can auto-download into local library
- local edits mark plan dirty and schedule sync
- sync errors map to explicit user-facing error codes
- conflict and out-of-date states are first-class statuses
- library plan info now shows sync badge, detail message, retry, disable sync, and conflict actions

## Data model to add on iOS

Add cloud state on saved plan:

- sync enabled flag
- cloud document id
- cloud version
- cloud size bytes
- dirty flag
- sync status
- sync error code + message
- last sync attempt/success timestamps
- delete state
- restorable cloud document id
- deleted timestamp

Mirror Android status enums:

- `LOCAL_ONLY`
- `CLEAN`
- `DIRTY`
- `SYNCING`
- `ERROR`
- `OUT_OF_DATE`
- `CONFLICT`

Mirror delete states:

- `NONE`
- `SOFT_DELETED_PUBLISHED`
- `REMOTE_MISSING`

## iOS plan

1. Extend local saved-plan persistence.
   - add cloud state fields
   - keep publish state fields on same model for later publish/community features
2. Build private GeoJSON cloud client.
   - use shared protected HTTP stack
   - use `docs/client-geojson-api.md` for endpoint contracts
   - keep URL builder behavior aligned with `Server.kt`
3. Port reconcile flow from `GeoJsonSyncCoordinator`.
   - list remote private docs
   - match by `cloudDocumentId`
   - mark clean, dirty, out-of-date, conflict, or remote-missing
   - auto-download remote docs missing locally
4. Port local-save sync behavior.
   - saving existing local plan marks dirty
   - enabling sync on local-only plan creates first remote private doc
   - successful sync updates version/id/size/timestamps
5. Port GeoJSON import/export bridge.
   - upload uses exported GeoJSON from local plan
   - download uses imported GeoJSON into local plan model
6. Port conflict actions exactly.
   - sync local
   - copy and sync
   - overwrite local
   - overwrite cloud
7. Port disable-sync and delete semantics.
   - local copy stays
   - private cloud copy removed or restorable depending on publish state
8. Port library UI state.
   - sync badge per plan
   - detail message per status
   - retry action
   - disable sync action
   - conflict prompt actions
9. Wire repository change notifications back into library reload.

## Exact parity to keep

- library is still local-first, then reconcile against cloud
- remote private docs missing locally can download automatically
- local unsynced plans can stay local-only
- `OUT_OF_DATE` and `CONFLICT` stay separate states
- conflict resolution can duplicate local copy before syncing cloud version
- published plans can keep restorable private linkage after sync disable/delete path
- sync UI text and actions come from plan cloud state, not ad hoc request results

## iOS notes

- do not repeat endpoint detail here; use `docs/client-geojson-api.md`
- this feature depends on completed Supabase auth + protected client wiring
- current older canvas/library docs do not cover branch cloud-sync state
