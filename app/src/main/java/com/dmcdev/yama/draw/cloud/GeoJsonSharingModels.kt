package com.dmcdev.yama.draw.cloud

import com.dmcdev.yama.draw.SavedCanvas
import org.json.JSONArray
import org.json.JSONObject

const val GEOJSON_DOCUMENT_RESTRICTION_COPY = "copy"

enum class GeoJsonSharingProFeature {
    DIRECT_SHARING,
    SHARE_LINKS,
}

enum class GeoJsonSharingServerRestriction {
    PRO_REQUIRED,
    MEMBER_LIMIT_REACHED,
}

internal object GeoJsonSharingEntitlementPolicy {
    const val FREE_DIRECT_MEMBER_LIMIT = 1

    fun requiresProToAddMember(
        isOwner: Boolean,
        currentUserHasActivePro: Boolean,
        directMemberCount: Int,
    ): Boolean =
        isOwner &&
                !currentUserHasActivePro &&
                directMemberCount >= FREE_DIRECT_MEMBER_LIMIT

    fun requiresProForShareLinkMutation(
        isOwner: Boolean,
        currentUserHasActivePro: Boolean,
    ): Boolean = isOwner && !currentUserHasActivePro
}

internal fun Throwable.geoJsonSharingServerRestriction(): GeoJsonSharingServerRestriction? {
    val cloudError = this as? GeoJsonCloudException ?: return null
    if (cloudError.statusCode != 403) return null
    val responseBody = cloudError.responseBody?.takeIf { it.isNotBlank() } ?: return null
    val code = runCatching {
        val json = JSONObject(responseBody)
        json.optString("code").takeIf { it.isNotBlank() }
            ?: json.optJSONObject("error")?.optString("code")?.takeIf { it.isNotBlank() }
    }.getOrNull()
    return when (code) {
        "pro_required" -> GeoJsonSharingServerRestriction.PRO_REQUIRED
        "member_limit_reached" -> GeoJsonSharingServerRestriction.MEMBER_LIMIT_REACHED
        else -> null
    }
}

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
    val restrictions: Set<String> = emptySet(),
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
    val name: String,
    val token: String,
    val permission: GeoJsonDocumentPermission,
    val expiresAt: String?,
    val createdBy: String?,
    val createdAt: String,
    val restrictions: Set<String> = emptySet(),
) {
    init {
        val normalizedName = name.trim()
        require(normalizedName.isNotEmpty() && normalizedName.length <= 50) {
            "Share link name must be 1-50 characters"
        }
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
        restrictions: Set<String> = emptySet(),
    )

    suspend fun deleteDocumentMember(documentId: String, userId: String)
    suspend fun searchUsers(query: String): List<GeoJsonUserSearchResult>
    suspend fun listDocumentShareLinks(documentId: String): List<GeoJsonDocumentShareLink> {
        throw UnsupportedOperationException("Share links are not supported by this data source")
    }

    suspend fun createDocumentShareLink(
        documentId: String,
        name: String,
        permission: GeoJsonDocumentPermission,
        expiresAt: String?,
        restrictions: Set<String> = emptySet(),
    ): GeoJsonDocumentShareLink {
        throw UnsupportedOperationException("Share links are not supported by this data source")
    }

    suspend fun patchDocumentShareLink(
        documentId: String,
        linkId: String,
        name: String,
        expiresAt: String?,
        restrictions: Set<String> = emptySet(),
    ): GeoJsonDocumentShareLink {
        throw UnsupportedOperationException("Share links are not supported by this data source")
    }

    suspend fun revokeDocumentShareLink(documentId: String, linkId: String) {
        throw UnsupportedOperationException("Share links are not supported by this data source")
    }
}

internal fun parseGeoJsonDocumentMembersResponse(body: String): GeoJsonDocumentMembersResponse {
    val json = JSONObject(body)
    return GeoJsonDocumentMembersResponse(
        owner = json.getJSONObject("owner").toGeoJsonDocumentMemberUser(),
        members = json.getJSONArray("members").toObjectList().map { item ->
            GeoJsonDocumentMember(
                user = item.getJSONObject("user").toGeoJsonDocumentMemberUser(),
                permission = GeoJsonDocumentPermission.fromWireValue(item.getString("permission")),
                grantedBy = item.optNullableString("grantedBy"),
                createdAt = item.getString("createdAt"),
                updatedAt = item.getString("updatedAt"),
                restrictions = item.optStringSet("restrictions"),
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
    JSONObject(body).getJSONArray("shareLinks").toObjectList().map { it.toShareLink() }

internal fun parseGeoJsonDocumentShareLinkResponse(body: String): GeoJsonDocumentShareLink =
    JSONObject(body).toShareLink()

private fun JSONObject.toShareLink(): GeoJsonDocumentShareLink =
    GeoJsonDocumentShareLink(
        id = getString("id"),
        name = getString("name"),
        token = getString("token"),
        permission = GeoJsonDocumentPermission.fromWireValue(getString("permission")),
        expiresAt = optNullableString("expiresAt"),
        createdBy = optNullableString("createdBy"),
        createdAt = getString("createdAt"),
        restrictions = optStringSet("restrictions"),
    )

internal fun JSONObject.toGeoJsonDocumentMemberUser(): GeoJsonDocumentMemberUser =
    GeoJsonDocumentMemberUser(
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

internal fun JSONObject.optStringSet(key: String): Set<String> {
    val values = optJSONArray(key) ?: return emptySet()
    return buildSet {
        for (index in 0 until values.length()) {
            values.optString(index).trim().takeIf(String::isNotEmpty)?.let(::add)
        }
    }
}

fun GeoJsonPrivateDocumentListItem.canCopyOrExport(): Boolean =
    GEOJSON_DOCUMENT_RESTRICTION_COPY !in restrictions

fun SavedCanvas.canCopyOrExportCloudDocument(): Boolean =
    GEOJSON_DOCUMENT_RESTRICTION_COPY !in cloud.restrictions

fun GeoJsonPrivateDocumentListItem.isSharedWith(userId: String?): Boolean =
    ownerUserId != null && userId != null && ownerUserId != userId

fun SavedCanvas.isSharedPlan(): Boolean =
    cloud.ownerUserId != null && cloud.ownerUserId != userId

fun SavedCanvas.canEditCloudDocument(): Boolean =
    !isSharedPlan() || cloud.permission.canEditDocument

fun SavedCanvas.isLinkOnlyCloudAccess(): Boolean =
    cloud.hasCloudLinkage && !cloud.shareToken.isNullOrBlank() && cloud.directPermission == null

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
