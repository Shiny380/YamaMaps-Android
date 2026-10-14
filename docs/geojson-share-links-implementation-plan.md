# GeoJSON Share Links — Android Implementation Handoff

## Purpose

Implement the remaining **link-based GeoJSON document sharing** on Android.

Direct user/member sharing is already implemented on `feature/doc-share`:
- owner/member roster
- viewer/editor/manager permissions
- add/update/remove members
- leave shared plan
- shared-plan library filters and indicators
- viewer read-only behavior
- save-a-copy
- collaborative version conflicts / `If-Match`
- transient/cloud-only shared-plan handling

This document is specifically for **share links**. Share links must remain a separate access mechanism from direct membership.

Baseline when this plan was written:
- Android branch: `feature/doc-share` @ `99e22c8e7f595c41753c50b2ac1f3c85721a6e12`
- Server branch: `feature/doc-share` @ `a2029e2994608e35a402c06818e249af240a846b`

Always rebase/check the latest branch before implementation.

---

## Product decisions — do not reinterpret

### Direct membership and link access are separate

A direct member is stored server-side in `geojson_document_members`.

A link grant is stored server-side in `geojson_document_share_links`.

Opening a share link must **not** create a permanent document member.

Do not add a "claim link" API and do not convert link users into members.

### Link revocation/expiry must revoke all users relying on that link

The token remains the authority for link access.

If a link is revoked or expires:
- all users relying only on that token lose access
- directly-added members are unaffected
- the Android client must stop treating that link-backed plan as remotely accessible after the server confirms the token no longer works

### Remember link-backed plans locally

After a valid share link is opened, remember it so it appears in the existing **Shared** plan library.

Keep this simple:
- reuse the existing saved-canvas/cloud persistence
- add an optional `shareToken` to the existing cloud state
- do **not** introduce a new Room DB/table/bookmark subsystem unless current architecture absolutely forces it

The token is not considered sensitive for this product. Store it using the same local JSON/persistence mechanism already used for saved-canvas cloud metadata.

### Public share URL

Use this canonical format unless the web/deployment team changes it before implementation:

```text
https://yamamaps.com/share/plan/<document-id>?token=<share-token>
```

Example:

```text
https://yamamaps.com/share/plan/123e4567-e89b-12d3-a456-426614174000?token=AbCd...
```

The website domain is intentional. Do not share an `api.yamamaps.com` URL.

---

# Backend contract

The backend support already exists. No schema change should be required for this frontend work.

## Authentication

Share-link document access currently still requires a logged-in Yama user.

Although the router uses non-strict auth middleware for document GETs, the GeoJSON handlers call `RequirePrincipal`. Therefore:
- an unauthenticated link recipient must sign in first
- preserve the pending deep link across the sign-in/root-navigation transition
- after sign-in, continue opening the link automatically

Do not assume anonymous token access works.

## Share-link management endpoints

Only document owners/managers can manage share links.

### List links

```http
GET /geojson/{document_id}/share-links
Authorization: ...
```

Response shape:

```json
{
  "shareLinks": [
    {
      "id": "uuid",
      "name": "Family trip",
      "token": "<plaintext-token>",
      "permission": "viewer",
      "expiresAt": "2026-10-02T00:00:00Z",
      "createdBy": "uuid",
      "createdAt": "2026-09-25T00:00:00Z"
    }
  ]
}
```

`expiresAt` and `createdBy` may be null.

Valid permissions for links are only:
- `viewer`
- `editor`

There is no link `manager` permission.

### Create link

```http
POST /geojson/{document_id}/share-links
Authorization: ...
Content-Type: application/json
```

Request:

```json
{
  "name": "Family trip",
  "permission": "viewer",
  "expiresAt": null
}
```

or an ISO-8601 future timestamp.

Response:

```json
{
  "id": "uuid",
  "name": "Family trip",
  "token": "<plaintext-token>",
  "permission": "viewer",
  "expiresAt": null,
  "createdBy": "uuid",
  "createdAt": "2026-09-25T00:00:00Z"
}
```

The plaintext token is returned both when the link is created and when active links are listed, so any listed link can be reconstructed and copied/shared later.

### Edit link

```http
PATCH /geojson/{document_id}/share-links/{link_id}
Authorization: ...
Content-Type: application/json
```

PATCH can update `name`, `expiresAt`, or both. Permission is not editable. Sending `"expiresAt": null` removes expiry; omitted fields remain unchanged. The current app edit flow sends the current name and expiry together and replaces the local row with the complete object returned by the server.

### Revoke link

```http
DELETE /geojson/{document_id}/share-links/{link_id}
Authorization: ...
```

Success: `204 No Content`.

## Using a link token

The server accepts:

```http
X-GeoJSON-Share-Token: <token>
```

on token-aware document operations.

### Read metadata/document

```http
GET /geojson/{document_id}
X-GeoJSON-Share-Token: <token>
Authorization: ...
```

This is the preferred call when opening/validating a remembered link because it returns document metadata, effective permission and GeoJSON.

### GeoJSON-only download

```http
GET /geojson/{document_id}/geojson
X-GeoJSON-Share-Token: <token>
Authorization: ...
```

### Editor write

```http
PUT /geojson/{document_id}
X-GeoJSON-Share-Token: <token>
If-Match: "<version>"
Authorization: ...
Content-Type: application/geo+json
```

The existing optimistic-concurrency behavior remains in force.

### Operations that are NOT link-authorized

Do not assume a token authorizes:
- member roster management
- share-link management
- publishing
- deleting the remote document

Link permission is only viewer/editor.

The current member/share-link management endpoints intentionally require direct manager/owner access.

## Effective permission

The server resolves permission across direct access and link access.

Conceptually:
- owner/direct manager => manager
- direct editor or editor link => editor
- otherwise viewer

A user may have both direct membership and a link token.

Do not create duplicate local plans for the same document.

---

# Android architecture changes

## 1. Extend cloud state with optional share token

Primary files to review:
- `app/src/main/java/com/dmcdev/yama/draw/CanvasCloudModels.kt`
- `app/src/main/java/com/dmcdev/yama/draw/CanvasPersistence.kt`
- `app/src/main/java/com/dmcdev/yama/draw/cloud/GeoJsonSharingModels.kt`

Add:

```kotlin
shareToken: String? = null
```

to the existing saved-canvas cloud state and stored cloud state.

Persist it alongside:
- `cloudDocumentId`
- `ownerUserId`
- `permission`
- `cloudVersion`

Backward compatibility:
- missing field => null
- no migration framework is needed if current JSON persistence already tolerates absent optional fields

Meaning:
- `shareToken == null`: normal owned/direct-member access
- `shareToken != null`: this local canvas may rely on link access

Do not add a separate access-source enum initially unless implementation becomes clearer with one. The token itself is enough to distinguish the special reconciliation path.

## 2. Extend cloud API methods with optional token

Primary file:
- `app/src/main/java/com/dmcdev/yama/draw/cloud/GeoJsonCloudApi.kt`

Add a single reusable helper that conditionally adds:

```http
X-GeoJSON-Share-Token
```

Avoid duplicating header logic.

Required token-aware calls:
- get full private document/detail
- GeoJSON download
- update private document

Recommended interface shape:

```kotlin
suspend fun getPrivateDocument(
    documentId: String,
    shareToken: String? = null,
): GeoJsonPrivateDocumentDetail

suspend fun downloadPrivateDocument(
    documentId: String,
    shareToken: String? = null,
): String

suspend fun updatePrivateDocument(
    documentId: String,
    geoJson: String,
    expectedVersion: Int?,
    shareToken: String? = null,
): GeoJsonPrivateDocumentUpsertResponse
```

Do not add the token to delete/publish/member-management calls.

If the code already has a generic request-header abstraction, use it.

## 3. Add share-link API models and methods

Recommended location:
- keep near existing `GeoJsonSharingModels.kt` / `GeoJsonCloudApi.kt`

Models:

```kotlin
data class GeoJsonDocumentShareLink(
    val id: String,
    val name: String,
    val token: String,
    val permission: GeoJsonDocumentPermission, // validate viewer/editor only
    val expiresAt: String?,
    val createdBy: String?,
    val createdAt: String,
)
```

Add data-source methods:
- `listDocumentShareLinks(documentId)`
- `createDocumentShareLink(documentId, name, permission, expiresAt)`
- `patchDocumentShareLink(documentId, linkId, name, expiresAt)`
- `revokeDocumentShareLink(documentId, linkId)`

Add URL builders beside the current members/publish GeoJSON URL helpers.

Tests:
- parser with null expiry
- create response includes token
- list response requires and returns token
- viewer/editor accepted
- manager rejected for link model/request construction

---

# Share-link management UX

Primary existing UI:
- `app/src/main/java/com/dmcdev/yama/draw/savedplan/DocumentSharingUi.kt`

Only show link management to users who can already manage sharing:
- owner
- direct manager

Do not show it to viewer/editor link-only users.

Add a **Share links** subsection beneath member management.

Suggested initial UX:

```text
Sharing
  [member rows]

  Add

Sharing
  Direct
    [member rows]
    Add

  Link
    Family trip
    Viewer · No expiry · [overflow: Copy / Share / Edit / Revoke]

    Joey - Japan trip
    Editor · Expires 2 Oct · [overflow: Copy / Share / Edit / Revoke]
    Create link
```

Keep it compact.

## Create-link flow

Use a focused Compose dialog.

Fields:
- permission radio:
  - Viewer (default)
  - Editor
- expiry radio:
  - No expiry (default)
  - 1 day
  - 7 days
  - Custom date

Custom expiry uses a date picker and sends the selected local date as an end-of-day timestamp.

When confirmed:
1. POST link
2. receive plaintext token
3. build canonical URL
4. show result dialog:
   - Copy link
   - Share link
   - Done

Use Android native sharing:
- `Intent.ACTION_SEND`
- MIME `text/plain`
- shared text = canonical URL

Use clipboard manager for Copy.

After creation:
- keep the immediate result dialog for Copy / Share / Done
- refresh listed links
- listed links remain copyable/shareable later because GET returns their token

## Revoke

Existing link rows show name plus permission/expiry and expose Copy link, Share link, Edit and Revoke from a compact overflow menu.

Recommended:
- confirmation dialog
- DELETE endpoint
- remove/refresh row after success

Revocation affects every recipient using that token.

---

# Incoming Android App Link

## Manifest

Current `AndroidManifest.xml` handles GPX/GeoJSON files but not web app links.

Add an App Link intent filter to `.MainActivity`:

- action VIEW
- DEFAULT
- BROWSABLE
- `android:autoVerify="true"`
- scheme `https`
- host `yamamaps.com`
- path prefix `/share/plan/`

Do not use the API hostname.

## Website dependency

The web/deployment team must host:

```text
https://yamamaps.com/.well-known/assetlinks.json
```

with the production Android package and signing certificate SHA-256 fingerprint.

If debug App Link testing is required, include the debug fingerprint only in non-production/test deployment or deliberately include it in the association file.

The website must also serve:

```text
/share/plan/<document-id>?token=<token>
```

as a human-friendly fallback when the app is not installed, with links to Play Store / App Store.

The app team does not need backend Go changes for this route if the website handles it.

## MainActivity handling

Primary file:
- `app/src/main/java/com/dmcdev/yama/MainActivity.kt`

Handle both:
- cold start `intent.data`
- warm-running app `onNewIntent()`

Parse only the canonical route:
- HTTPS
- host exactly `yamamaps.com`
- path `/share/plan/{uuid}`
- non-empty `token` query parameter

Reject malformed inputs without crashing.

Create a small typed model:

```kotlin
data class PendingGeoJsonShareLink(
    val documentId: String,
    val token: String,
)
```

Keep parsing in a pure/testable helper, not directly embedded in Compose/UI logic.

---

# Authentication handoff

Because the backend requires a principal:
- if user is already signed in => open immediately
- if signed out => retain pending link, start/allow existing auth flow, then consume it after authenticated app state becomes available

Prefer the simplest existing state mechanism.

Requirements:
- survive normal root recomposition/auth navigation
- ideally survive Activity recreation while login is occurring

Using existing saved state/preferences is acceptable. No special encrypted storage is needed.

Consume/clear the pending link only after:
- successfully converting it into a remembered local link-backed plan, or
- user explicitly dismisses an unrecoverable invalid-link error

Do not lose the link merely because the sign-in screen was shown.

---

# Opening and remembering a link-backed plan

## Core rule

A valid opened link should become a normal locally-persisted `SavedCanvas` tied to the remote document, not an independent copy.

Populate:
- remote document ID
- version
- size
- owner user ID
- effective permission returned by backend
- `shareToken`
- drawings/content
- sync state appropriate to current architecture

This makes it naturally:
- available offline
- visible in Library
- included by existing `Shared` filter because owner != current user
- editable only when permission is editor
- compatible with existing conflict handling

Do not create a second local row if the document is already present.

## Existing local document cases

When opening a link:

### Existing local record already has same document ID
Update/reuse that record.

If it is already a direct membership/owned record:
- do not duplicate
- the token may temporarily grant a higher effective permission
- preserve token only if useful for the effective access path

### Document also appears in `GET /geojson/list`
That means current user has direct owner/member access too.

Preferred behavior:
- one local canvas only
- direct and link access can coexist
- if token later fails, fall back to direct access instead of deleting the local plan
- if direct access alone is sufficient, token can be cleared during reconciliation

Keep implementation deterministic and document the chosen precedence in tests.

---

# Library and reconciliation behavior

This is the most important non-UI work.

Current `GET /geojson/list` only represents:
- owned docs
- direct member docs

It does **not** include link-only docs.

Therefore existing reconciliation must not interpret a link-backed local canvas missing from `/geojson/list` as a deleted remote document.

Primary file:
- `app/src/main/java/com/dmcdev/yama/draw/cloud/GeoJsonSyncCoordinator.kt`

## Reconciliation algorithm

Build the normal direct-access remote list first.

For every persisted local cloud-linked canvas:

### A. No share token
Use current reconciliation unchanged.

### B. Has share token and same document exists in direct list
- direct access exists
- optionally validate token if it is being used for elevated editor access
- merge to one record
- if token is invalid but direct access works:
  - clear `shareToken`
  - use direct-list permission/version
  - keep plan

### C. Has share token and document is absent from direct list
Validate individually:

```http
GET /geojson/{id}
X-GeoJSON-Share-Token: token
```

If success:
- update owner/permission/version/metadata
- download/replace content according to existing remote-version logic
- viewer remains read-only
- editor follows existing sync/conflict rules

If network unavailable:
- retain cached canvas
- retain token
- behave offline
- do not infer revocation

If server definitively rejects link access (currently expected as not-found/access failure):
- link is expired, revoked, invalid, or document deleted
- remove the link-backed remote relationship from Shared
- do not silently turn it into an independent owned copy
- if currently open, exit/dismiss that remote plan and show:
  - "This share link has expired or been revoked."
- a future recovery UX for dirty unsynced edits is out of scope; do not add major complexity unless implementation reveals an existing easy save-copy path

The app is offline-first, so revocation cannot be instantaneous while the device is offline. It becomes authoritative once a server validation occurs.

## Writes

For a link-backed editor:
- always send `shareToken`
- always send current `If-Match`
- existing 409 conflict handling remains unchanged

For a viewer:
- never upload
- keep existing read-only/edit guards
- Save a copy remains available as an independent owned local plan

## Local deletion

Deleting/removing a remembered link-backed plan locally:
- removes the local cache/bookmark
- does not revoke the server link
- does not delete the remote document

Only owners/managers can revoke the actual link from Share Links UI.

---

# Info-sheet behavior for link-only recipients

A link-only recipient cannot call member/share-link management endpoints.

Therefore do not show the existing roster-management Sharing section merely because `ownerUserId != currentUserId`.

For a link-only plan, show a lightweight access summary instead, e.g.:

```text
Shared via link
Viewer
```

or Editor.

Allowed actions:
- Save a copy
- remove local copy/bookmark

Do not attempt:
- GET members
- manage members
- manage links
- publish

If the same user also has direct membership, normal member Sharing UI may still be shown based on direct access.

Introduce a small capability helper rather than scattering `shareToken != null` conditions through Compose.

---

# Error handling

Add user-facing handling for:

### Invalid/malformed public URL
"Invalid share link."

### Not signed in
Route through auth; do not show backend 401 directly.

### Revoked/expired/deleted
"This share link has expired or been revoked."

The backend intentionally does not need to reveal which one.

### Viewer attempts edit
Use existing read-only behavior.

### Editor conflict
Use existing conflict workflow.

### Offline validation
Keep cached link-backed plan available offline. Do not classify network errors as revocation.

---

# Tests

## Pure/unit tests

Add tests for:

### URL parser
- valid canonical link
- missing token
- missing document ID
- wrong host
- wrong scheme
- wrong path
- extra unrelated query fields do not break parsing

### persistence
- `shareToken` round-trip
- old records without token still decode

### API
- GET detail attaches token
- GET GeoJSON attaches token
- PUT attaches token + If-Match
- normal direct calls omit token
- share-link list/create/patch/revoke paths and bodies
- create/list responses include required name and token
- PATCH supports null and future non-null expiry
- name validation enforces 1-50 characters
- unified share-link parser requires token for both list and create responses

### reconciliation
- link-only doc absent from `/list` is individually validated, not removed
- offline validation retains local canvas
- confirmed invalid token removes link-backed access
- token invalid + direct membership present falls back to direct access
- viewer link never uploads
- editor link writes with token and If-Match
- link-backed doc appears once, not duplicated

### capabilities
- link-only user cannot manage members/share links/publish
- direct manager can

## UI tests / manual verification

- owner creates viewer link and native Shares it
- owner creates editor link
- manager can create/revoke links
- direct editor/viewer cannot manage links
- link opens cold app
- link opens warm app
- signed-out link survives login and opens afterward
- viewer link opens read-only
- editor link edits/syncs
- link-backed plan appears under Shared after relaunch
- plan works from cache offline
- revoking link removes access after next online refresh
- direct member remains accessible when an unrelated link is revoked
- local deletion does not revoke link
- existing link row can Copy/Share using the token returned by the list endpoint

---

# Website / deployment handoff

This is required for a complete feature but may be owned by another repository/team.

Implement:

1. `https://yamamaps.com/share/plan/<document-id>?token=<token>`
   - simple Yama-branded landing page
   - explain that a plan was shared
   - offer store links if app not installed
   - ideally provide an "Open in Yama" action

2. `https://yamamaps.com/.well-known/assetlinks.json`
   - Android application ID
   - production signing SHA-256 fingerprint

The landing page must preserve the full share URL/token when opening/installing where practical.

Do not put the Go API hostname in user-facing share links.

---

# Recommended implementation order

1. Add share-link network models/endpoints + tests.
2. Add `shareToken` to saved cloud state/persistence + tests.
3. Add token-aware document GET/download/PUT + tests.
4. Add reconciliation path for remembered link-backed plans.
5. Add link-only capability/access-summary behavior.
6. Add incoming App Link parser + MainActivity handling.
7. Add pending-link-through-auth flow.
8. Add create/list/revoke UI to current Sharing section.
9. Add Copy/native Share result UI.
10. Add manifest App Link configuration.
11. Coordinate `assetlinks.json` + website fallback.
12. Run full unit tests, compile, lint, and manual cold/warm/offline scenarios.

---

# Definition of done

The feature is complete when:

- owner/manager can create viewer/editor links
- created URL can be copied/shared
- active links can be listed and revoked
- recipient can tap URL and reach Yama
- signed-out recipient resumes link after authentication
- valid link opens the correct remote plan
- opened link remains in Shared across relaunch
- link-backed plan works from local cache offline
- viewer cannot edit remote
- editor sync uses token + If-Match
- revocation/expiry removes remote access for all token-only users after online validation
- direct membership remains independent of link revocation
- no link opening creates a `geojson_document_members` row
- no duplicate library item is created for the same document
- existing direct-member sharing functionality still passes all tests
