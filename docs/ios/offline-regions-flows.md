# Offline Regions Flows

## Purpose

Step flows for offline-region port.
Read with [offline-regions.md](./offline-regions.md).
Code wins if doc and code fight.

## Main source files

- [`MapViewModel.kt`](../../app/src/main/java/com/dmcdev/yama/MapViewModel.kt)
- [`AvailableRegionsRepository.kt`](../../app/src/main/java/com/dmcdev/yama/offline/AvailableRegionsRepository.kt)
- [`OfflineRegionsRepository.kt`](../../app/src/main/java/com/dmcdev/yama/offline/OfflineRegionsRepository.kt)
- [`Offline.kt`](../../app/src/main/java/com/dmcdev/yama/offline/Offline.kt)
- [`OfflineRegionSelectionUi.kt`](../../app/src/main/java/com/dmcdev/yama/offline/OfflineRegionSelectionUi.kt)
- [`DownloadRegionGestureOverlay.kt`](../../app/src/main/java/com/dmcdev/yama/offline/DownloadRegionGestureOverlay.kt)
- [`MapScreenRouteActions.kt`](../../app/src/main/java/com/dmcdev/yama/map/screen/MapScreenRouteActions.kt)
- [`MapScreenEffects.kt`](../../app/src/main/java/com/dmcdev/yama/map/screen/MapScreenEffects.kt)
- [`MapRouteDisplayCoordinator.kt`](../../app/src/main/java/com/dmcdev/yama/map/screen/route/MapRouteDisplayCoordinator.kt)
- [`MapRouteDisplayEffects.kt`](../../app/src/main/java/com/dmcdev/yama/map/screen/route/MapRouteDisplayEffects.kt)
- [`ExternalFileOpenPolicy.kt`](../../app/src/main/java/com/dmcdev/yama/files/ExternalFileOpenPolicy.kt)

## Flow 1: app start bootstraps offline state

1. `MapViewModel` creates `OfflineRegionsRepository`
2. `MapViewModel` starts observing offline regions
3. repository initializes once
4. manager lists existing MapLibre offline packs
5. manager parses app metadata for each pack
6. hidden packs stay in internal list, not UI list
7. progress observers attach
8. every pack set to `STATE_ACTIVE`

Rule: offline pack bootstrap happens early, not only when user opens downloads screen.

## Flow 2: online region feed loads

1. app loads cached styles/regions first
2. app refreshes live server data
3. available-regions payload parses into providers + `NavRegion` tree
4. `MapViewModel` rebuilds region root/history/selection
5. offline create later uses this online region tree

Rule: offline create depends on current online region tree.

## Flow 3: user opens online region before download

1. user browses provider/region tree
2. click action decides:
   - ignore unavailable
   - navigate deeper
   - open leaf region
3. user reaches openable online leaf with real region id and bounds
4. map scene opens that online region

Rule: offline create starts from real online region context.

## Flow 4: enter create-region mode

1. user taps offline/download action on map
2. if no `onlineRegion`, do nothing
3. else activity mode becomes `CREATE_REGION`
4. map scene renders:
   - selector overlay
   - gesture overlay
   - create-region FABs

Rule: this is map mode, not separate wizard screen.

## Flow 5: drag rectangle

1. one-finger drag starts selection
2. movement past slop creates rectangle from 2 corners
3. selector renders rectangle + corner handles
4. later corner drags keep axis-aligned shape

Rule: rectangle only. No arbitrary polygon.

## Flow 6: multi-touch hands back to map

1. second finger appears
2. current selection clears
3. synthetic down/cancel events sent to `MapView`
4. map now owns gesture stream
5. single-finger drag stays ignored until final touch-up

Rule: pinch/rotate map wins once multi-touch starts.

## Flow 7: accept rectangle

1. user taps green accept FAB
2. if selection non-empty, normalize to rectangle
3. set `pendingAccept = true`
4. save dialog opens

## Flow 8: save dialog computes defaults

1. seed blank name
2. seed zoom range `startZoom..16`
3. compute default source ids from visible layer state
4. compute tile count from bounds + zooms + selected sources
5. over-limit if `tileCount > MAX_OFFLINE_REGION_TILE_COUNT`
6. disable confirm when over limit

Rule: source defaults come from live map layer state.

## Flow 9: confirm save

1. filter to enabled tile sources
2. write name/min/max zoom back into selection state
3. call save callback with selected sources
4. dismiss dialog

## Flow 10: map scene builds offline-create request

1. require active online region
2. snapshot selection into `RegionSelection`
3. extract selected source ids
4. resolve canonical style id from current online style state
5. build filtered style URL for visible pack
6. build canonical online style URL for hidden default pack
7. require online bounds
8. estimate default-region min zoom from live map
9. call `mapViewModel.createOfflineRegion(...)`

Rule: visible and hidden packs use different style URLs on purpose.

## Flow 11: ensure hidden default pack

1. manager validates bounds/coords
2. auto-generate visible label if blank
3. check whether hidden default pack already exists for source region
4. if missing, create it first with:
   - id `region-default-<sourceRegionId>`
   - hidden/default flags true
   - canonical online style URL
   - empty selected source ids
   - full source-region bounds
   - min zoom == max zoom == estimated first-tile zoom
5. only then continue to visible pack create

Rule: hidden default pack is prerequisite, not afterthought.

## Flow 12: create visible user pack

1. generate visible `region_id` UUID
2. write full metadata JSON
3. include:
   - canonical source ids/names
   - user label
   - filtered style URL
   - canonical `style_id`
   - selected source ids
   - hidden/default flags false
   - bounds
4. build `OfflineTilePyramidRegionDefinition`
5. create MapLibre offline region
6. append to internal list
7. attach observer
8. fetch initial progress
9. set state active

## Flow 13: progress updates list

1. observer gets status updates
2. compute integer percent
3. update matching row
4. once complete, row stores `null` instead of `100`
5. errors mostly log only

Rule: UI shows temporary progress, not permanent 100 badge.

## Flow 14: visible vs hidden lists split

1. manager mutates `_allRegions`
2. manager recomputes visible `_regions = !isHidden`
3. repository exposes visible list only
4. `MapViewModel.uiState.offlineRegions` gets visible list only

Rule: hidden packs exist, but app-visible state hides them.

## Flow 15: open offline region from list

1. user taps visible offline row
2. shell records offline tab state
3. shell calls `mapViewModel.onOfflineRegionClicked(region)`
4. view model stores selected offline id
5. clear selected online id
6. increment `regionNavigationNonce`
7. app navigates to map route

## Flow 16: map scene opens offline pack

1. runtime reads metadata from selected pack bytes
2. mode becomes `OFFLINE`
3. map-open key prefers metadata `region_id`
4. offline open effect runs
5. `MapLibre.setConnected(false)`
6. resolve active ids/labels from metadata
7. resolve offline style from `styleURL + metadata.style_id`
8. call `setOfflineRegionDefinition(...)`
9. call `setMaxZoomPreference(25.5)`
10. restore same-pack camera or fit bounds
11. persist last-open key

Rule: offline open is full map reconfig.

## Flow 17: rename offline region

1. user opens overflow menu
2. user enters new name
3. app trims name
4. rewrite only metadata `user_label`
5. call native `updateMetadata(...)`
6. on success, update row label in memory

Rule: rename is metadata patch only.

## Flow 18: delete offline region

1. delete requested visible pack
2. remove it from `_allRegions`
3. if it was last visible non-default pack for source region
4. find hidden default sibling pack
5. delete hidden sibling too

Rule: hidden default pack lifetime depends on visible siblings.

## Flow 19: `openRegionById(...)` offline fallback

1. some feature asks to open canonical region id
2. app searches online tree first
3. if none, search visible offline packs by `sourceRegionId`
4. if found, switch to that visible offline pack
5. hidden default packs never participate here

## Flow 20: saved route fallback in offline mode

1. user opens saved route while offline
2. if route fits current offline pack bounds -> show now
3. else require current canonical `source_region_id`
4. search sibling visible offline packs with:
   - same canonical source id
   - different concrete offline pack id
   - matching route bounds
5. if sibling found, queue pending offline-open request
6. switch offline pack
7. pending-open effect waits for target pack active, then shows route

Rule: fallback stays inside same source-region family.

## Flow 21: imported GPX may switch offline pack

1. GPX import builds route payload
2. app may open canonical region first
3. if chosen target is offline and changed
4. queue pending offline-open request
5. show route after target offline pack active

Rule: imports use same deferred offline-open machinery as saved routes.

## Flow 22: recording and drawing identity while offline

1. recording region id prefers metadata `source_region_id`
2. canvas region id prefers metadata `source_region_id`
3. map-open key still uses concrete offline `region_id`
4. WIP discard uses concrete map-open key, not canonical source id

Rule: keep both identity layers alive at same time.

## Port order

1. bootstrap/list existing packs
2. hidden vs visible filtering
3. rectangle selection + gesture arbitration
4. save dialog defaults + tile limit
5. hidden default create + visible create
6. offline map open behavior
7. rename/delete cascade
8. route fallback + deferred open
9. draw/record/library identity integration
