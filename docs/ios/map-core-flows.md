# Map Core Flows

## Purpose

Step flows for map scene port.
Read with [map-core.md](./map-core.md).
Code wins if doc and code fight.

## Main source files

- [`MapScreen.kt`](../../app/src/main/java/com/dmcdev/yama/map/screen/MapScreen.kt)
- [`MapScreenComposition.kt`](../../app/src/main/java/com/dmcdev/yama/map/screen/MapScreenComposition.kt)
- [`MapScreenEffects.kt`](../../app/src/main/java/com/dmcdev/yama/map/screen/MapScreenEffects.kt)
- [`MapScreenContent.kt`](../../app/src/main/java/com/dmcdev/yama/map/screen/MapScreenContent.kt)
- [`MapStylePolicy.kt`](../../app/src/main/java/com/dmcdev/yama/MapStylePolicy.kt)
- [`MapScreenStyleLoader.kt`](../../app/src/main/java/com/dmcdev/yama/map/screen/MapScreenStyleLoader.kt)
- [`MapScreenLocationController.kt`](../../app/src/main/java/com/dmcdev/yama/map/location/MapScreenLocationController.kt)
- [`MapScreenRouteActions.kt`](../../app/src/main/java/com/dmcdev/yama/map/screen/MapScreenRouteActions.kt)
- [`MapScreenLibraryOpenEffect.kt`](../../app/src/main/java/com/dmcdev/yama/map/screen/MapScreenLibraryOpenEffect.kt)
- [`MapScreenSharedImport.kt`](../../app/src/main/java/com/dmcdev/yama/map/screen/MapScreenSharedImport.kt)

## Flow 1: enter map scene

1. `MapShellScreen` picks selected online/offline target from `MapViewModel`
2. shell calls `MapScreen(...)`
3. `MapScreen` installs unauthorized effect
4. `MapScreen` builds:
   - environment
   - route display state
   - runtime state
   - UI state
5. `MapScreen` wires launchers/callbacks
6. `MapScreen` renders effects host + render host

Rule: keep dependency setup, runtime, effects, render split.

## Flow 2: build runtime state

1. parse offline metadata if offline target exists
2. build online style bucket from region + saved preferred style
3. build offline style bucket
4. resolve mode: online/offline
5. build current map-open key
6. build active layer override key
7. build style builder from requested style URI
8. load saved camera for current map-open key
9. create `MapView`, `MapLibreMap?`, camera/location/download states
10. create location controller

Rule: runtime assembly decides current scene truth.

## Flow 3: online region open

Trigger:

- `onlineRegion?.id`
- `regionNavigationNonce`

Steps:

1. build `nextMapOpenKey`
2. load saved camera for key
3. decide whether WIP drawing should discard
4. update drawing session last-open key
5. `MapLibre.setConnected(true)`
6. resolve active region ids/labels
7. restore camera if reopening same concrete map
8. else fit region bounds
9. persist `lastMapOpenKey`

## Flow 4: offline region open

Trigger:

- `offlineRegion?.id`
- `regionNavigationNonce`

Steps:

1. decode + parse offline metadata
2. build `nextMapOpenKey`
3. load saved camera
4. decide WIP discard
5. update drawing session last-open key
6. `MapLibre.setConnected(false)`
7. resolve active ids/labels from metadata
8. build offline style state
9. `map.setOfflineRegionDefinition(...)`
10. set max zoom `25.5`
11. restore same-pack camera or fit bounds
12. persist `lastMapOpenKey`

Rule: offline open is real native map reconfig.

## Flow 5: camera listeners and save

1. attach native map listeners
2. on move:
   - mirror native camera into observed state
   - mirror into bearing-box state
3. on idle:
   - persist `SavedMapCamera` for current map-open key
   - sync observed state
   - update drawing viewport version
   - query DEM elevation if needed
   - reset tracking if map no longer really follows user
4. on gesture move begin:
   - reset tracking if active
5. on dispose:
   - remove listeners
   - clear native map ref if same instance

Rule: native camera is source of truth.

## Flow 6: online style sync

1. if no online region -> clear requested online style
2. else resolve legal/preferred online style
3. update online style bucket
4. if URI changed, bucket clears loaded runtime data

## Flow 7: style loaded callback

1. read loaded style URI
2. if URI missing or stale -> ignore
3. read style JSON
4. skip custom parse for default asset style
5. parse tile settings + `layer-groups`
6. find first `raster-dem` source
7. clear cached DEM elevation
8. resolve style id
9. resolve layer override key
10. load saved overrides
11. merge overrides into parsed layer groups
12. write loaded result into active bucket
13. apply layer settings to live map

Rule: this callback does real runtime work. Not just notification.

## Flow 8: layer change from UI

1. user changes layer visibility/opacity/style
2. controller updates active style bucket
3. persist overrides in `MapViewModel`
4. apply settings to live map now
5. exclusive groups normalize when needed
6. allow-layering flag persists per override key
7. online base style change also persists preferred style for region

Rule: layer changes are live, not apply-later.

## Flow 9: passive location lifecycle

1. if no permission -> stop
2. seed from last known location
3. start passive high-accuracy updates
4. on each update:
   - mark passive healthy
   - update user location
   - if tracking active and user outside region, maybe reset tracking
5. on failure:
   - mark passive unhealthy
   - maybe reset tracking
   - maybe show one-time notice
6. on dispose:
   - stop updates

## Flow 10: permission sync on resume

1. on resume, recheck location permission
2. push result into controller
3. if permission gone -> reset tracking
4. if permission exists but passive feed unhealthy -> request restart

## Flow 11: location button press

One button does many jobs.

Possible path:

1. no permission -> request permission
2. else resolve current location
3. if fresh and inside region -> cycle tracking mode
4. if outside region -> notify + reset tracking
5. if unavailable -> notify + reset tracking

Tracking cycle:

- `NONE -> TRACKING -> TRACKING_COMPASS -> NONE`

## Flow 12: record entry from map

1. user taps record
2. controller checks active region + existing draft
3. if permission needed -> request it
4. else resolve current location
5. only allow entry if inside active region

Rule: record start is region-checked.

## Flow 13: saved route display

1. user picks saved recording
2. app loads route async
3. stale request token -> abort
4. no points -> error
5. compute route stats
6. decide:
   - show now
   - defer until target offline/online map open
   - error
7. deferred case stores pending display request and switches map target first

## Flow 14: GPX import

1. import GPX
2. build route display payload
3. maybe open target region first
4. decide:
   - show now
   - queue pending online open
   - queue pending offline open
   - error

Rule: same defer machinery as saved route display.

## Flow 15: GeoJSON import

1. import GeoJSON into canvas repo
2. compare imported canvas region with active region
3. if different, maybe switch region
4. if target region unavailable -> error

## Flow 16: library open request

1. shell passes pending library-open request into map scene
2. map effect waits until scene ready
3. decide action:
   - open canvas into drawing session
   - open recording on map
4. consume request token so it does not repeat

## Flow 17: drawing region swap

1. active canvas region changes
2. maybe discard pending WIP for target region
3. if region changed:
   - cache old draft
   - cancel active stroke
4. refresh saved canvases for new region
5. if allowed, restore WIP draft for new region
6. store loaded canvas region id
7. clear skip-discard flags

Rule: region is main partition key for drawing drafts.

## Flow 18: recording region refresh

1. recording region changes
2. invalidate saved-route selection token
3. clear displayed saved route if wrong region
4. refresh saved recordings for current region

## Flow 19: activity-state cleanup

When activity mode changes:

- `DRAW` or `RECORD` -> close layers sheet, clear download selection
- not `DRAW` -> cache draft, cancel stroke, clear draw selection

Persist rule:

- restored `RECORD` becomes `DEFAULT`

## Flow 20: render order

1. base Ramani/MapLibre map
2. in-map overlays:
   - drawing
   - displayed saved route
   - active recording
   - download selector
3. gesture overlays
4. legends
5. Mapbox logo if needed
6. center target
7. action area
8. bearing box
9. status indicators
10. connection banner
11. layer sheet

Do not casually reorder.

## Flow 21: offline region save from current map state

1. capture selected visible tile sources
2. resolve style id from selected/loaded/requested style
3. build filtered style URL with repeated ordered `source=` params
4. resolve canonical online style URL for hidden default region
5. read region bounds
6. estimate first-tile zoom
7. call `MapViewModel.createOfflineRegion(...)`

Rule: offline pack depends on current style and source visibility.

## Flow 22: `regionNavigationNonce`

This nonce changes when map target really changes.
Effects use it to force reopen logic even if scene stays mounted.

## Flow 23: map-open key examples

Same online region reopen:

- same canonical region id
- same map-open key
- restore camera
- keep WIP

Online -> offline for same source region:

- same canonical source id
- different map-open key
- no camera restore across them
- discard WIP

Offline pack A -> offline pack B of same source region:

- same canonical source id
- different map-open key
- no camera restore between them
- discard WIP

## Port order

1. shell + selected target input
2. runtime state + map-open key model
3. render surface + camera listeners
4. online/offline open effects
5. location controller
6. style runtime + stale callback guard
7. route display defer logic
8. file/library open flows
