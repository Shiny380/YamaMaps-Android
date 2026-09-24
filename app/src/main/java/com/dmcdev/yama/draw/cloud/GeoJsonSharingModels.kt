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
    val username: String,
    val displayName: String?,
    val avatarPath: String?,
)

interface GeoJsonSharingCloudDataSource {
    suspend fun listDocumentMembers(documentId: String): GeoJsonDocumentMembersResponse
    suspend fun putDocumentMember(
        documentId: String,
        userId: String,
        permission: GeoJsonDocumentPermission,
    )
    suspend fun deleteDocumentMember(documentId: String, userId: String)
    suspend fun searchUsers(query: String): List<GeoJsonUserSearchResult>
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
            username = item.getString("username"),
            displayName = item.optNullableString("display_name"),
            avatarPath = item.optNullableString("avatar_path"),
        )
    }

private fun JSONObject.toMemberUser(): GeoJsonDocumentMemberUser = GeoJsonDocumentMemberUser(
    userId = getString("userId"),
    username = optNullableString("username"),
    displayName = optNullableString("displayName"),
    avatarPath = optNullableString("avatarPath"),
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

fun SavedCanvas.canManageCloudSharing(): Boolean =
    !isSharedPlan() || cloud.permission.canManageSharing

fun SavedCanvas.canManageCloudPublication(): Boolean =
    !isSharedPlan() || cloud.permission.canManagePublication
