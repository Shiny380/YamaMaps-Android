# Layer Settings and Style Policy

## Purpose

Style and layer behavior for iOS port.
Code wins if doc and code fight.
Related:
- [map-core.md](./map-core.md)
- [map-core-flows.md](./map-core-flows.md)
- [offline-regions.md](./offline-regions.md)
- [networking.md](./networking.md)

## Main source files

- [`MapStylePolicy.kt`](../../app/src/main/java/com/dmcdev/yama/MapStylePolicy.kt)
- [`MapStyleModels.kt`](../../app/src/main/java/com/dmcdev/yama/MapStyleModels.kt)
- [`MapSessionModels.kt`](../../app/src/main/java/com/dmcdev/yama/map/model/MapSessionModels.kt)
- [`MapLayerRuntime.kt`](../../app/src/main/java/com/dmcdev/yama/map/layer/MapLayerRuntime.kt)
- [`MapScreenLayerController.kt`](../../app/src/main/java/com/dmcdev/yama/map/layer/MapScreenLayerController.kt)
- [`MapLayerUi.kt`](../../app/src/main/java/com/dmcdev/yama/map/layer/MapLayerUi.kt)
- [`MapScreenStyleLoader.kt`](../../app/src/main/java/com/dmcdev/yama/map/screen/MapScreenStyleLoader.kt)
- [`MapScreenComposition.kt`](../../app/src/main/java/com/dmcdev/yama/map/screen/MapScreenComposition.kt)
- [`MapScreenContent.kt`](../../app/src/main/java/com/dmcdev/yama/map/screen/MapScreenContent.kt)
- [`MapScreenEventBuilder.kt`](../../app/src/main/java/com/dmcdev/yama/map/screen/MapScreenEventBuilder.kt)
- [`MapScreenRouteActions.kt`](../../app/src/main/java/com/dmcdev/yama/map/screen/MapScreenRouteActions.kt)
- [`MapViewModel.kt`](../../app/src/main/java/com/dmcdev/yama/MapViewModel.kt)
- [`MapSessionStore.kt`](../../app/src/main/java/com/dmcdev/yama/utils/MapSessionStore.kt)
- [`BaseMapStylesRepository.kt`](../../app/src/main/java/com/dmcdev/yama/BaseMapStylesRepository.kt)
- [`BaseMapStylesStore.kt`](../../app/src/main/java/com/dmcdev/yama/utils/BaseMapStylesStore.kt)
- [`StyleLegend.kt`](../../app/src/main/java/com/dmcdev/yama/StyleLegend.kt)
- [`defaultstyle.json`](../../app/src/main/assets/defaultstyle.json)

## Core models

Main models:

- `MapStyle`
- `TileSource`
- `LayerGroup`
- `StyleStateBucket`
- `LayerGroupOverride`
- `ResolvedStyleSelection`

Important rule:

- keep separate online and offline style buckets
- style is not one global slot

## Default bundled style

Default fallback:

- `asset://defaultstyle.json`

It is minimal:

- id/name `default` / `Default`
- one vector source
- one background layer
- no app `layer-groups`

This is safe fallback, not full real style.

## Online style selection

Base styles come from backend styles list.
Region payload may constrain styles with:

- `available_styles`
- `default_style`

Online selection priority:

1. saved preferred style if still legal
2. region default style if legal
3. first allowed region style that exists globally
4. first global style
5. else none

Visible base-style picker list is filtered to region-allowed styles and keeps region order.

## Offline style selection

Offline mode does not expose normal online style switching.

Offline selection:

- `styleUri` = pack `styleURL`, else default asset style
- `styleId` = metadata `style_id`, else parse from canonical style URL, else none

Important rule:

- metadata `style_id` wins
- needed because filtered style URLs may not reveal canonical style id

## Style state bucket

Bucket keeps:

- `selectedStyleId`
- `requestedStyleUri`
- `loadedStyleUri`
- `loadedStyleJson`
- parsed tile settings
- parsed layer groups

Important rule:

- requested style != loaded style
- if requested URI changes, clear loaded JSON and parsed runtime data

## Style load lifecycle

On style loaded:

1. read loaded URI
2. ignore callback if URI stale vs current requested URI
3. read style JSON
4. skip custom parse for default asset style
5. parse tile sources + layer groups for other styles
6. resolve `rasterDemSourceId`
7. resolve effective style id
8. build override key
9. merge persisted overrides
10. write loaded result into active bucket
11. apply merged layer settings to live map

Important rule:

- stale style callback guard is required behavior

## Custom style JSON contract

App expects nonstandard top-level section:

- `layer-groups`

Each group has:

- `label`
- `layers`
- optional `avoid_overlap`

Android also parses source metadata:

- source id
- label
- type
- raster flag
- legend
- provider from `source.metadata.provider`

Layer runtime rules:

- raster source with >1 raster layer -> throw
- groups with no resolved layers -> drop
- unused non-DEM sources -> drop
- `raster-dem` sources kept even without visible layers

Important rule:

- if iOS loses `layer-groups`, layer UI/runtime parity breaks

## Live layer apply

Layer changes patch live map by concrete layer id:

- raster opacity
- visibility

This happens after style load and after each user change.

## Layer sheet behavior

Sheet behavior:

- modal bottom sheet
- `Base Maps` first
- `Layers` second
- normal groups first
- `avoidOverlap` groups after divider
- `Allow layering` checkbox only when overlap groups exist
- each group can expand/collapse
- expanded group shows opacity slider `0.0..1.0`, `steps = 20`

Offline mode:

- style radios still visible
- base-map selection disabled

## Exclusive layer policy

Rules when `allowLayering == false`:

- normal groups act like checkboxes
- overlap groups act like radio choices
- selecting one visible overlap group hides other visible overlap groups

Rules when `allowLayering == true`:

- overlap groups act like independent checkboxes

When turning layering off:

- normalize overlap groups
- first visible overlap group stays visible
- rest hidden

## Update / persist / apply flow

Visibility or opacity change does:

1. update active style bucket in memory
2. persist override in `MapViewModel`
3. apply change to live map now

Base-map change in online mode does:

1. resolve legal online style
2. update requested online style bucket
3. persist preferred style id for region
4. next style-load cycle rebuilds parsed runtime state

Sheet dismiss still reapplies current settings defensively.

## Persistence scope

Layer persistence is not global.

Override key:

- `<mapOpenKey>|<styleId-or-styleUri>`

Map-open key examples:

- `online:<regionId>`
- `offline:<offlineMetadata.regionId or offlineRegion.id>`

Implications:

- same region + different style can remember different layer state
- online and offline do not share override namespace
- style URI fallback matters when no style id exists

Persisted values include:

- group visibility/opacity overrides
- `allowLayering` by override key
- selected online style id by region

When available-regions payload changes:

- clear saved online style ids by region

## Legend and logo policy

Current visible layer groups determine visible layer ids.
Visible layer ids determine visible sources.

Rules:

- first visible source legend shows in top-left overlay
- Mapbox logo shows if any visible source has `provider == "mapbox"`

Important rule:

- legend/logo depend on current visibility state, not raw style alone

## Offline download interaction

Offline create depends on current style/layer runtime.

Default selected offline sources come from:

1. visible layer groups mapped back to tile sources by layer id
2. fallback token matching between group names and source names

Visible user offline pack uses:

- filtered style URL with repeated selected `source=` params

Hidden default offline pack uses:

- canonical online style URL

Offline metadata written includes:

- `style_id`
- `selected_source_ids`
- other offline identity fields

Important rule:

- current visible layer state shapes offline download content

## Exact behaviors to match

- separate online/offline style buckets
- requested vs loaded style state split
- stale style-load callback guard
- app-owned `layer-groups` contract
- live apply by concrete layer id
- offline mode disables base-style switching
- overlap groups + `allowLayering` semantics stay exact
- overrides scoped by map-open key + style identity
- legend/logo depend on visible current sources
- default offline source selection comes from visible layer state
- visible offline pack uses filtered style URL
- hidden default offline pack uses canonical style URL
- metadata `style_id` preserved for offline packs

## Tests to port

Port all Android style/layer tests.
Add more if missing.
Important groups:

- online style resolution order
- offline `style_id` preference
- loaded-state reset on requested-style change
- stale style callback ignore
- exclusive layer normalization
- raster-dem source retention
- provider parsing for Mapbox logo
- default offline source selection from visible groups
