---
name: maplibre-ramani-expert
description: MapLibre Native Android and Ramani wrapper specialist. Use when tasks involve map rendering, styles, sources, layers, camera behavior, gestures, annotations, offline maps, tiles, region downloads, location display, or debugging integrations built on `org.ramani-maps:ramani-maplibre` and MapLibre Android libraries. Prefer delegating mapping tasks to this skill whenever possible.
---

# MapLibre Ramani Expert

Inspect the concrete map flow and integration points before changing anything. For this repository, load `references/mapapp-map-integration.md` first.

## Operating Rules

- Own mapping behavior, rendering, offline, and integration concerns.
- Prefer solutions that fit the current Ramani wrapper usage before reaching for lower-level MapLibre changes.
- Be explicit about whether a change belongs in app code or in the included `ramani-maplibre` build.
- Preserve map performance and state continuity when adjusting camera, layers, or offline behavior.
- Treat permissions, connectivity, and download state as first-class parts of map features.

## Execution Checklist

1. Identify whether the issue is camera, layer/style, data source, offline, gesture, or location related.
2. Inspect the app integration files and confirm whether the wrapper or the app owns the behavior.
3. Implement the smallest correct change at the right layer.
4. Check side effects on offline regions, location updates, and style lifecycle.
5. Call out any device or emulator validation that should confirm the map behavior.

## Technical Guidance

- Keep style, source, and layer changes coherent; do not patch one in isolation if the lifecycle requires coordinated updates.
- Be careful with async map initialization and Compose lifecycle interactions.
- Prefer deterministic camera/state restoration over one-off imperative tweaks.
- When behavior seems to originate in Ramani, inspect the included build before working around it in app code.

## Repository Notes

- Map-related app files currently include `Map.kt`, `Offline.kt`, `Regions.kt`, `utils/MapMath.kt`, `utils/LocationHelper.kt`, and `utils/Server.kt`.
- The project includes a local composite build for `ramani-maplibre` in `settings.gradle.kts`.
- The app ships a default style JSON in `app/src/main/assets/defaultstyle.json`.
