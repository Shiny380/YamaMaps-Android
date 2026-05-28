# Yama iOS Port Overview

## Purpose

Start here. High-level parity scope and main replacement decisions for native iOS SwiftUI port.

## Doc Index

- [guidelines.md](./guidelines.md)
- [agent-breakdown.md](./agent-breakdown.md)
- [implementation-order.md](./implementation-order.md)
- [auth.md](./auth.md)
- [networking.md](./networking.md)
- [map-core.md](./map-core.md)
- [map-core-flows.md](./map-core-flows.md)
- [offline-regions.md](./offline-regions.md)
- [offline-regions-flows.md](./offline-regions-flows.md)
- [recording.md](./recording.md)
- [recording-flows.md](./recording-flows.md)
- [canvases.md](./canvases.md)
- [canvases-gesture-hit-testing.md](./canvases-gesture-hit-testing.md)
- [canvases-shape-geometry-edit-handles.md](./canvases-shape-geometry-edit-handles.md)
- [canvases-line-tracking-selected-drawing-stats-elevation.md](./canvases-line-tracking-selected-drawing-stats-elevation.md)
- [canvases-session-region-drafts.md](./canvases-session-region-drafts.md)
- [canvases-library-reopen-cross-region-navigation.md](./canvases-library-reopen-cross-region-navigation.md)
- [canvases-geojson-gpx-import-export.md](./canvases-geojson-gpx-import-export.md)
- [library-file-interop.md](./library-file-interop.md)
- [location-and-map-chrome.md](./location-and-map-chrome.md)
- [layer-settings-and-style-policy.md](./layer-settings-and-style-policy.md)
- [settings-and-onboarding.md](./settings-and-onboarding.md)

## Port Goal

Build native iOS SwiftUI Yama with parity for:

- auth
- maps and offline regions
- recording
- canvases/drawing
- library and file interop
- settings and onboarding

## Parity Areas

1. **Auth**
   - SuperTokens login
   - Google OIDC
   - email OTP
   - secure token storage
   - logout/session clear

2. **Networking**
   - auth headers
   - refresh
   - unauthorized handling
   - shared protected API client

3. **Online regions/maps**
   - fetch regions and styles
   - hierarchical browse
   - open region on map

4. **Map core**
   - local/custom MapLibre build
   - SwiftUI map embed
   - styles, sources, layers
   - Android behavior parity

5. **Offline regions**
   - select area
   - create, progress, rename, delete
   - open offline region

6. **Recording**
   - live GPS capture
   - background-safe recording
   - permissions
   - stats, save, reopen

7. **Canvases/drawing**
   - tools and editing
   - shapes, freehand, erase, select
   - measurement/stats
   - saved notes/metadata

8. **Library/files**
   - recordings library
   - canvases library
   - import GPX/GeoJSON
   - export GPX/GeoJSON
   - open external files

9. **Settings/onboarding**
   - account/logout
   - UI/theme prefs
   - action dock position
   - intro reset
   - feedback

10. **Map chrome/location/layers**
   - top info box, route status, map actions
   - location display, recenter/follow, freshness
   - layer visibility, opacity, exclusivity
   - persisted layer overrides

## Replacement Shortlist

### Third-party / external

1. **MapLibre Native for iOS + SwiftUI wrapper**
   - replaces `org.ramani-maps:ramani-maplibre`
   - replaces `org.maplibre.gl:android-plugin-offline-v9`

2. **Google Sign-In for iOS**
   - replaces `com.google.android.gms:play-services-auth`
   - replaces `com.google.android.libraries.identity.googleid`

3. **Chart / graph library**
   - replaces `com.patrykandpatrick.vico`

4. **HTTP client**
   - replaces `com.squareup.okhttp3:okhttp`

5. **GPX parsing/writing**
   - replaces `io.jenetics:jpx`

6. **XML parsing**
   - replaces `com.fasterxml.woodstox:woodstox-core`
   - replaces `javax.xml.stream:stax-api`

7. **JSON serialization**
   - replaces `com.google.code.gson:gson`

8. **SuperTokens direct HTTP integration**
   - keep direct API approach

### Core / native / platform

Use native iOS choices for:

- UI shell and navigation
- location and background location
- secure storage
- preferences and local persistence
