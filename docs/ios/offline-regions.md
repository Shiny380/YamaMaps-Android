# Offline Regions

## Purpose

Offline-region behavior for iOS port.
Code wins if doc and code fight.
Flow detail in [offline-regions-flows.md](./offline-regions-flows.md).

## Main source files

- [`Offline.kt`](../../app/src/main/java/com/dmcdev/yama/offline/Offline.kt)
- [`OfflineRegionsRepository.kt`](../../app/src/main/java/com/dmcdev/yama/offline/OfflineRegionsRepository.kt)
- [`OfflineRegionSelectionUi.kt`](../../app/src/main/java/com/dmcdev/yama/offline/OfflineRegionSelectionUi.kt)
- [`DownloadRegionGestureOverlay.kt`](../../app/src/main/java/com/dmcdev/yama/offline/DownloadRegionGestureOverlay.kt)
- [`AvailableRegionsRepository.kt`](../../app/src/main/java/com/dmcdev/yama/offline/AvailableRegionsRepository.kt)
- [`Regions.kt`](../../app/src/main/java/com/dmcdev/yama/offline/Regions.kt)
- [`MapViewModel.kt`](../../app/src/main/java/com/dmcdev/yama/MapViewModel.kt)
- [`MapStylePolicy.kt`](../../app/src/main/java/com/dmcdev/yama/MapStylePolicy.kt)
- [`MapScreenRouteActions.kt`](../../app/src/main/java/com/dmcdev/yama/map/screen/MapScreenRouteActions.kt)
- [`MapScreenEffects.kt`](../../app/src/main/java/com/dmcdev/yama/map/screen/MapScreenEffects.kt)
- [`MapRouteDisplayCoordinator.kt`](../../app/src/main/java/com/dmcdev/yama/map/screen/route/MapRouteDisplayCoordinator.kt)
- [`LibraryModels.kt`](../../app/src/main/java/com/dmcdev/yama/library/LibraryModels.kt)
- [`ExternalFileOpenPolicy.kt`](../../app/src/main/java/com/dmcdev/yama/files/ExternalFileOpenPolicy.kt)

## What offline regions are

Not one download call.
Whole subsystem.

It includes:

- server-fed online region tree
- on-map rectangle selection
- tile-count guard
- visible user offline packs
- hidden default offline packs
- metadata contract
- bootstrap/resume on app start
- rename/delete
- open offline pack as map target
- route/drawing/recording/library integration

## Build facts

Uses:

- `org.ramani-maps:ramani-maplibre`
- `org.maplibre.gl:android-plugin-offline-v9`

Tile limit UI guard:

- `BuildConfig.MAX_OFFLINE_REGION_TILE_COUNT`
- default `5000`

This limit is UI guard. Not low-level hard stop.

## Online region feed

Offline creation starts from online region data.

`NavRegion` matters:

- `id`
- `name`
- `bounds`
- `available`
- `subRegions`
- `availableStyleIds`
- `defaultStyleId`
- `info`

Important parse rules:

- missing `name` -> drop region
- blank `tile_id` allowed
- `available` defaults true
- available leaf with no bounds -> drop
- blank style ids dropped
- blank default style -> `null`

Offline create needs real online region:

- nonblank id
- bounds
- openable map target

## Available-regions cache

Separate from offline-pack storage.

Store keeps:

- raw JSON
- SHA-256 hash
- updated time

Refresh rules:

- fetch raw JSON
- parse providers
- invalid payload -> fail
- same hash -> skip write
- changed hash -> write cache

Map UI warms from cache first, then live refresh.

## Selection model

Selection state uses `RememberRegionSelection`.
Main fields:

- `vertices`
- `userLabel`
- `pendingAccept`
- `minZoom`
- `maxZoom`

Save path snapshots into `RegionSelection` first.
Good rule: no live mutable UI state during create.

## Rectangle and gesture rules

Selection is rectangle only.
Axis-aligned only.

Rules:

- single-finger drag creates rectangle
- corner drag keeps rectangle shape
- skew normalizes back to rectangle
- second finger clears selection
- multi-touch delegates to map
- after multi-touch delegation, single drag ignored until touch-up

Keep this exact feel on iOS.

## Save dialog rules

Dialog captures:

- region name
- min/max zoom
- selected tile sources
- estimated tile count

Zoom UI range:

- `0..16`

Default selected sources come from current visible style/layer state.
Not hardcoded profile.

Tile count rules:

- sum tiles across zoom range
- multiply by `enabled source count + 1`
- over limit only if `tileCount > max`
- confirm disabled when over limit

## Offline identity model

Need two identities.
Do not collapse.

### Download identity

Per offline pack.
Uses metadata `region_id`.
Drives:

- offline row id
- map-open key
- per-pack camera restore

### Canonical source identity

Uses metadata `source_region_id`.
Drives:

- recording region id
- canvas region id
- route fallback between sibling packs
- library region labels
- `openRegionById(...)` fallback

## Metadata contract

Pack metadata keys written now:

- `region_id`
- `source_region_id`
- `source_region_name`
- `user_label`
- `url`
- `style_id`
- `selected_source_ids`
- `is_default_region`
- `is_hidden`
- `bounds`

Important rule:

- Android parses back only part of this now
- still keep full metadata contract on iOS

## Hidden default regions

Very important behavior.

Before visible user pack for source region `X`, Android ensures hidden default pack for `X` exists.

Hidden default pack:

- id `region-default-<sourceRegionId>`
- `is_default_region = true`
- `is_hidden = true`
- uses canonical online style URL
- min zoom = max zoom = estimated first-tile zoom for source region
- selected source ids empty
- bounds = full source-region bounds

Why it matters:

- stable hidden source-region pack exists beside user-shaped filtered packs

## Visible vs hidden lists

Manager keeps:

- `_allRegions` = all packs
- `_regions` = visible only (`!isHidden`)

App UI and `MapViewModel.uiState.offlineRegions` use visible list only.

Important consequence:

- hidden default packs never show in normal UI
- hidden default packs not eligible for normal offline row open
- hidden default packs not eligible for `openRegionById(...)` fallback

## Bootstrap and resume

On app start:

- `MapViewModel` observes offline regions
- repository initializes once
- manager lists existing MapLibre packs
- metadata parsed for each pack
- hidden flags restored from metadata
- progress observer attached
- initial progress loaded
- every pack set to `STATE_ACTIVE`

So:

- downloads auto-resume on app start
- hidden packs survive restart
- metadata parse failure makes pack invisible to app logic

## Create pipeline

Map-side create action does:

1. require active online region
2. snapshot rectangle selection
3. derive selected source ids
4. derive canonical style id
5. build filtered style URL for visible pack
6. build canonical online style URL for hidden default pack
7. require online region bounds
8. estimate default-region min zoom
9. call `mapViewModel.createOfflineRegion(...)`

Low-level manager does:

1. validate bounds/coords
2. auto-name if label blank
3. ensure hidden default pack exists
4. create visible user pack with UUID id
5. attach observer
6. start download active

Important split:

- visible user pack uses filtered style URL
- hidden default pack uses canonical style URL

## Progress rules

Progress sources:

- one-shot status fetch
- long-lived observer

Percent rules:

- if required count <= 0 -> `0`
- else integer percent, clamped `0..100`
- list shows percent while downloading
- when complete, store `null` instead of `100`

Errors and tile-limit exceeded are mostly log-only today.

## Rename and delete

### Rename

Rename does metadata update only.

Changes:

- `user_label`
- in-memory row label

Does not change:

- `region_id`
- `source_region_id`
- source name
- style id
- map-open identity

### Delete

Delete visible user pack:

1. delete requested pack
2. remove from `_allRegions`
3. if last visible non-default pack for that source region
4. also delete hidden default sibling pack

So hidden default pack lifecycle depends on whether visible siblings still exist.

## Open on map

Offline open does:

- parse metadata
- mode becomes `OFFLINE`
- map-open key prefers metadata `region_id`
- `MapLibre.setConnected(false)`
- resolve canonical ids/labels from metadata
- resolve style from `styleURL + metadata.style_id`
- `map.setOfflineRegionDefinition(...)`
- `map.setMaxZoomPreference(25.5)`
- restore same-pack camera or fit bounds

Important rules:

- offline open is real map reconfig
- metadata `style_id` matters when style URL is filtered-style URL
- camera restore is per concrete pack, not per source region

## Cross-feature behavior

### Routes

Offline saved-route fallback:

- keep current pack if route fits bounds
- else search sibling visible offline packs
- sibling must share same canonical `source_region_id`
- sibling must match route bounds
- then defer route display until sibling pack active

### Recording and drawing

While offline:

- recording region id prefers `source_region_id`
- canvas region id prefers `source_region_id`
- WIP discard still uses concrete map-open key

So:

- canonical source id groups content
- concrete pack id controls scene resets/camera/open behavior

### Library

Library labels merge:

- online region names first
- then offline metadata source labels
- then raw id

### `openRegionById(...)`

Search order:

1. online region first
2. else first visible offline region with matching `sourceRegionId`

Hidden default packs not used here.

## Exact behaviors to match

- offline create starts from open online region
- rectangle only, axis-aligned only
- second finger clears selection and gives gestures back to map
- default selected sources come from visible layer state
- tile limit uses strict `>` check
- keep two identities: `region_id` and `source_region_id`
- keep full metadata contract
- ensure hidden default pack before visible user pack
- visible pack uses filtered style URL
- hidden default pack uses canonical style URL
- hidden packs filtered out of app-visible region list
- offline packs auto-resume on startup
- rename changes only `user_label`
- deleting last visible pack for source deletes hidden default sibling too
- offline open sets connected false and injects offline region definition
- route fallback stays inside same canonical source-region family
- record/draw grouping uses canonical source region id

## Tests to port

Port all Android offline tests.
Add more if missing.
Important groups:

- hidden default create/delete behavior
- bootstrap metadata parse and auto-resume
- rename/delete against real offline pack APIs
- progress observer behavior
- filtered style URL + metadata `style_id` combined flow
- offline open on map behavior
- sibling offline route fallback
