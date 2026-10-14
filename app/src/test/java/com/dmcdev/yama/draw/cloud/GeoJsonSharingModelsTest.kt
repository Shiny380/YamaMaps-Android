package com.dmcdev.yama.draw.cloud

import com.dmcdev.yama.draw.CanvasInfo
import com.dmcdev.yama.draw.SavedCanvas
import com.dmcdev.yama.draw.SavedCanvasCloudState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GeoJsonSharingModelsTest {
    @Test
    fun parseUserSearch_acceptsProfilelessUser() {
        val results = parseGeoJsonUserSearchResponse(
            """
            [
              {
                "id": "user-1",
                "username": null,
                "display_name": null,
                "avatar_path": null
              }
            ]
            """.trimIndent(),
        )

        assertEquals(1, results.size)
        assertEquals("user-1", results.single().userId)
        assertNull(results.single().username)
        assertNull(results.single().displayName)
        assertNull(results.single().avatarPath)
    }

    @Test
    fun parseMembers_readsProfilelessEmailFallback() {
        val response = parseGeoJsonDocumentMembersResponse(
            """
            {
              "owner": {
                "userId": "owner-1",
                "username": "owner",
                "displayName": "Owner",
                "avatarPath": null,
                "email": null
              },
              "members": [
                {
                  "user": {
                    "userId": "member-1",
                    "username": null,
                    "displayName": null,
                    "avatarPath": null,
                    "email": "member@example.com"
                  },
                  "permission": "viewer",
                  "restrictions": ["copy"],
                  "grantedBy": "owner-1",
                  "createdAt": "2026-09-25T00:00:00Z",
                  "updatedAt": "2026-09-25T00:00:00Z"
                }
              ]
            }
            """.trimIndent(),
        )

        assertEquals("member@example.com", response.members.single().user.email)
        assertEquals(
            setOf(GEOJSON_DOCUMENT_RESTRICTION_COPY),
            response.members.single().restrictions,
        )
        assertNull(response.owner.email)
    }

    @Test
    fun parseShareLinks_acceptsNullExpiryAndReturnsToken() {
        val links = parseGeoJsonDocumentShareLinksResponse(
            """
            {
              "shareLinks": [
                {
                  "id": "link-1",
                  "name": "Family",
                  "token": "listed-token",
                  "permission": "viewer",
                  "restrictions": ["copy"],
                  "expiresAt": null,
                  "createdBy": null,
                  "createdAt": "2026-09-25T00:00:00Z"
                }
              ]
            }
            """.trimIndent(),
        )

        assertEquals(1, links.size)
        assertEquals("Family", links.single().name)
        assertEquals("listed-token", links.single().token)
        assertEquals(GeoJsonDocumentPermission.VIEWER, links.single().permission)
        assertEquals(setOf(GEOJSON_DOCUMENT_RESTRICTION_COPY), links.single().restrictions)
        assertNull(links.single().expiresAt)
        assertNull(links.single().createdBy)
    }

    @Test
    fun parseShareLinks_rejectsMissingToken() {
        val result = runCatching {
            parseGeoJsonDocumentShareLinksResponse(
                """
                {
                  "shareLinks": [
                    {
                      "id": "link-1",
                      "name": "Family",
                      "permission": "viewer",
                      "expiresAt": null,
                      "createdBy": null,
                      "createdAt": "2026-09-25T00:00:00Z"
                    }
                  ]
                }
                """.trimIndent(),
            )
        }

        assertTrue(result.isFailure)
    }

    @Test
    fun parseShareLinkResponse_requiresAndReturnsToken() {
        val response = parseGeoJsonDocumentShareLinkResponse(
            """
            {
              "id": "link-1",
              "name": "Trip",
              "permission": "editor",
              "expiresAt": "2026-10-02T00:00:00Z",
              "createdBy": "user-1",
              "createdAt": "2026-09-25T00:00:00Z",
              "token": "abc123"
            }
            """.trimIndent(),
        )

        assertEquals("Trip", response.name)
        assertEquals(GeoJsonDocumentPermission.EDITOR, response.permission)
        assertEquals("abc123", response.token)
    }

    @Test
    fun shareLinkModels_rejectManagerPermission() {
        val failure = runCatching {
            GeoJsonDocumentShareLink(
                id = "link-1",
                name = "Family",
                token = "token",
                permission = GeoJsonDocumentPermission.MANAGER,
                expiresAt = null,
                createdBy = null,
                createdAt = "created",
            )
        }

        assertTrue(failure.isFailure)
    }

    @Test
    fun shareLinkModel_rejectsInvalidName() {
        val failure = runCatching {
            GeoJsonDocumentShareLink(
                id = "link-1",
                name = "   ",
                token = "token",
                permission = GeoJsonDocumentPermission.VIEWER,
                expiresAt = null,
                createdBy = null,
                createdAt = "created",
            )
        }

        assertTrue(failure.isFailure)
    }

    @Test
    fun shareLinkModel_rejectsNameLongerThan50Characters() {
        val failure = runCatching {
            GeoJsonDocumentShareLink(
                id = "link-1",
                name = "a".repeat(51),
                token = "token",
                permission = GeoJsonDocumentPermission.VIEWER,
                expiresAt = null,
                createdBy = null,
                createdAt = "created",
            )
        }

        assertTrue(failure.isFailure)
    }

    @Test
    fun shareLinkModel_rejectsBlankToken() {
        val failure = runCatching {
            GeoJsonDocumentShareLink(
                id = "link-1",
                name = "Family",
                token = " ",
                permission = GeoJsonDocumentPermission.VIEWER,
                expiresAt = null,
                createdBy = null,
                createdAt = "created",
            )
        }

        assertTrue(failure.isFailure)
    }

    @Test
    fun copyRestriction_disablesCopyAndExportWithoutChangingEditPermission() {
        val canvas = sharedCanvas(
            permission = GeoJsonDocumentPermission.EDITOR,
            shareToken = null,
            directPermission = null,
            restrictions = setOf(GEOJSON_DOCUMENT_RESTRICTION_COPY),
        )

        assertTrue(canvas.canEditCloudDocument())
        assertFalse(canvas.canCopyOrExportCloudDocument())
    }

    @Test
    fun linkOnlyAccess_canEditButCannotManageSharingOrPublication() {
        val canvas = sharedCanvas(
            permission = GeoJsonDocumentPermission.EDITOR,
            shareToken = "token",
            directPermission = null,
        )

        assertTrue(canvas.isLinkOnlyCloudAccess())
        assertTrue(canvas.canEditCloudDocument())
        assertFalse(canvas.canManageCloudSharing())
        assertFalse(canvas.canManageCloudPublication())
    }

    @Test
    fun directManagerPlusToken_keepsDirectManagementCapability() {
        val canvas = sharedCanvas(
            permission = GeoJsonDocumentPermission.MANAGER,
            shareToken = "token",
            directPermission = GeoJsonDocumentPermission.MANAGER,
        )

        assertFalse(canvas.isLinkOnlyCloudAccess())
        assertTrue(canvas.canManageCloudSharing())
        assertTrue(canvas.canManageCloudPublication())
    }

    @Test
    fun directViewerPlusEditorToken_usesEffectiveEditButNotManagement() {
        val canvas = sharedCanvas(
            permission = GeoJsonDocumentPermission.EDITOR,
            shareToken = "token",
            directPermission = GeoJsonDocumentPermission.VIEWER,
        )

        assertTrue(canvas.canEditCloudDocument())
        assertFalse(canvas.canManageCloudSharing())
        assertFalse(canvas.canManageCloudPublication())
    }

    @Test
    fun sharingEntitlementPolicy_gatesOnlyFreeOwnerAtDirectMemberLimit() {
        assertFalse(GeoJsonSharingEntitlementPolicy.requiresProToAddMember(true, false, 0))
        assertTrue(GeoJsonSharingEntitlementPolicy.requiresProToAddMember(true, false, 1))
        assertFalse(GeoJsonSharingEntitlementPolicy.requiresProToAddMember(true, true, 5))
        assertFalse(GeoJsonSharingEntitlementPolicy.requiresProToAddMember(false, false, 5))
    }

    @Test
    fun sharingEntitlementPolicy_gatesShareLinksOnlyForFreeOwner() {
        assertTrue(GeoJsonSharingEntitlementPolicy.requiresProForShareLinkMutation(true, false))
        assertFalse(GeoJsonSharingEntitlementPolicy.requiresProForShareLinkMutation(true, true))
        assertFalse(GeoJsonSharingEntitlementPolicy.requiresProForShareLinkMutation(false, false))
    }

    @Test
    fun sharingServerRestriction_readsBackendCodesFrom403() {
        assertEquals(
            GeoJsonSharingServerRestriction.PRO_REQUIRED,
            GeoJsonCloudException.UnexpectedResponse(403, """{"code":"pro_required"}""")
                .geoJsonSharingServerRestriction(),
        )
        assertEquals(
            GeoJsonSharingServerRestriction.MEMBER_LIMIT_REACHED,
            GeoJsonCloudException.UnexpectedResponse(
                403,
                """{"error":{"code":"member_limit_reached"}}""",
            ).geoJsonSharingServerRestriction(),
        )
        assertNull(
            GeoJsonCloudException.UnexpectedResponse(409, """{"code":"pro_required"}""")
                .geoJsonSharingServerRestriction(),
        )
    }

    private fun sharedCanvas(
        permission: GeoJsonDocumentPermission,
        shareToken: String?,
        directPermission: GeoJsonDocumentPermission?,
        restrictions: Set<String> = emptySet(),
    ) = SavedCanvas(
        id = "doc-1",
        userId = "user-1",
        regionId = "region-1",
        info = CanvasInfo(title = "Shared"),
        createdAtEpochMs = 1,
        updatedAtEpochMs = 2,
        drawings = emptyList(),
        cloud = SavedCanvasCloudState(
            syncEnabled = true,
            cloudDocumentId = "doc-1",
            ownerUserId = "owner-1",
            permission = permission,
            shareToken = shareToken,
            directPermission = directPermission,
            restrictions = restrictions,
        ),
    )
}
