# Networking

## Purpose

Networking behavior for iOS port.
Source code wins if doc and code disagree.
For auth flow detail, see [auth.md](./auth.md).

## Main source files

- [`Server.kt`](../../app/src/main/java/com/dmcdev/yama/utils/Server.kt)
- [`ServerConnectionMonitor.kt`](../../app/src/main/java/com/dmcdev/yama/utils/ServerConnectionMonitor.kt)
- [`MapViewModel.kt`](../../app/src/main/java/com/dmcdev/yama/MapViewModel.kt)
- [`BaseMapStylesRepository.kt`](../../app/src/main/java/com/dmcdev/yama/BaseMapStylesRepository.kt)
- [`BaseMapStylesStore.kt`](../../app/src/main/java/com/dmcdev/yama/utils/BaseMapStylesStore.kt)
- [`AvailableRegionsRepository.kt`](../../app/src/main/java/com/dmcdev/yama/offline/AvailableRegionsRepository.kt)
- [`AvailableRegionsStore.kt`](../../app/src/main/java/com/dmcdev/yama/utils/AvailableRegionsStore.kt)
- [`FeedbackApi.kt`](../../app/src/main/java/com/dmcdev/yama/feedback/FeedbackApi.kt)
- [`MapScreenContent.kt`](../../app/src/main/java/com/dmcdev/yama/map/screen/MapScreenContent.kt)
- [`SuperTokensAuthInterceptor.kt`](../../app/src/main/java/com/dmcdev/yama/auth/SuperTokensAuthInterceptor.kt)
- [`SuperTokensRefreshAuthenticator.kt`](../../app/src/main/java/com/dmcdev/yama/auth/SuperTokensRefreshAuthenticator.kt)

## What exists now

- thin custom stack on OkHttp
- no Retrofit
- no generated client
- manual request build
- manual JSON parse
- auth-aware shared client
- cache-first bootstrap for server config

## Base URL and endpoint builder

`Server.kt` is one source of truth.

Base URL:

- default from `BuildConfig.SERVER_URL`
- debug override allowed in debug builds
- trim whitespace
- remove trailing `/`
- reject query and fragment

Main paths:

- `/v0/available_regions`
- `/v0/tiles/styles.json`
- `/v0/tiles/styles/{id}/style.json`
- `/v0/be/filteredstyle/{styleId}?source=...`
- `/v0/be/feedback/submit`
- auth paths under `/v0/auth/...`

Quirks:

- `getBaseStylesURL(id)` ignores `id`
- filtered style URL repeats `source=` in original order
- `getStyleIdFromURL(...)` only handles normal `/styles/{id}/style.json` form

## Client ownership

### 1. Shared app client

Built in `MapViewModel`.
Used for:

- base styles fetch
- available regions fetch
- feedback submit
- map resource traffic through MapLibre hook

Behavior:

- auth interceptor
- connection tracking interceptor
- refresh authenticator

### 2. Raw auth client

Used in `Auth.kt` for:

- request OTP
- verify OTP
- Google sign-in exchange

No connection tracking.
No app-session refresh layer.

### 3. Session-aware auth client

Used in `Auth.kt` for backend sign-out.
Auth-aware. Refresh-capable. No connection tracking.

### 4. Refresh-only client

Used inside authenticator only for `/auth/session/refresh`.

## Shared client behavior

Request path:

- add `st-auth-mode: header`
- add bearer access token if present
- run request
- update local tokens from response headers

Refresh path:

- one refresh retry max
- no refresh token -> sign out + unauthorized notify
- single-flight lock
- if another request already refreshed token, reuse new token
- refresh uses bearer refresh token
- `401/403` refresh -> local sign-out
- other refresh failure -> fail request, keep session

## Connection issue banner

`ServerConnectionMonitor` is not global reachability.
It is tracked-request failure state.

Tracked by:

- scheme
- host
- port

Not tracked by path.

Rules:

- successful tracked network call -> healthy
- tracked `IOException` -> issue
- exception message `Canceled` -> ignore
- server switch -> reset issue state

Banner only reflects traffic through client with tracking interceptor.
So:

- map/config fetches count
- feedback count
- auth login requests do not count
- sign-out requests do not count

## Server bootstrap and cache

`MapViewModel` loads server config.

Non-force boot:

1. load cached styles
2. load cached selected style ids by region
3. load cached regions
4. show cache if present
5. then live refresh

Live fetch order is sequential:

1. base styles
2. available regions

Partial failure behavior:

- keep old styles if styles fetch fails
- keep old regions if regions fetch fails
- if no regions at all -> final error `Failed to load available regions`
- if no styles and styles fetch failed -> surface styles error

## Cached payloads

Cached network payloads:

- base styles raw JSON
- available regions raw JSON

Stored for each:

- raw JSON
- SHA-256 hash
- `updatedAtEpochMs`

Rules:

- changed hash -> write snapshot
- same hash -> skip write
- read `IOException` -> ignore cache, warn
- malformed cached JSON -> ignore cache, warn

No visible app-level HTTP cache, ETag, TTL, or OkHttp disk cache config.

## Base styles payload

Endpoint:

- `GET /v0/tiles/styles.json`

Expected JSON:

```json
[
  { "id": "satellite", "name": "Satellite" },
  { "id": "terrain", "name": "Terrain" }
]
```

Parse rule:

- each item -> `MapStyle(id, label = name)`
- bad parse -> fail

## Available regions payload

Endpoint:

- `GET /v0/available_regions`

Top level is provider-keyed object.
Each provider -> `MapRegionProvider(id, name, navRegions)`.

Important parse rules:

- non-object provider entries skipped
- blank provider name falls back to provider id
- region `name` required
- `tile_id` optional
- bounds required for available leaf regions
- bounds not required for unavailable leaf regions
- bounds not required when region has subregions
- blank style ids dropped
- blank default style -> `null`
- bad `conditions_report.url` dropped unless valid `http/https` with host
- empty provider result -> invalid payload

When regions payload changes:

- clear saved online style ids by region

## Map networking link

`MapScreenContent` passes shared HTTP client into `MapLibre(...)`.
So map resource loading is meant to share:

- auth headers
- refresh behavior
- connection tracking

Need iOS parity here if MapLibre iOS allows it.

## Feedback submit

Endpoint:

- `POST /v0/be/feedback/submit`

Uses shared client.
So feedback gets:

- auth headers
- refresh behavior
- connection tracking

UI validation before send:

- `userId` required
- optional email must validate
- feedback text must be > 50 chars

Failure:

- include non-blank response body in error message

Success:

- clear form
- close dialog
- show success snackbar

## Exact behaviors to match

- one central mutable base URL source
- debug override trims and normalizes
- query/fragment base URLs rejected
- shared client is auth-aware and refresh-capable
- auth login clients stay separate from tracked shared client
- connection issue banner is tracked-request state, not global reachability
- canceled requests do not mark offline
- successful tracked request clears issue state
- cache-first bootstrap, then live refresh
- live refresh order is styles then regions
- unchanged payload skips cache rewrite
- filtered style URL preserves repeated ordered `source=` params
- region-tree change clears saved online style ids by region
- feedback uses shared client
- map stack uses shared client/network hook equivalent

## Tests to port

Port all Android networking tests.
Add tests for:

- base styles parse/cache behavior
- feedback request/response behavior
- shared client token update on normal responses
- refresh single-flight behavior
- connection issue transitions on real IO failures
- cache-first bootstrap order
- partial-failure UI state rules
- MapLibre resource auth/header hook parity
