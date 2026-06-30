# Map Core

## Purpose

Map scene behavior for iOS port.
Code wins if doc and code fight.
Flow detail in [map-core-flows.md](./map-core-flows.md).

## Main source files

- [`MapShellScreen.kt`](../../app/src/main/java/com/dmcdev/yama/MapShellScreen.kt)
- [`MapScreen.kt`](../../app/src/main/java/com/dmcdev/yama/map/screen/MapScreen.kt)
- [`MapScreenComposition.kt`](../../app/src/main/java/com/dmcdev/yama/map/screen/MapScreenComposition.kt)
- [`MapScreenContent.kt`](../../app/src/main/java/com/dmcdev/yama/map/screen/MapScreenContent.kt)
- [`MapScreenEffects.kt`](../../app/src/main/java/com/dmcdev/yama/map/screen/MapScreenEffects.kt)
- [`MapScreenStyleLoader.kt`](../../app/src/main/java/com/dmcdev/yama/map/screen/MapScreenStyleLoader.kt)
- [`MapViewModel.kt`](../../app/src/main/java/com/dmcdev/yama/MapViewModel.kt)
- [`MapStylePolicy.kt`](../../app/src/main/java/com/dmcdev/yama/MapStylePolicy.kt)
- [`MapScreenLocationController.kt`](../../app/src/main/java/com/dmcdev/yama/map/location/MapScreenLocationController.kt)
- [`MapLayerRuntime.kt`](../../app/src/main/java/com/dmcdev/yama/map/layer/MapLayerRuntime.kt)
- [`MapScreenLayerController.kt`](../../app/src/main/java/com/dmcdev/yama/map/layer/MapScreenLayerController.kt)
- [`MapRouteDisplayCoordinator.kt`](../../app/src/main/java/com/dmcdev/yama/map/screen/route/MapRouteDisplayCoordinator.kt)
- [`Offline.kt`](../../app/src/main/java/com/dmcdev/yama/offline/Offline.kt)

## What map core owns

Map core is scene coordinator. Not just map view.

It owns or coordinates:

- online/offline map open
- style select and style load
- camera save/restore
- follow-user state
- route display on map
- drawing/recording/offline entry seams
- file/library open into map
- layer runtime and overrides

## Main shell split

`MapShellScreen` chooses map target.
`MapScreen` runs scene.

Important rule:

- map screen does not choose region
- app shell / `MapViewModel` choose region
- map screen receives selected online or offline target

Keep this split on iOS.

## Main state split

### `MapViewModel`

Durable app map state:

- selected online/offline target
- region history
- region navigation nonce
- server regions/styles
- server connection issue state
- offline region list
- shared auth-aware map client
- persisted map session state

### `MapScreenRuntimeState`

Live scene state:

- active mode: `ONLINE` or `OFFLINE`
- online style bucket
- offline style bucket
- map-open key
- `MapView`
- `MapLibreMap?`
- camera state
- location state
- DEM / tile / layer runtime data
- download-region selection state

### `MapScreenUiState`

Transient UI state:

- sheets/dialogs
- picker/form fields
- activity mode
- layers sheet
- route display UI bits
- drawing stats / selection bits

## Core mode rule

Mode rule is simple:

- offline region present -> `OFFLINE`
- else -> `ONLINE`

Mode affects:

- active style bucket
- map-open key
- connection state
- layer override scope
- route/open behavior

## Region id vs map-open key

Not same thing.

Canonical region id = content identity.
Map-open key = concrete opened map instance.

Examples:

- `online:<region-id>`
- `offline:<region-id-or-pack-id>`

Map-open key drives:

- saved camera restore
- draft discard rules
- last-open tracking
- layer override key space

Need both on iOS.

## Style model

Keep separate style buckets:

- online bucket
- offline bucket

Bucket stores:

- `selectedStyleId`
- `requestedStyleUri`
- `loadedStyleUri`
- `loadedStyleJson`
- parsed tile settings
- parsed layer groups

Important rule:

- requested style != loaded style
- stale load callbacks must be ignored

## Style selection rules

Online style priority:

1. saved preferred style if still allowed
2. region default style if allowed
3. first region-allowed style
4. first global style
5. else none

Offline style priority:

1. offline metadata `style_id`
2. style id from offline style URL
3. default asset style

## Style load rules

On style loaded:

- ignore callback if URI stale
- skip custom parse for default asset style
- parse style JSON for tile sources and `layer-groups`
- find first `raster-dem` source
- clear cached DEM elevation
- merge persisted layer overrides
- write loaded result into active bucket
- apply layer settings to live map

Important custom contract:

- style JSON has app-owned `layer-groups`
- losing this breaks layer UI/runtime parity

## Layer override rules

Override key is:

- `mapOpenKey + style`

So overrides are scoped per:

- concrete map target
- concrete style

Persist:

- visibility
- opacity
- allow-layering flag

## Camera rules

Per-map saved cameras exist.

Save on camera idle.
Restore only when reopening same concrete map-open key.
Else fit region bounds.

Default fallback camera if nothing saved:

- lat `-36.4560494`
- lng `148.2636783`
- zoom `9`

Keep this unless product changes it.

## Follow-user rules

App-level camera modes:

- `NONE`
- `TRACKING`
- `TRACKING_COMPASS`

Toggle cycle:

- `NONE -> TRACKING`
- `TRACKING -> TRACKING_COMPASS`
- `TRACKING_COMPASS -> NONE`

Tracking resets on things like:

- user gesture move
- camera no longer really follows user
- user outside active region
- passive location failure
- permission loss

Tracking is policy state machine. Not bool.

## Location rules

Location is region-aware.

Fresh fix requires:

- provider present
- accuracy present
- finite accuracy <= `100m`
- positive elapsed realtime
- age <= `15s`

Passive feed:

- high accuracy
- interval `750ms`
- min distance `2m`

Location button is one control for:

- permission request
- locate me
- tracking mode cycle

## Offline open rules

Offline open is full native map reconfig.
Not just cached tiles.

Android does:

- parse offline metadata
- set `MapLibre.setConnected(false)`
- inject offline region definition
- resolve offline style from metadata/URL
- set max zoom `25.5`
- restore same-pack camera or fit bounds

Offline metadata is important.
It carries:

- canonical/source region id
- label
- style id
- selected source ids
- bounds

## Online open rules

Online open does:

- `MapLibre.setConnected(true)`
- resolve active ids/labels
- restore same-map camera or fit bounds
- persist last-open key

`regionNavigationNonce` is force-reopen trigger.
Many effects key off it.

## Render stack

Base map is Ramani/MapLibre.
Then overlays.

Map scene can render:

- drawing overlay
- displayed route overlay
- active recording overlay
- download selector
- gesture overlays
- legends
- Mapbox logo when needed
- center target
- bearing box
- status chips
- connection banner
- layer sheet
- action dock / palettes

Do not casually reorder on iOS.

## Activity modes

Modes:

- `DEFAULT`
- `CREATE_REGION`
- `DRAW`
- `RECORD`

This drives:

- overlay visibility
- palettes
- cleanup rules
- download selection state
- drawing state

Persist rule:

- `RECORD` downgrades to `DEFAULT`

## Route display is map-core

Saved route display is its own runtime.
Not just recording feature detail.

It handles:

- render saved route on map
- fit camera to route
- defer display until right region/offline pack open
- tracked-line distance state

Keep defer-and-retry behavior.

## File/library open enters map core

Map scene is landing zone for:

- saved item open from library
- GPX import
- GeoJSON import

These can switch region first, then show content.

## Exact behaviors to match

- shell chooses region, map scene does not
- separate online/offline style buckets
- keep map-open keys
- same map-open key restores saved camera
- different map-open key fits bounds
- stale style callbacks ignored
- style JSON `layer-groups` parsed and used
- overrides scoped by map-open key + style
- online open sets connected true
- offline open sets connected false and injects offline definition
- follow-user is state machine, not bool
- location freshness thresholds stay same
- route/file/library open may defer until target map active
- map stack uses shared auth-aware networking hook/client equivalent

## Tests to port

Port all Android map-core tests.
Add more if missing.
Important groups:

- style policy / map-open key / camera restore
- location policy / tracking reset rules
- style loader stale-callback rules
- layer runtime parse + override merge
- route display defer/open behavior
- offline metadata parse / offline open behavior
