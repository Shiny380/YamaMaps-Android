package com.dmcdev.yama.record.cloud

import org.json.JSONObject
import java.io.IOException

data class ActivityCloudUpsertResponse(
    val activityId: String,
    val version: Int,
    val created: Boolean,
)

data class ActivityCloudSummary(
    val activityId: String,
    val name: String,
    val version: Int,
    val sizeBytes: Long,
    val startedAt: String? = null,
    val endedAt: String? = null,
    val bbox: List<Double>? = null,
    val centroid: List<Double>? = null,
    val createdAt: String,
    val updatedAt: String,
    val inferredRegionId: String? = null,
    val inferredRegionLabel: String? = null,
    val inferredRegionBoundsFingerprint: String? = null,
    val regionCatalogFingerprint: String? = null,
    val isRegionUnmatched: Boolean = false,
)

data class ActivityCloudListResponse(val activities: List<ActivityCloudSummary>)

sealed class ActivityCloudException(
    message: String,
    cause: Throwable? = null,
) : IOException(message, cause) {
    class InvalidGpx : ActivityCloudException("Activity GPX is invalid")
    class Unauthorized : ActivityCloudException("Activity session is unauthorized")
    class ProRequired :
        ActivityCloudException("Active Pro subscription required to sync activities")

    class NotFound : ActivityCloudException("Activity was not found")
    class ContentConflict :
        ActivityCloudException("Activity UUID belongs to different GPX bytes")

    class TooLarge : ActivityCloudException("Activity GPX exceeds server size limit")
    class ServerFailure(statusCode: Int) :
        ActivityCloudException("Activity request failed with status $statusCode")

    class UnexpectedResponse(statusCode: Int) :
        ActivityCloudException("Activity request failed with status $statusCode")

    class NetworkFailure(cause: IOException) :
        ActivityCloudException("Currently offline", cause = cause)

    class ParsingFailure(cause: Throwable) :
        ActivityCloudException("Failed to parse activity response", cause = cause)
}

internal fun parseActivityCloudUpsertResponse(body: String): ActivityCloudUpsertResponse = try {
    val json = JSONObject(body)
    ActivityCloudUpsertResponse(
        activityId = json.getString("activityId").takeIf(String::isNotBlank)
            ?: throw IllegalArgumentException("Missing activityId"),
        version = json.getInt("version"),
        created = json.getBoolean("created"),
    )
} catch (error: ActivityCloudException) {
    throw error
} catch (error: Exception) {
    throw ActivityCloudException.ParsingFailure(error)
}

internal fun parseActivityCloudListResponse(body: String): ActivityCloudListResponse = try {
    val activities = JSONObject(body).getJSONArray("activities")
    ActivityCloudListResponse(buildList {
        for (index in 0 until activities.length()) {
            val item = activities.getJSONObject(index)
            add(
                ActivityCloudSummary(
                    activityId = item.getString("activityId"),
                    name = item.optString("name", "Untitled"),
                    version = item.getInt("version"),
                    sizeBytes = item.getLong("sizeBytes"),
                    startedAt = item.optString("startedAt").takeIf(String::isNotBlank),
                    endedAt = item.optString("endedAt").takeIf(String::isNotBlank),
                    bbox = item.optJSONArray("bbox")?.toDoubleList(4),
                    centroid = item.optJSONArray("centroid")?.toDoubleList(2),
                    createdAt = item.getString("createdAt"),
                    updatedAt = item.getString("updatedAt"),
                ),
            )
        }
    })
} catch (error: Exception) {
    throw ActivityCloudException.ParsingFailure(error)
}

private fun org.json.JSONArray.toDoubleList(expectedSize: Int): List<Double>? =
    takeIf { length() == expectedSize }?.let { array ->
        buildList { for (index in 0 until array.length()) add(array.getDouble(index)) }
    }

internal fun mapActivityCloudException(statusCode: Int): ActivityCloudException =
    when (statusCode) {
        400 -> ActivityCloudException.InvalidGpx()
        401 -> ActivityCloudException.Unauthorized()
        403 -> ActivityCloudException.ProRequired()
        404 -> ActivityCloudException.NotFound()
        409 -> ActivityCloudException.ContentConflict()
        413 -> ActivityCloudException.TooLarge()
        in 500..599 -> ActivityCloudException.ServerFailure(statusCode)
        else -> ActivityCloudException.UnexpectedResponse(statusCode)
    }
