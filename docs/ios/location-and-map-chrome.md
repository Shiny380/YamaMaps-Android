# Location and Map Chrome

## Purpose

Location and map-chrome behavior for iOS port.
Code wins if doc and code fight.
Related:
- [map-core.md](./map-core.md)
- [canvases-line-tracking-selected-drawing-stats-elevation.md](./canvases-line-tracking-selected-drawing-stats-elevation.md)
- [recording.md](./recording.md)

## Main source files

- [`MapChrome.kt`](../../app/src/main/java/com/dmcdev/yama/map/chrome/MapChrome.kt)
- [`MapActionDock.kt`](../../app/src/main/java/com/dmcdev/yama/map/chrome/MapActionDock.kt)
- [`MapScreenContent.kt`](../../app/src/main/java/com/dmcdev/yama/map/screen/MapScreenContent.kt)
- [`MapScreenComposition.kt`](../../app/src/main/java/com/dmcdev/yama/map/screen/MapScreenComposition.kt)
- [`MapActivityPolicy.kt`](../../app/src/main/java/com/dmcdev/yama/map/policy/MapActivityPolicy.kt)
- [`MapScreenLocationController.kt`](../../app/src/main/java/com/dmcdev/yama/map/location/MapScreenLocationController.kt)
- [`MapCameraUtils.kt`](../../app/src/main/java/com/dmcdev/yama/map/location/MapCameraUtils.kt)
- [`MapScreenEffects.kt`](../../app/src/main/java/com/dmcdev/yama/map/screen/MapScreenEffects.kt)
- [`AppLocationClient.kt`](../../app/src/main/java/com/dmcdev/yama/utils/AppLocationClient.kt)
- [`LocationHelper.kt`](../../app/src/main/java/com/dmcdev/yama/utils/LocationHelper.kt)
- [`LineTracking.kt`](../../app/src/main/java/com/dmcdev/yama/draw/LineTracking.kt)
- [`MapRouteDisplayState.kt`](../../app/src/main/java/com/dmcdev/yama/map/screen/route/MapRouteDisplayState.kt)
- [`MapScreenSelectedPoiDistance.kt`](../../app/src/main/java/com/dmcdev/yama/map/screen/MapScreenSelectedPoiDistance.kt)
- [`MapUiPreferencesStore.kt`](../../app/src/main/java/com/dmcdev/yama/utils/MapUiPreferencesStore.kt)
- [`SettingsScreen.kt`](../../app/src/main/java/com/dmcdev/yama/settings/SettingsScreen.kt)

## Runtime ownership

Live chrome/location state lives in `MapScreenRuntimeState`:

- dock side
- current user location
- permission flag
- passive feed health + restart token
- bearing-box expanded state
- observed camera + bearing-box camera mirror
- custom tracking mode
- compass bearing from sensors

Current defaults:

- dock default `BOTTOM_RIGHT`
- high accuracy location
- interval `750ms`
- min distance `2m`
- location pulse on, yellow
- Ramani render mode starts `COMPASS`

## Render order and placement

Render order:

1. base map
2. in-map overlays
3. gesture overlays
4. legends
5. Mapbox logo when needed
6. center crosshair
7. action area
8. bearing box
9. recording chip
10. freehand chip
11. connection banner
12. layers sheet

Placement:

- crosshair -> center
- bearing box -> top center
- recording chip -> top left
- freehand chip -> top right
- action dock -> bottom left or right by preference
- connection banner -> top center, pushes other top chrome down

## Center crosshair

Permanent black crosshair.
Not user puck.
Marks current camera target.

Important rule:

- bearing-box `map:` row describes camera target, not user location

## Bearing box

### Collapsed

Always shows:

- compass heading as `CARDINAL degrees`

May also show:

- current canvas name in draw mode
- `New / unsaved canvas` fallback
- line-tracking summary

### Expanded

Adds:

- `map:` camera target lat/lng + zoom + DEM elevation if available
- `loc:` user lat/lng + altitude if available

Formatting:

- lat/lng 5 decimals
- zoom 2 decimals
- elevation 1 decimal meters
- missing value -> `--`

Tap behavior:

- tap `map:` copies camera target coords
- tap `loc:` copies user coords
- both show toast

### Data rules

Compass:

- from `Sensor.TYPE_ROTATION_VECTOR`
- 16-point cardinal mapping
- device orientation, not map bearing

Map row:

- from `bearingBoxCameraPosition`
- updated on native camera move + idle

Map elevation:

- only when bearing box expanded
- only on camera idle
- only when raster-dem source id known
- uses `queryRasterDEMElevation(...)`

Location row:

- from `userLocation`
- valid only when `provider != null`

## Action dock

Expanded panel sections:

### Menus

- Main menu
- Plans
- Activities

### Tools

- Record
- Plan
- Collab Plan
- Download region

Enablement:

- draw/record need `activeRegionId != null`
- download region needs `onlineRegion != null`

Collapsed utility buttons above menu FAB:

1. stop line tracking, only when tracking active
2. overlay visibility toggle
3. layer button
4. location button

Keep this order.

## Activity-mode layout rules

`DEFAULT`
- dock only
- if saved-route palette open and dock collapsed, show both

`RECORD`
- dock + recording palette side by side when collapsed

`DRAW`
- dock + drawing palette side by side when collapsed

`CREATE_REGION`
- dock replaced by `RegionSelectionFAB`

If dock expanded:
- suppress palette pairing
- dock renders alone

## Overlay visibility toggle

One shared toggle.
Not per-overlay toggles.

It toggles:

- drawing-canvas visibility
- displayed saved-route visibility, if one exists

It does not toggle:

- active recording overlay

## Location button and follow cycle

One control. Four possible outcomes:

1. request permission
2. resolve fresh current location
3. show `Location outside this region`
4. cycle tracking mode

Decision order:

- no permission -> request permission
- permission but no fresh fix -> resolve current location
- fresh fix outside active region -> toast + reset tracking
- fresh fix inside active region -> cycle mode

Mode cycle:

- `NONE -> TRACKING -> TRACKING_COMPASS -> NONE`

Exact behavior:

- `NONE -> TRACKING`: recenter on user
- `TRACKING -> TRACKING_COMPASS`: compass-follow mode
- `TRACKING_COMPASS -> NONE`: reset bearing to `0.0` and recenter

Button visuals:

- `NONE` -> outline icon, secondary container, light-gray icon
- `TRACKING` -> filled icon, primary container, white icon
- `TRACKING_COMPASS` -> locked icon, primary container, white icon

## Fresh-location rules

Usable fix requires all:

- provider non-null
- has accuracy
- accuracy finite and `<= 100m`
- elapsedRealtime timestamp present and non-negative age
- age `<= 15s`

Same thresholds used by selected-POI distance logic.

## Passive location feed

When permission exists:

- seed from last known location
- start continuous high-accuracy updates
- mark passive feed healthy on start/update
- use restart token so feed can re-request

Tuning:

- interval `750ms`
- min distance `2m`
- fused provider

## Tracking reset rules

Tracking is fragile on purpose.
Resets when map no longer honestly follows user.

Reset triggers:

- user starts map move gesture
- camera idle in `TRACKING` and target no longer matches user closely enough
- passive update says user moved outside active region while tracking
- passive feed fails while tracking
- permission lost
- explicit outside-region or unavailable-location path

Notice rules:

- first outside-region passive violation -> reset + toast
- repeats do not spam toasts
- passive failure shows unavailable toast once until healthy update clears flag

## Permission lifecycle

Android accepts:

- `ACCESS_FINE_LOCATION`
- or `ACCESS_COARSE_LOCATION`

On resume:

- recheck permission
- if lost -> reset tracking
- if still granted but passive feed unhealthy -> restart feed

When permission granted for tracking:

- enable MapLibre location component if style ready
- set native camera mode `TRACKING`

## Active-region guard

Location-aware actions are region-constrained.

Rule:

- if active region bounds exist, user must be inside bounds for follow activation and new route recording start
- if no bounds, allow

Toast strings:

- `Location outside this region`
- `Unable to get your current location`

## Recording chrome tie-ins

Recording chip:

- top left
- appears when `snapshot.hasStartedRecording`
- red icon while recording
- gray icon while paused
- tappable

Record entry from dock:

- no active region -> no-op
- existing draft -> allow now
- new draft -> need permission + fresh in-region fix

Persist rule:

- restored activity state downgrades `RECORD -> DEFAULT`

## Line-tracking chrome behavior

Chrome behavior:

- bottom utility area shows stop-tracking FAB while tracking active
- bearing box shows `start: X, end: Y, total: Z`
- drawing tracking forces activity back to `DEFAULT`
- tracked saved routes invalidate if active recording region or saved-recording set no longer matches

Math detail:

- `start` and `end` include lateral distance from user to line, not just along-line chainage

## Preferences affecting chrome

Persisted preferences:

- dock side: `BOTTOM_LEFT` or `BOTTOM_RIGHT`
- active color preset

Behavior:

- settings updates local state immediately
- DataStore persists preference
- `MainActivity` feeds active color into theme
- `MapShellScreen` feeds dock side into `MapScreen`

## Exact behaviors to match

- permanent center crosshair
- bearing box uses device compass, not map bearing
- bearing box `map:` row reflects camera target and zoom
- bearing box DEM elevation refreshes only on idle and only when expanded
- one location button handles permission, recenter, outside-region notice, and mode cycle
- cycle stays `NONE -> TRACKING -> TRACKING_COMPASS -> NONE`
- tracking resets on gesture/manual drift/outside-region/passive failure/permission loss
- active-region gating for follow and new recording entry
- one overlay toggle affects drawing + displayed saved route together
- dock/palette bottom layout varies by activity mode
- dock side is user-configurable and persisted
- tracking chip / freehand chip / connection banner keep same top zones

## Tests to port

Port all Android location/map-chrome tests.
Add more if missing.
Important groups:

- location button policy
- fresh-fix thresholds
- tracking reset rules
- line-tracking chrome behavior
- dock preference persistence
