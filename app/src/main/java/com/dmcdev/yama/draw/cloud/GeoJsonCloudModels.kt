package com.dmcdev.yama.draw.cloud

import com.dmcdev.yama.cloud.CloudOnlyPlanOrigin
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException

data class GeoJsonBoundingBox(
    val minLongitude: Double,
    val minLatitude: Double,
    val maxLongitude: Double,
    val maxLatitude: Double,
) {
    fun toQueryValue(): String =
        listOf(minLongitude, minLatitude, maxLongitude, maxLatitude).joinToString(",")

    fun toList(): List<Double> = listOf(minLongitude, minLatitude, maxLongitude, maxLatitude)

    companion object {
        fun fromJsonArray(array: JSONArray?): GeoJsonBoundingBox? {
            if (array == null || array.length() != 4) return null
            return GeoJsonBoundingBox(
                minLongitude = array.getDouble(0),
                minLatitude = array.getDouble(1),
                maxLongitude = array.getDouble(2),
                maxLatitude = array.getDouble(3),
            )
        }
    }
}

data class GeoJsonCoordinate(
    val longitude: Double,
    val latitude: Double,
) {
    fun toList(): List<Double> = listOf(longitude, latitude)

    companion object {
        fun fromJsonArray(array: JSONArray?): GeoJsonCoordinate? {
            if (array == null || array.length() != 2) return null
            return GeoJsonCoordinate(
                longitude = array.getDouble(0),
                latitude = array.getDouble(1),
            )
        }
    }
}

enum class GeoJsonPublishedVisibility(val wireValue: String) {
    PUBLIC("public"),
    UNLISTED("unlisted");

    companion object {
        fun fromWireValue(value: String): GeoJsonPublishedVisibility = when (value) {
            PUBLIC.wireValue -> PUBLIC
            UNLISTED.wireValue -> UNLISTED
            else -> throw IllegalArgumentException("Unsupported visibility: $value")
        }
    }
}

enum class GeoJsonPublishedReportReason(val wireValue: String) {
    SPAM("spam"),
    OFFENSIVE("offensive"),
    DANGEROUS("dangerous"),
    PRIVACY("privacy"),
    COPYRIGHT("copyright"),
    OTHER("other"),
}

data class GeoJsonPrivateDocumentListItem(
    val documentId: String,
    val ownerUserId: String? = null,
    val owner: GeoJsonDocumentMemberUser? = null,
    val name: String,
    val version: Int,
    val permission: GeoJsonDocumentPermission = GeoJsonDocumentPermission.MANAGER,
    val sizeBytes: Long,
    val createdAt: String? = null,
    val updatedAt: String? = null,
    val publishedSlug: String? = null,
    val bbox: GeoJsonBoundingBox? = null,
    val centroid: GeoJsonCoordinate? = null,
    val inferredRegionId: String? = null,
    val inferredRegionLabel: String? = null,
    val inferredRegionBoundsFingerprint: String? = null,
    val regionCatalogFingerprint: String? = null,
    val isRegionUnmatched: Boolean = false,
    val restrictions: Set<String> = emptySet(),
)

data class GeoJsonPrivateDocumentListResponse(
    val documents: List<GeoJsonPrivateDocumentListItem>,
)

data class GeoJsonPrivateDocumentDetail(
    val documentId: String,
    val owner: GeoJsonDocumentMemberUser,
    val name: String,
    val version: Int,
    val permission: GeoJsonDocumentPermission,
    val sizeBytes: Long,
    val createdAt: String,
    val updatedAt: String,
    val publishedSlug: String?,
    val bbox: GeoJsonBoundingBox?,
    val centroid: GeoJsonCoordinate?,
    val geoJson: String,
    val restrictions: Set<String> = emptySet(),
) {
    val ownerUserId: String
        get() = owner.userId
}

fun GeoJsonPrivateDocumentDetail.toPrivateDocumentSummary(): GeoJsonPrivateDocumentListItem =
    GeoJsonPrivateDocumentListItem(
        documentId = documentId,
        ownerUserId = owner.userId,
        owner = owner,
        name = name,
        version = version,
        permission = permission,
        sizeBytes = sizeBytes,
        createdAt = createdAt,
        updatedAt = updatedAt,
        publishedSlug = publishedSlug,
        bbox = bbox,
        centroid = centroid,
        restrictions = restrictions,
    )

fun CloudOnlyPlanOrigin.toPrivateDocumentSummary(name: String): GeoJsonPrivateDocumentListItem =
    GeoJsonPrivateDocumentListItem(
        documentId = documentId,
        ownerUserId = ownerUserId,
        owner = owner,
        name = name,
        version = version,
        permission = permission,
        sizeBytes = sizeBytes,
        publishedSlug = publishedSlug,
        restrictions = restrictions,
    )

data class GeoJsonPrivateDocumentUpsertResponse(
    val documentId: String,
    val version: Int,
    val created: Boolean,
)

data class GeoJsonPublishMetadata(
    val id: String,
    val sourceDocumentId: String,
    val sourceVersion: Int,
    val userId: String,
    val title: String,
    val description: String,
    val slug: String,
    val sizeBytes: Long,
    val bbox: GeoJsonBoundingBox?,
    val centroid: GeoJsonCoordinate?,
    val visibility: GeoJsonPublishedVisibility,
    val moderationStatus: String,
    val reportCount: Int,
    val createdAt: String,
    val updatedAt: String,
)

data class GeoJsonPublishUpsertRequest(
    val title: String,
    val description: String,
    val visibility: GeoJsonPublishedVisibility,
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("title", title)
        put("description", description)
        put("visibility", visibility.wireValue)
    }
}

data class GeoJsonPublishMetadataPatchRequest(
    val title: String? = null,
    val description: String? = null,
    val visibility: GeoJsonPublishedVisibility? = null,
) {
    init {
        require(title != null || description != null || visibility != null) {
            "At least one publish metadata field must be provided"
        }
    }

    fun toJson(): JSONObject = JSONObject().apply {
        title?.let { put("title", it) }
        description?.let { put("description", it) }
        visibility?.let { put("visibility", it.wireValue) }
    }
}

data class GeoJsonPublishUpsertResponse(
    val publishedDocumentId: String,
    val sourceDocumentId: String,
    val sourceVersion: Int,
    val slug: String,
    val visibility: GeoJsonPublishedVisibility,
    val created: Boolean,
)

data class GeoJsonPublishedListQuery(
    val title: String? = null,
    val bbox: GeoJsonBoundingBox? = null,
    val limit: Int = 20,
    val offset: Int = 0,
) {
    init {
        require(limit in 1..100) { "limit must be between 1 and 100" }
        require(offset >= 0) { "offset must be non-negative" }
    }
}

data class GeoJsonPublishedAuthor(
    val userId: String,
    val username: String?,
    val displayName: String?,
    val avatarPath: String?,
)

data class GeoJsonPublishedDocumentListItem(
    val slug: String,
    val title: String,
    val description: String,
    val sizeBytes: Long,
    val bbox: GeoJsonBoundingBox?,
    val centroid: GeoJsonCoordinate?,
    val createdAt: String,
    val updatedAt: String,
    val author: GeoJsonPublishedAuthor? = null,
)

data class GeoJsonPublishedDocumentListResponse(
    val documents: List<GeoJsonPublishedDocumentListItem>,
    val limit: Int,
    val offset: Int,
)

data class GeoJsonPublishedDocumentDetail(
    val slug: String,
    val title: String,
    val description: String,
    val sizeBytes: Long,
    val bbox: GeoJsonBoundingBox?,
    val centroid: GeoJsonCoordinate?,
    val visibility: GeoJsonPublishedVisibility?,
    val moderationStatus: String?,
    val reportCount: Int?,
    val createdAt: String?,
    val updatedAt: String?,
    val geoJson: String,
    val author: GeoJsonPublishedAuthor? = null,
)

data class GeoJsonPublishedReportRequest(
    val reason: GeoJsonPublishedReportReason,
    val details: String? = null,
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("reason", reason.wireValue)
        details?.takeIf { it.isNotBlank() }?.let { put("details", it) }
    }
}

data class GeoJsonPublishedReportResponse(
    val reported: Boolean,
    val updatedExisting: Boolean,
    val moderationStatus: String,
    val reportCount: Int,
)

sealed class GeoJsonCloudException(
    message: String,
    open val statusCode: Int? = null,
    open val responseBody: String? = null,
    cause: Throwable? = null,
) : IOException(message, cause) {
    class InvalidRequest(responseBody: String?) : GeoJsonCloudException(
        message = "GeoJSON request was invalid",
        statusCode = 400,
        responseBody = responseBody,
    )

    class Unauthorized(responseBody: String?) : GeoJsonCloudException(
        message = "GeoJSON session is unauthorized",
        statusCode = 401,
        responseBody = responseBody,
    )

    class NotFound(responseBody: String?) : GeoJsonCloudException(
        message = "GeoJSON document was not found",
        statusCode = 404,
        responseBody = responseBody,
    )

    class Conflict(responseBody: String?) : GeoJsonCloudException(
        message = "The cloud plan changed. Refresh and try again.",
        statusCode = 409,
        responseBody = responseBody,
    )

    class DocumentTooLarge(responseBody: String?) : GeoJsonCloudException(
        message = "GeoJSON document exceeded the server size limit",
        statusCode = 413,
        responseBody = responseBody,
    )

    class ServerFailure(statusCode: Int, responseBody: String?) : GeoJsonCloudException(
        message = "Request failed with status $statusCode",
        statusCode = statusCode,
        responseBody = responseBody,
    )

    class UnexpectedResponse(statusCode: Int, responseBody: String?) : GeoJsonCloudException(
        message = "Request failed with unexpected status $statusCode",
        statusCode = statusCode,
        responseBody = responseBody,
    )

    class NetworkFailure(cause: IOException) : GeoJsonCloudException(
        message = "Currently offline",
        cause = cause,
    )

    class ParsingFailure(
        message: String,
        cause: Throwable,
        responseBody: String? = null,
    ) : GeoJsonCloudException(
        message = message,
        responseBody = responseBody,
        cause = cause,
    )
}

internal fun parseGeoJsonPrivateDocumentListResponse(body: String): GeoJsonPrivateDocumentListResponse =
    parseJsonObject(body, "private document list") { json ->
        GeoJsonPrivateDocumentListResponse(
            documents = json.getJSONArray("documents").toJsonObjectList().map { item ->
                GeoJsonPrivateDocumentListItem(
                    documentId = item.requireString("documentId"),
                    ownerUserId = item.requireString("ownerUserId"),
                    name = item.requireString("name"),
                    version = item.requireInt("version"),
                    permission = GeoJsonDocumentPermission.fromWireValue(item.requireString("permission")),
                    sizeBytes = item.requireLong("sizeBytes"),
                    createdAt = item.optStringOrNull("created_at")
                        ?: item.optStringOrNull("createdAt"),
                    updatedAt = item.optStringOrNull("updated_at")
                        ?: item.optStringOrNull("updatedAt"),
                    publishedSlug = item.optStringOrNull("publishedSlug"),
                    bbox = GeoJsonBoundingBox.fromJsonArray(item.optJSONArray("bbox")),
                    centroid = GeoJsonCoordinate.fromJsonArray(item.optJSONArray("centroid")),
                    restrictions = item.optStringSet("restrictions"),
                )
            },
        )
    }

internal fun parseGeoJsonPrivateDocumentDetail(body: String): GeoJsonPrivateDocumentDetail =
    parseJsonObject(body, "private document detail") { json ->
        GeoJsonPrivateDocumentDetail(
            documentId = json.requireString("documentId"),
            owner = json.getJSONObject("owner").toGeoJsonDocumentMemberUser(),
            name = json.requireString("name"),
            version = json.requireInt("version"),
            permission = GeoJsonDocumentPermission.fromWireValue(json.requireString("permission")),
            sizeBytes = json.requireLong("sizeBytes"),
            createdAt = json.requireString("createdAt"),
            updatedAt = json.requireString("updatedAt"),
            publishedSlug = json.optStringOrNull("publishedSlug"),
            bbox = GeoJsonBoundingBox.fromJsonArray(json.optJSONArray("bbox")),
            centroid = GeoJsonCoordinate.fromJsonArray(json.optJSONArray("centroid")),
            geoJson = json.extractGeoJsonPayload(),
            restrictions = json.optStringSet("restrictions"),
        )
    }

internal fun parseGeoJsonPrivateDocumentUpsertResponse(body: String): GeoJsonPrivateDocumentUpsertResponse =
    parseJsonObject(body, "private document upsert") { json ->
        GeoJsonPrivateDocumentUpsertResponse(
            documentId = json.requireString("documentId"),
            version = json.requireInt("version"),
            created = json.requireBoolean("created"),
        )
    }

internal fun parseGeoJsonPublishMetadata(body: String): GeoJsonPublishMetadata =
    parseJsonObject(body, "publish metadata") { json ->
        GeoJsonPublishMetadata(
            id = json.requireString("id"),
            sourceDocumentId = json.requireString("sourceDocumentId"),
            sourceVersion = json.requireInt("sourceVersion"),
            userId = json.requireString("userId"),
            title = json.requireString("title"),
            description = json.optStringOrBlank("description"),
            slug = json.requireString("slug"),
            sizeBytes = json.requireLong("sizeBytes"),
            bbox = GeoJsonBoundingBox.fromJsonArray(json.optJSONArray("bbox")),
            centroid = GeoJsonCoordinate.fromJsonArray(json.optJSONArray("centroid")),
            visibility = GeoJsonPublishedVisibility.fromWireValue(json.requireString("visibility")),
            moderationStatus = json.requireString("moderationStatus"),
            reportCount = json.requireInt("reportCount"),
            createdAt = json.requireString("createdAt"),
            updatedAt = json.requireString("updatedAt"),
        )
    }

internal fun parseGeoJsonPublishUpsertResponse(body: String): GeoJsonPublishUpsertResponse =
    parseJsonObject(body, "publish upsert") { json ->
        GeoJsonPublishUpsertResponse(
            publishedDocumentId = json.requireString("publishedDocumentId"),
            sourceDocumentId = json.requireString("sourceDocumentId"),
            sourceVersion = json.requireInt("sourceVersion"),
            slug = json.requireString("slug"),
            visibility = GeoJsonPublishedVisibility.fromWireValue(json.requireString("visibility")),
            created = json.requireBoolean("created"),
        )
    }

internal fun parseGeoJsonPublishedDocumentListResponse(body: String): GeoJsonPublishedDocumentListResponse =
    parseJsonObject(body, "published document list") { json ->
        GeoJsonPublishedDocumentListResponse(
            documents = json.getJSONArray("documents").toJsonObjectList().map { item ->
                GeoJsonPublishedDocumentListItem(
                    slug = item.requireString("slug"),
                    title = item.requireString("title"),
                    description = item.optStringOrBlank("description"),
                    sizeBytes = item.requireLong("sizeBytes"),
                    bbox = GeoJsonBoundingBox.fromJsonArray(item.optJSONArray("bbox")),
                    centroid = GeoJsonCoordinate.fromJsonArray(item.optJSONArray("centroid")),
                    createdAt = item.requireString("createdAt"),
                    updatedAt = item.requireString("updatedAt"),
                    author = item.optJSONObject("author")?.toGeoJsonPublishedAuthor(),
                )
            },
            limit = json.requireInt("limit"),
            offset = json.requireInt("offset"),
        )
    }

internal fun parseGeoJsonPublishedDocumentDetail(body: String): GeoJsonPublishedDocumentDetail =
    parseJsonObject(body, "published document detail") { json ->
        GeoJsonPublishedDocumentDetail(
            slug = json.requireString("slug"),
            title = json.requireString("title"),
            description = json.optStringOrBlank("description"),
            sizeBytes = json.requireLong("sizeBytes"),
            bbox = GeoJsonBoundingBox.fromJsonArray(json.optJSONArray("bbox")),
            centroid = GeoJsonCoordinate.fromJsonArray(json.optJSONArray("centroid")),
            visibility = json.optStringOrNull("visibility")
                ?.let(GeoJsonPublishedVisibility::fromWireValue),
            moderationStatus = json.optStringOrNull("moderationStatus"),
            reportCount = json.optIntOrNull("reportCount"),
            createdAt = json.optStringOrNull("createdAt"),
            updatedAt = json.optStringOrNull("updatedAt"),
            geoJson = json.extractGeoJsonPayload(),
            author = json.optJSONObject("author")?.toGeoJsonPublishedAuthor(),
        )
    }

internal fun parseGeoJsonPublishedReportResponse(body: String): GeoJsonPublishedReportResponse =
    parseJsonObject(body, "published report response") { json ->
        GeoJsonPublishedReportResponse(
            reported = json.requireBoolean("reported"),
            updatedExisting = json.requireBoolean("updatedExisting"),
            moderationStatus = json.requireString("moderationStatus"),
            reportCount = json.requireInt("reportCount"),
        )
    }

internal fun mapGeoJsonCloudException(
    statusCode: Int,
    responseBody: String?,
): GeoJsonCloudException = when (statusCode) {
    400 -> GeoJsonCloudException.InvalidRequest(responseBody)
    401 -> GeoJsonCloudException.Unauthorized(responseBody)
    404 -> GeoJsonCloudException.NotFound(responseBody)
    409 -> GeoJsonCloudException.Conflict(responseBody)
    413 -> GeoJsonCloudException.DocumentTooLarge(responseBody)
    in 500..599 -> GeoJsonCloudException.ServerFailure(statusCode, responseBody)
    else -> GeoJsonCloudException.UnexpectedResponse(statusCode, responseBody)
}

private inline fun <T> parseJsonObject(
    body: String,
    label: String,
    parser: (JSONObject) -> T,
): T {
    return try {
        parser(JSONObject(body))
    } catch (error: GeoJsonCloudException) {
        throw error
    } catch (error: Exception) {
        throw GeoJsonCloudException.ParsingFailure(
            message = "Failed to parse $label response",
            cause = error,
            responseBody = body,
        )
    }
}

private fun JSONArray.toJsonObjectList(): List<JSONObject> = buildList(length()) {
    for (index in 0 until length()) {
        add(getJSONObject(index))
    }
}

private fun JSONObject.requireString(key: String): String =
    optString(key).takeIf { it.isNotBlank() }
        ?: throw IllegalArgumentException("Missing required string field: $key")

private fun JSONObject.optStringOrNull(key: String): String? =
    optStringOrBlank(key).takeIf { it.isNotBlank() }

private fun JSONObject.optStringOrBlank(key: String): String =
    if (!has(key) || isNull(key)) "" else optString(key)

private fun JSONObject.requireInt(key: String): Int {
    if (!has(key) || isNull(key)) {
        throw IllegalArgumentException("Missing required int field: $key")
    }
    return getInt(key)
}

private fun JSONObject.optIntOrNull(key: String): Int? =
    if (!has(key) || isNull(key)) null else getInt(key)

private fun JSONObject.requireLong(key: String): Long {
    if (!has(key) || isNull(key)) {
        throw IllegalArgumentException("Missing required long field: $key")
    }
    return getLong(key)
}

private fun JSONObject.requireBoolean(key: String): Boolean {
    if (!has(key) || isNull(key)) {
        throw IllegalArgumentException("Missing required boolean field: $key")
    }
    return getBoolean(key)
}

private fun JSONObject.toGeoJsonPublishedAuthor(): GeoJsonPublishedAuthor =
    GeoJsonPublishedAuthor(
        userId = requireString("userId"),
        username = optStringOrNull("username"),
        displayName = optStringOrNull("displayName"),
        avatarPath = optStringOrNull("avatarPath"),
    )

private fun JSONObject.extractGeoJsonPayload(): String {
    listOf("geoJson", "geojson", "featureCollection").forEach { key ->
        when (val value = opt(key)) {
            is JSONObject -> return value.toString()
            is String -> if (value.isNotBlank()) return value
        }
    }
    if (optString("type") == "FeatureCollection") {
        return toString()
    }
    throw IllegalArgumentException("Published detail response did not contain a GeoJSON payload")
}
