package com.dmcdev.yama.draw.cloud

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GeoJsonCloudModelsTest {
    @Test
    fun parseGeoJsonPrivateDocumentListResponse_readsDocuments() {
        val response = parseGeoJsonPrivateDocumentListResponse(
            """
                {
                  "documents": [
                    {
                      "documentId": "doc-1",
                      "ownerUserId": "user-1",
                      "name": "Ridge survey",
                      "version": 3,
                      "permission": "manager",
                      "restrictions": ["copy", "future-capability"],
                      "sizeBytes": 12345,
                      "created_at": "2026-06-15T00:00:00Z",
                      "updated_at": "2026-06-15T01:00:00Z",
                      "publishedSlug": "ridge-survey-a1",
                      "bbox": [147.0, -37.0, 149.0, -35.0],
                      "centroid": [148.0, -36.0]
                    },
                    {
                      "documentId": "doc-2",
                      "ownerUserId": "user-9",
                      "name": "Creek survey",
                      "version": 4,
                      "permission": "viewer",
                      "sizeBytes": 67890,
                      "publishedSlug": null
                    }
                  ]
                }
            """.trimIndent(),
        )

        assertEquals(2, response.documents.size)
        assertEquals("doc-1", response.documents.first().documentId)
        assertEquals("user-1", response.documents.first().ownerUserId)
        assertEquals("Ridge survey", response.documents.first().name)
        assertEquals(3, response.documents.first().version)
        assertEquals(GeoJsonDocumentPermission.MANAGER, response.documents.first().permission)
        assertEquals(setOf("copy", "future-capability"), response.documents.first().restrictions)
        assertEquals(12345L, response.documents.first().sizeBytes)
        assertEquals("2026-06-15T00:00:00Z", response.documents.first().createdAt)
        assertEquals("2026-06-15T01:00:00Z", response.documents.first().updatedAt)
        assertEquals("ridge-survey-a1", response.documents.first().publishedSlug)
        assertEquals(listOf(147.0, -37.0, 149.0, -35.0), response.documents.first().bbox?.toList())
        assertEquals(listOf(148.0, -36.0), response.documents.first().centroid?.toList())
        assertEquals("doc-2", response.documents.last().documentId)
        assertEquals("user-9", response.documents.last().ownerUserId)
        assertEquals(GeoJsonDocumentPermission.VIEWER, response.documents.last().permission)
        assertTrue(response.documents.last().restrictions.isEmpty())
        assertEquals(67890L, response.documents.last().sizeBytes)
        assertEquals(null, response.documents.last().publishedSlug)
    }

    @Test
    fun parseGeoJsonPublishMetadata_readsTypedFields() {
        val metadata = parseGeoJsonPublishMetadata(
            """
                {
                  "id": "pub-1",
                  "sourceDocumentId": "doc-1",
                  "sourceVersion": 4,
                  "userId": "user-1",
                  "title": "Published ridge survey",
                  "description": "Contours and water points",
                  "slug": "published-ridge-survey-a1",
                  "sizeBytes": 2048,
                  "bbox": [139.7, 35.6, 139.9, 35.8],
                  "centroid": [139.8, 35.7],
                  "visibility": "public",
                  "moderationStatus": "active",
                  "reportCount": 0,
                  "createdAt": "2026-06-15T00:00:00Z",
                  "updatedAt": "2026-06-15T01:00:00Z"
                }
            """.trimIndent(),
        )

        assertEquals("pub-1", metadata.id)
        assertEquals("doc-1", metadata.sourceDocumentId)
        assertEquals(GeoJsonPublishedVisibility.PUBLIC, metadata.visibility)
        assertEquals(listOf(139.7, 35.6, 139.9, 35.8), metadata.bbox?.toList())
        assertEquals(listOf(139.8, 35.7), metadata.centroid?.toList())
    }

    @Test
    fun parseGeoJsonPublishedDocumentDetail_acceptsNestedGeoJsonPayload() {
        val detail = parseGeoJsonPublishedDocumentDetail(
            """
                {
                  "slug": "ridge-survey-a1",
                  "title": "Ridge survey",
                  "description": "Contours and water points",
                  "sizeBytes": 54321,
                  "bbox": [139.7, 35.6, 139.9, 35.8],
                  "centroid": [139.8, 35.7],
                  "visibility": "public",
                  "moderationStatus": "active",
                  "reportCount": 2,
                  "createdAt": "2026-06-15T00:00:00Z",
                  "updatedAt": "2026-06-15T01:00:00Z",
                  "author": {
                    "userId": "user-2",
                    "username": "mountain_user",
                    "displayName": null,
                    "avatarPath": null
                  },
                  "geoJson": {
                    "type": "FeatureCollection",
                    "metadata": {"canvasName": "Ridge survey"},
                    "features": []
                  }
                }
            """.trimIndent(),
        )

        assertEquals("ridge-survey-a1", detail.slug)
        assertEquals(GeoJsonPublishedVisibility.PUBLIC, detail.visibility)
        assertEquals(54321L, detail.sizeBytes)
        assertEquals("user-2", detail.author?.userId)
        assertEquals("mountain_user", detail.author?.username)
        assertEquals(null, detail.author?.displayName)
        assertEquals(null, detail.author?.avatarPath)
        assertTrue(detail.geoJson.contains("\"FeatureCollection\""))
    }

    @Test
    fun parseGeoJsonPublishedDocumentResponses_normalizeNullDescriptionToBlank() {
        val listResponse = parseGeoJsonPublishedDocumentListResponse(
            """
                {
                  "documents": [
                    {
                      "slug": "ridge-survey-a1",
                      "title": "Ridge survey",
                      "description": null,
                      "sizeBytes": 2048,
                      "bbox": null,
                      "centroid": null,
                      "createdAt": "2026-06-15T00:00:00Z",
                      "updatedAt": "2026-06-15T01:00:00Z",
                      "author": {
                        "userId": "user-1",
                        "username": "dan",
                        "displayName": "Daniel",
                        "avatarPath": "user-1/avatar.webp"
                      }
                    }
                  ],
                  "limit": 20,
                  "offset": 0
                }
            """.trimIndent(),
        )
        val detail = parseGeoJsonPublishedDocumentDetail(
            """
                {
                  "slug": "ridge-survey-a1",
                  "title": "Ridge survey",
                  "description": null,
                  "sizeBytes": 4096,
                  "bbox": null,
                  "centroid": null,
                  "visibility": "public",
                  "moderationStatus": "active",
                  "reportCount": 2,
                  "createdAt": "2026-06-15T00:00:00Z",
                  "updatedAt": "2026-06-15T01:00:00Z",
                  "geoJson": {
                    "type": "FeatureCollection",
                    "metadata": {"canvasName": "Ridge survey"},
                    "features": []
                  }
                }
            """.trimIndent(),
        )

        assertEquals("", listResponse.documents.single().description)
        assertEquals(2048L, listResponse.documents.single().sizeBytes)
        assertEquals("user-1", listResponse.documents.single().author?.userId)
        assertEquals("dan", listResponse.documents.single().author?.username)
        assertEquals("Daniel", listResponse.documents.single().author?.displayName)
        assertEquals("user-1/avatar.webp", listResponse.documents.single().author?.avatarPath)
        assertEquals("", detail.description)
        assertEquals(4096L, detail.sizeBytes)
        assertEquals(null, detail.author)
    }

    @Test
    fun parseGeoJsonPrivateDocumentDetail_readsEffectivePermissionAndGeoJson() {
        val detail = parseGeoJsonPrivateDocumentDetail(
            """
            {
              "documentId": "doc-1",
              "owner": {
                "userId": "owner-1",
                "username": "dan",
                "displayName": "Daniel",
                "avatarPath": "owner-1/avatar.webp"
              },
              "name": "Shared ridge",
              "version": 8,
              "permission": "editor",
              "restrictions": ["copy"],
              "sizeBytes": 2048,
              "bbox": [147.0, -37.0, 149.0, -35.0],
              "centroid": [148.0, -36.0],
              "createdAt": "2026-09-20T00:00:00Z",
              "updatedAt": "2026-09-25T00:00:00Z",
              "publishedSlug": null,
              "geojson": {
                "type": "FeatureCollection",
                "metadata": {"canvasName": "Shared ridge"},
                "features": []
              }
            }
            """.trimIndent(),
        )

        assertEquals("doc-1", detail.documentId)
        assertEquals("owner-1", detail.owner.userId)
        assertEquals("dan", detail.owner.username)
        assertEquals("Daniel", detail.owner.displayName)
        assertEquals("owner-1/avatar.webp", detail.owner.avatarPath)
        assertEquals(8, detail.version)
        assertEquals(GeoJsonDocumentPermission.EDITOR, detail.permission)
        assertEquals(setOf(GEOJSON_DOCUMENT_RESTRICTION_COPY), detail.restrictions)
        assertTrue(detail.geoJson.contains("\"FeatureCollection\""))
    }

    @Test
    fun mapGeoJsonCloudException_maps413Explicitly() {
        val exception = mapGeoJsonCloudException(413, "too big")

        assertTrue(exception is GeoJsonCloudException.DocumentTooLarge)
        assertEquals(413, exception.statusCode)
        assertEquals("too big", exception.responseBody)
    }

    @Test
    fun parseGeoJsonDocumentMembersResponse_readsEmbeddedProfiles() {
        val response = parseGeoJsonDocumentMembersResponse(
            """
            {
              "owner": {
                "userId": "owner-1",
                "username": "dan",
                "displayName": "Daniel",
                "avatarPath": "owner-1/avatar.webp"
              },
              "members": [
                {
                  "user": {
                    "userId": "member-1",
                    "username": "joey",
                    "displayName": "Joey",
                    "avatarPath": null
                  },
                  "permission": "editor",
                  "grantedBy": "owner-1",
                  "createdAt": "2026-09-24T00:00:00Z",
                  "updatedAt": "2026-09-24T00:00:00Z"
                }
              ]
            }
            """.trimIndent(),
        )
        assertEquals("owner-1", response.owner.userId)
        assertEquals("Daniel", response.owner.displayName)
        assertEquals(1, response.members.size)
        assertEquals(GeoJsonDocumentPermission.EDITOR, response.members.single().permission)
        assertEquals("joey", response.members.single().user.username)
    }
}
