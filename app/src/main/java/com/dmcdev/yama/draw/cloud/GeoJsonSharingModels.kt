package com.dmcdev.yama.draw.cloud

import com.dmcdev.yama.draw.SavedCanvas
import org.json.JSONArray
import org.json.JSONObject

enum class GeoJsonDocumentPermission(val wireValue: String, val label: String) {
    VIEWER("viewer", "Viewer"),
    EDITOR("editor", "Editor"),
    MANAGER("manager", "Manager");

    val canEditDocument: Boolean get() = this != VIEWER
    val canManageSharing: Boolean get() = this == MANAGER
    val canManagePublication: Boolean get() = this == MANAGER

    companion object {
        fun fromWireValue(value: String): GeoJsonDocumentPermission = when (value) {
            VIEWER.wireValue -> VIEWER
            EDITOR.wireValue -> EDITOR
            MANAGER.wireValue -> MANAGER
            else -> throw IllegalArgumentException("Unsupported document permission: $value")
        }
    }
}

data class GeoJsonDocumentMemberUser(
    val userId: String,
    val username: String?,
    val displayName: String?,
    val avatarPath: String?,
    val email: String? = null,
)

data class GeoJsonDocumentMember(
    val user: GeoJsonDocumentMemberUser,
    val permission: GeoJsonDocumentPermission,
    val grantedBy: String?,
    val createdAt: String,
    val updatedAt: String,
)

data class GeoJsonDocumentMembersResponse(
    val owner: GeoJsonDocumentMemberUser,
    val members: List<GeoJsonDocumentMember>,
)

data class GeoJsonUserSearchResult(
    val userId: String,
    val username: String?,
    val displayName: String?,
    val avatarPath: String?,
)

data class GeoJsonDocumentShareLink(
    val id: String,
    val permission: GeoJsonDocumentPermission,
    val expiresAt: String?,
    val createdBy: String?,
    val createdAt: String,
) {
    init {
        require(permission != GeoJsonDocumentPermission.MANAGER) {
            "Share links only support viewer or editor permission"
        }
    }
}

data class GeoJsonDocumentShareLinkCreateResponse(
    val id: String,
    val permission: GeoJsonDocumentPermission,
    val expiresAt: String?,
    val createdBy: String?,
    val createdAt: String,
    val token: String,
) {
    init {
        require(permission != GeoJsonDocumentPermission.MANAGER) {
            "Share links only support viewer or editor permission"
        }
        require(token.isNotBlank()) { "Share link token is required" }
    }
}

interface GeoJsonSharingCloudDataSource {
    suspend fun listDocumentMembers(documentId: String): GeoJsonDocumentMembersResponse
    suspend fun putDocumentMember(
        documentId: String,
        userId: String,
        permission: GeoJsonDocumentPermission,
    )
    suspend fun deleteDocumentMember(documentId: String, userId: String)
    suspend fun searchUsers(query: String): List<GeoJsonUserSearchResult>
    suspend fun listDocumentShareLinks(documentId: String): List<GeoJsonDocumentShareLink> {
        throw UnsupportedOperationException("Share links are not supported by this data source")
    }

    suspend fun createDocumentShareLink(
        documentId: String,
        permission: GeoJsonDocumentPermission,
        expiresAt: String?,
    ): GeoJsonDocumentShareLinkCreateResponse {
        throw UnsupportedOperationException("Share links are not supported by this data source")
    }

    suspend fun revokeDocumentShareLink(documentId: String, linkId: String) {
        throw UnsupportedOperationException("Share links are not supported by this data source")
    }
}

internal fun parseGeoJsonDocumentMembersResponse(body: String): GeoJsonDocumentMembersResponse {
    val json = JSONObject(body)
    return GeoJsonDocumentMembersResponse(
        owner = json.getJSONObject("owner").toMemberUser(),
        members = json.getJSONArray("members").toObjectList().map { item ->
            GeoJsonDocumentMember(
                user = item.getJSONObject("user").toMemberUser(),
                permission = GeoJsonDocumentPermission.fromWireValue(item.getString("permission")),
                grantedBy = item.optNullableString("grantedBy"),
                createdAt = item.getString("createdAt"),
                updatedAt = item.getString("updatedAt"),
            )
        },
    )
}

internal fun parseGeoJsonUserSearchResponse(body: String): List<GeoJsonUserSearchResult> =
    JSONArray(body).toObjectList().map { item ->
        GeoJsonUserSearchResult(
            userId = item.getString("id"),
            username = item.optNullableString("username"),
            displayName = item.optNullableString("display_name"),
            avatarPath = item.optNullableString("avatar_path"),
        )
    }

internal fun parseGeoJsonDocumentShareLinksResponse(body: String): List<GeoJsonDocumentShareLink> =
    JSONObject(body).getJSONArray("shareLinks").toObjectList().map { item ->
        GeoJsonDocumentShareLink(
            id = item.getString("id"),
            permission = GeoJsonDocumentPermission.fromWireValue(item.getString("permission")),
            expiresAt = item.optNullableString("expiresAt"),
            createdBy = item.optNullableString("createdBy"),
            createdAt = item.getString("createdAt"),
        )
    }

internal fun parseGeoJsonDocumentShareLinkCreateResponse(
    body: String,
): GeoJsonDocumentShareLinkCreateResponse {
    val item = JSONObject(body)
    return GeoJsonDocumentShareLinkCreateResponse(
        id = item.getString("id"),
        permission = GeoJsonDocumentPermission.fromWireValue(item.getString("permission")),
        expiresAt = item.optNullableString("expiresAt"),
        createdBy = item.optNullableString("createdBy"),
        createdAt = item.getString("createdAt"),
        token = item.getString("token"),
    )
}

private fun JSONObject.toMemberUser(): GeoJsonDocumentMemberUser = GeoJsonDocumentMemberUser(
    userId = getString("userId"),
    username = optNullableString("username"),
    displayName = optNullableString("displayName"),
    avatarPath = optNullableString("avatarPath"),
    email = optNullableString("email"),
)

private fun JSONArray.toObjectList(): List<JSONObject> = buildList(length()) {
    for (index in 0 until length()) add(getJSONObject(index))
}

private fun JSONObject.optNullableString(key: String): String? =
    if (!has(key) || isNull(key)) null else optString(key).trim().takeIf(String::isNotEmpty)


fun GeoJsonPrivateDocumentListItem.isSharedWith(userId: String?): Boolean =
    ownerUserId != null && userId != null && ownerUserId != userId

fun SavedCanvas.isSharedPlan(): Boolean =
    cloud.ownerUserId != null && cloud.ownerUserId != userId

fun SavedCanvas.canEditCloudDocument(): Boolean =
    !isSharedPlan() || cloud.permission.canEditDocument

fun SavedCanvas.isLinkOnlyCloudAccess(): Boolean =
    cloud.hasCloudLinkage && !cloud.shareToken.isNullOrBlank() && cloud.directPermission == null

fun SavedCanvas.hasDirectCloudAccess(): Boolean =
    !isLinkOnlyCloudAccess()

fun SavedCanvas.canManageCloudSharing(): Boolean = when {
    isLinkOnlyCloudAccess() -> false
    !cloud.shareToken.isNullOrBlank() -> cloud.directPermission?.canManageSharing == true
    else -> !isSharedPlan() || cloud.permission.canManageSharing
}

fun SavedCanvas.canManageCloudPublication(): Boolean = when {
    isLinkOnlyCloudAccess() -> false
    !cloud.shareToken.isNullOrBlank() -> cloud.directPermission?.canManagePublication == true
    else -> !isSharedPlan() || cloud.permission.canManagePublication
}

internal fun GeoJsonDocumentPermission.accessRank(): Int = when (this) {
    GeoJsonDocumentPermission.VIEWER -> 1
    GeoJsonDocumentPermission.EDITOR -> 2
    GeoJsonDocumentPermission.MANAGER -> 3
}
