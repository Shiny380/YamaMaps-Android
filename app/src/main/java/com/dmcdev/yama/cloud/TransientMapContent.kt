package com.dmcdev.yama.cloud

import com.dmcdev.yama.draw.MapDrawing
import com.dmcdev.yama.draw.cloud.GeoJsonDocumentMemberUser
import com.dmcdev.yama.draw.cloud.GeoJsonDocumentPermission
import com.dmcdev.yama.draw.cloud.GeoJsonPublishedAuthor
import com.dmcdev.yama.record.RecordedRoute
import com.dmcdev.yama.record.cloud.ActivityCloudSummary

/** Downloaded cloud content kept only for current map session. */
data class CloudOnlyPlanOrigin(
    val documentId: String,
    val version: Int,
    val sizeBytes: Long,
    val publishedSlug: String?,
    val ownerUserId: String? = null,
    val owner: GeoJsonDocumentMemberUser? = null,
    val permission: GeoJsonDocumentPermission = GeoJsonDocumentPermission.MANAGER,
    val restrictions: Set<String> = emptySet(),
)

internal data class TransientPlan(
    val cloudDocumentId: String,
    val regionId: String,
    val title: String,
    val notes: String,
    val drawings: List<MapDrawing>,
    val cloudOnlyOrigin: CloudOnlyPlanOrigin? = null,
    val publishedAuthor: GeoJsonPublishedAuthor? = null,
)

/** Downloaded cloud content kept only for current map session. */
internal data class TransientActivity(
    val cloudActivityId: String,
    val route: RecordedRoute,
    val cloudSummary: ActivityCloudSummary? = null,
)
