package com.dmcdev.yama.draw

import com.dmcdev.yama.draw.cloud.GeoJsonDocumentMemberUser
import com.dmcdev.yama.draw.cloud.GeoJsonDocumentPermission

enum class SavedCanvasCloudSyncStatus {
    LOCAL_ONLY,
    CLEAN,
    DIRTY,
    SYNCING,
    ERROR,
    OUT_OF_DATE,
    CONFLICT,
}

enum class SavedCanvasCloudErrorCode {
    UNAUTHORIZED,
    INVALID_REQUEST,
    NOT_FOUND,
    CONFLICT,
    TOO_LARGE,
    SERVER_ERROR,
    NETWORK_ERROR,
    UNKNOWN,
}

enum class SavedCanvasCloudDeleteState {
    NONE,
    SOFT_DELETED_PUBLISHED,
    REMOTE_MISSING,
}

data class SavedCanvasCloudState(
    val syncEnabled: Boolean = false,
    val cloudDocumentId: String? = null,
    val cloudVersion: Int? = null,
    val cloudSizeBytes: Long? = null,
    val ownerUserId: String? = null,
    val owner: GeoJsonDocumentMemberUser? = null,
    /** Effective permission after combining direct membership/ownership and any share token. */
    val permission: GeoJsonDocumentPermission = GeoJsonDocumentPermission.MANAGER,
    /** Remembered bearer token when this local plan still relies on link access. */
    val shareToken: String? = null,
    /** Direct owner/member permission retained only while a token provides stronger access. */
    val directPermission: GeoJsonDocumentPermission? = null,
    val cloudSyncDirty: Boolean = false,
    val syncStatus: SavedCanvasCloudSyncStatus = SavedCanvasCloudSyncStatus.LOCAL_ONLY,
    val syncErrorCode: SavedCanvasCloudErrorCode? = null,
    val syncErrorMessage: String? = null,
    val lastSyncAttemptAtEpochMs: Long? = null,
    val lastSyncSucceededAtEpochMs: Long? = null,
    val deleteState: SavedCanvasCloudDeleteState = SavedCanvasCloudDeleteState.NONE,
    val deletedAtEpochMs: Long? = null,
    /** Effective capability restrictions for the current cloud access path. */
    val restrictions: Set<String> = emptySet(),
) {
    val hasCloudLinkage: Boolean
        get() = !cloudDocumentId.isNullOrBlank()

    val canDeletePrivateCloudCopy: Boolean
        get() = syncEnabled &&
                hasCloudLinkage &&
                syncStatus != SavedCanvasCloudSyncStatus.LOCAL_ONLY &&
                deleteState == SavedCanvasCloudDeleteState.NONE
}

data class SavedCanvasPublishState(
    val publishedDocumentId: String? = null,
    val publishedSlug: String? = null,
    val publishedTitle: String? = null,
    val publishedDescription: String? = null,
    val publishedVisibility: String? = null,
    val publishedModerationStatus: String? = null,
    val publishedSourceVersion: Int? = null,
    val publishedSizeBytes: Long? = null,
    val publishedBbox: List<Double> = emptyList(),
    val publishedCentroid: List<Double> = emptyList(),
    val publishedReportCount: Int? = null,
    val publishedCreatedAt: String? = null,
    val publishedUpdatedAt: String? = null,
) {
    val isPublished: Boolean
        get() = !publishedDocumentId.isNullOrBlank() || !publishedSlug.isNullOrBlank()
}
