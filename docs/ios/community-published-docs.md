# Community Published Docs Plan

## Purpose

Branch catch-up plan for iOS.
This covers published-doc management, community list/detail flows, report flow, and map/local save handoff.
API endpoint detail lives in `docs/client-geojson-api.md`.
Android source code wins if doc and code disagree.

## Main source files

Publish + library side:
- `app/src/main/java/com/dmcdev/yama/draw/cloud/CanvasPublishController.kt`
- `app/src/main/java/com/dmcdev/yama/draw/cloud/PublishedGeoJsonApi.kt`
- `app/src/main/java/com/dmcdev/yama/draw/cloud/GeoJsonCloudModels.kt`
- `app/src/main/java/com/dmcdev/yama/library/LibraryCanvasPublishUi.kt`
- `app/src/main/java/com/dmcdev/yama/library/LibraryRoute.kt`
- `app/src/main/java/com/dmcdev/yama/library/LibraryViewModel.kt`

Community side:
- `app/src/main/java/com/dmcdev/yama/community/CommunityRoute.kt`
- `app/src/main/java/com/dmcdev/yama/community/CommunityViewModel.kt`
- `app/src/main/java/com/dmcdev/yama/community/CommunityPagingSource.kt`
- `app/src/main/java/com/dmcdev/yama/community/CommunityModels.kt`
- `app/src/main/java/com/dmcdev/yama/community/CommunityMapOpenRequest.kt`

Shell / map handoff:
- `app/src/main/java/com/dmcdev/yama/MapShellScreen.kt`
- `app/src/main/java/com/dmcdev/yama/map/screen/MapScreenCommunityOpenEffect.kt`
- `app/src/main/java/com/dmcdev/yama/map/screen/MapScreen.kt`
- `app/src/main/java/com/dmcdev/yama/map/screen/MapScreenComposition.kt`
- `app/src/main/java/com/dmcdev/yama/utils/Server.kt`

Key tests:
- `app/src/test/java/com/dmcdev/yama/draw/cloud/CanvasPublishControllerTest.kt`
- `app/src/test/java/com/dmcdev/yama/community/CommunityMapOpenRequestTest.kt`
- `app/src/test/java/com/dmcdev/yama/community/CommunityModelsTest.kt`
- `app/src/test/java/com/dmcdev/yama/community/CommunityPagingSourceTest.kt`

## What changed on Android

- synced private plans can now be published
- publish metadata now lives on saved plan state
- library plan info now has publish section
- community page is now real feature, not placeholder
- published docs can be listed, filtered, opened, saved locally, and reported
- published doc open waits for target region before loading into live map session

## Publish management to port

A saved plan needs publish state for:

- published document id
- slug
- published title/description
- visibility
- moderation status
- source version
- size
- bbox
- centroid
- report count
- created/updated timestamps

Port `CanvasPublishController` behavior:

- refresh publish metadata
- publish or rebuild snapshot
- patch publish metadata
- unpublish
- clear stale publish state on not-found
- require private sync linkage before publish actions

## Community page to port

1. Build published-doc API client.
   - list published docs
   - get published detail
   - download published GeoJSON
   - submit report
2. Build paged community list UI.
   - title search
   - optional current-region bbox filter
   - pull to refresh / incremental paging equivalent
3. Build detail sheet.
   - title, description, size, timestamps, bbox-derived context, visibility/moderation fields when available
4. Build report flow.
   - reasons: spam, offensive, dangerous, privacy, copyright, other
5. Track current user owned published slugs from local plan store.
   - used to block saving own published doc back into local library
6. Add row actions.
   - open on map
   - save local copy
   - report

## Map and library handoff to port

- library publish UI is source of community supply
- opening published doc on map creates pending request with region id, title, notes, drawings
- shell navigates to target region first
- map screen fulfills request only when target region is active
- saving published doc locally parses downloaded GeoJSON and stores as new local plan
- own published docs cannot be saved as duplicate local copy through community action

## Exact parity to keep

- community list is filtered by title and optional bbox
- current region filter can come from online region or offline region bounds
- owned published slug set comes from local synced plans
- open-on-map and save-local both start from published detail payload
- map handoff is tokenized pending-request flow, same pattern as library reopen
- community feature depends on publish metadata already existing on local plans

## iOS notes

- do not repeat endpoint detail here; use `docs/client-geojson-api.md`
- this doc assumes private sync feature exists first
- current older iOS docs do not yet describe publish/community flow
