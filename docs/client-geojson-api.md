# Frontend GeoJSON API

## Auth

All GeoJSON endpoints require a valid authenticated Supabase-backed session.

Client requests should send the bearer access token.

Do not send `user_id` from the client.
The server always uses the authenticated session user ID.

## Base routes

- List docs: `GET /v1/be/geojson/list`
- Create doc: `POST /v1/be/geojson`
- Download doc: `GET /v1/be/geojson/{documentId}`
- Update doc: `PUT /v1/be/geojson/{documentId}`
- Delete/un-sync doc: `DELETE /v1/be/geojson/{documentId}`
- Get publish metadata: `GET /v1/be/geojson/{documentId}/publish`
- Publish/rebuild: `PUT /v1/be/geojson/{documentId}/publish`
- Patch publish metadata: `PATCH /v1/be/geojson/{documentId}/publish`
- Unpublish: `DELETE /v1/be/geojson/{documentId}/publish`
- List published docs: `GET /v1/be/published/geojson`
- Get published doc: `GET /v1/be/published/geojson/{slug}`
- Get published doc GeoJSON: `GET /v1/be/published/geojson/{slug}/geojson`
- Report published doc: `POST /v1/be/published/geojson/{slug}/report`
- Current session user: server-authenticated from the bearer token

## 1) List documents

Use this first to know what documents exist on the server.

### Request

`GET /v1/be/geojson/list`

### Response

```json
{
  "documents": [
    {
      "documentId": "c1cbf967-67ad-4811-b0af-0716813a04f8",
      "name": "My map",
      "version": 3
    }
  ]
}
```

### Notes

- Returns only the current user's documents.
- Ordered by most recently updated first.
- If none exist:

```json
{ "documents": [] }
```

## 2) Download a document

Use this when the list endpoint shows a document is missing locally or has a newer version.

### Request

`GET /v1/be/geojson/{documentId}`

### Response

Raw GeoJSON `FeatureCollection`:

```json
{
  "type": "FeatureCollection",
  "metadata": {
    "canvasName": "My map"
  },
  "features": [
    {
      "type": "Feature",
      "id": "6a9a80ab-f1e8-4180-bc3f-9aa839c2b24d",
      "geometry": {
        "type": "Point",
        "coordinates": [139.7, 35.6]
      },
      "properties": {
        "label": "A"
      }
    }
  ]
}
```

### Notes

- Response content type is `application/geo+json`.
- Only the owner can fetch the document.
- Stored/downloaded metadata does not include `canvasId`.

## 3) Create a document

Use this when saving a brand new local document.

### Request

`POST /v1/be/geojson`

Body must be a GeoJSON `FeatureCollection`.

Required rules:

- do **not** send `metadata.canvasId`
- each feature must have:
    - `type: "Feature"`
    - a string UUID `id`
    - non-null `geometry`
- `metadata.canvasName` is used as the document name
- normalized GeoJSON document size must be within the server limit (currently 250KB)

Example body:

```json
{
  "type": "FeatureCollection",
  "metadata": {
    "canvasName": "My map"
  },
  "features": [
    {
      "type": "Feature",
      "id": "6a9a80ab-f1e8-4180-bc3f-9aa839c2b24d",
      "geometry": {
        "type": "Point",
        "coordinates": [139.7, 35.6]
      },
      "properties": {
        "label": "A"
      }
    }
  ]
}
```

### Response

- status `201`

Body:

```json
{
  "documentId": "c1cbf967-67ad-4811-b0af-0716813a04f8",
  "version": 0,
  "created": true
}
```

### Notes

- The server/database generates the document UUID.
- Store the returned `documentId` in local state.
- The server strips any incoming `metadata.canvasId` before storage.

## 4) Update a document

Use this for an existing server document.

### Request

`PUT /v1/be/geojson/{documentId}`

Body must be a GeoJSON `FeatureCollection`.

Required rules:

- do **not** send `metadata.canvasId`
- each feature must have:
    - `type: "Feature"`
    - a string UUID `id`
    - non-null `geometry`
- `metadata.canvasName` is used as the document name
- normalized GeoJSON document size must be within the server limit (currently 250KB)

### Response

- status `200`

Body:

```json
{
  "documentId": "c1cbf967-67ad-4811-b0af-0716813a04f8",
  "version": 3,
  "created": false
}
```

### Notes

- On update, the server replaces the full document and bumps `version`.
- There is no version conflict check yet.
- The server strips any incoming `metadata.canvasId` before storage.

## 5) Delete/un-sync a document

### Request

`DELETE /v1/be/geojson/{documentId}`

### Response

- status `204`

### Notes

- If the doc has no published version, the private cloud copy is fully deleted.
- If the doc has a published version, the private doc is soft-deleted instead, so the published doc
  stays available.
- While soft-deleted, the private doc disappears from private list/download.
- `PUT /v1/be/geojson/{documentId}` restores the same private doc ID for the same owner.

## 6) Get publish metadata for one private doc

### Request

`GET /v1/be/geojson/{documentId}/publish`

### Response

Returns publish metadata only. No GeoJSON body.

Example:

```json
{
  "id": "7cf74b39-f0bf-4db0-8a46-39312520ad89",
  "sourceDocumentId": "c1cbf967-67ad-4811-b0af-0716813a04f8",
  "sourceVersion": 3,
  "userId": "user123",
  "title": "My published map",
  "description": "Short summary",
  "slug": "my-published-map-a7k92",
  "sizeBytes": 182344,
  "bbox": [139.7, 35.6, 139.9, 35.8],
  "centroid": [139.8, 35.7],
  "visibility": "public",
  "moderationStatus": "active",
  "reportCount": 0,
  "createdAt": "2026-06-15T00:00:00Z",
  "updatedAt": "2026-06-15T00:00:00Z"
}
```

## 7) Publish or rebuild a private doc

### Request

`PUT /v1/be/geojson/{documentId}/publish`

First publish requires:

```json
{
  "title": "My published map",
  "description": "Short summary",
  "visibility": "public"
}
```

Later publish updates can omit the body to just rebuild the stored published snapshot from the
current private doc.

### Response

Create:

- status `201`

Update/rebuild:

- status `200`

Body:

```json
{
  "publishedDocumentId": "7cf74b39-f0bf-4db0-8a46-39312520ad89",
  "sourceDocumentId": "c1cbf967-67ad-4811-b0af-0716813a04f8",
  "sourceVersion": 3,
  "slug": "my-published-map-a7k92",
  "visibility": "public",
  "created": false
}
```

### Notes

- Slug is created on first publish and stays stable.
- Publish stores a snapshot of the current private GeoJSON.

## 8) Patch publish metadata

### Request

`PATCH /v1/be/geojson/{documentId}/publish`

Any subset of fields is allowed:

```json
{
  "title": "Updated title",
  "visibility": "unlisted"
}
```

### Notes

- This only updates publish metadata.
- It does not rebuild the stored published GeoJSON.

## 9) Unpublish

### Request

`DELETE /v1/be/geojson/{documentId}/publish`

### Response

- status `204`

## 10) List published docs

### Request

`GET /v1/be/published/geojson?title=map&bbox=139.7,35.6,139.9,35.8&limit=20&offset=0`

### Response

Returns metadata only:

```json
{
  "documents": [
    {
      "slug": "my-published-map-a7k92",
      "title": "My published map",
      "description": "Short summary",
      "bbox": [139.7, 35.6, 139.9, 35.8],
      "centroid": [139.8, 35.7],
      "createdAt": "2026-06-15T00:00:00Z",
      "updatedAt": "2026-06-15T00:00:00Z"
    }
  ],
  "limit": 20,
  "offset": 0
}
```

### Notes

- Only returns docs with `visibility = public` and active moderation status.
- `limit` defaults to `20` and maxes at `100`.
- `bbox` format is `minLng,minLat,maxLng,maxLat`.

## 11) Get a published doc

### Request

`GET /v1/be/published/geojson/{slug}`

### Response

Returns metadata plus stored GeoJSON snapshot.

## 12) Get published doc GeoJSON only

### Request

`GET /v1/be/published/geojson/{slug}/geojson`

### Response

Returns raw GeoJSON with content type `application/geo+json`.

## 13) Report a published doc

### Request

`POST /v1/be/published/geojson/{slug}/report`

Body:

```json
{
  "reason": "privacy",
  "details": "This appears to expose someone's home location."
}
```

Allowed reasons:

- `spam`
- `offensive`
- `dangerous`
- `privacy`
- `copyright`
- `other`

### Response

```json
{
  "reported": true,
  "updatedExisting": false,
  "moderationStatus": "under_review",
  "reportCount": 2
}
```

## Recommended client sync flow

1. Call `GET /v1/be/geojson/list`
2. Compare server `documentId` + `version` with local state
3. Download docs that are missing or older locally
4. For a new local doc, call `POST /v1/be/geojson`
5. Save the returned `documentId` in local state
6. For later saves, call `PUT /v1/be/geojson/{documentId}`
7. Store returned `version`
8. Call `DELETE /v1/be/geojson/{documentId}` to un-sync from the cloud when needed
9. Publish with `PUT /v1/be/geojson/{documentId}/publish` when the user wants to share

## Errors

- `401` not signed in / session expired
- `400` invalid GeoJSON or invalid UUID
- `404` document not found for this user
- `413` document too large
- `500` server error

## Minimal fetch examples

```ts
const authHeaders = {
  Authorization: `Bearer ${accessToken}`,
};

await fetch('/v1/be/geojson/list', {
  headers: authHeaders,
});

await fetch(`/v1/be/geojson/${documentId}`, {
  headers: authHeaders,
});

const createRes = await fetch('/v1/be/geojson', {
  method: 'POST',
  headers: {
    ...authHeaders,
    'Content-Type': 'application/json',
  },
  body: JSON.stringify(featureCollection),
});
const created = await createRes.json();

await fetch(`/v1/be/geojson/${created.documentId}`, {
  method: 'PUT',
  headers: {
    ...authHeaders,
    'Content-Type': 'application/json',
  },
  body: JSON.stringify(featureCollection),
});

await fetch(`/v1/be/geojson/${created.documentId}`, {
  method: 'DELETE',
  headers: authHeaders,
});

await fetch(`/v1/be/geojson/${created.documentId}/publish`, {
  method: 'PUT',
  headers: {
    ...authHeaders,
    'Content-Type': 'application/json',
  },
  body: JSON.stringify({
    title: 'My published map',
    description: 'Short summary',
    visibility: 'public',
  }),
});

await fetch('/v1/be/published/geojson?limit=20&offset=0', {
  headers: authHeaders,
});
```
