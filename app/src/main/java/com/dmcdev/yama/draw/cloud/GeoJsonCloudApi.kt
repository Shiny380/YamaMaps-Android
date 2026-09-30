package com.dmcdev.yama.draw.cloud

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException

private const val JSON_MEDIA_TYPE = "application/json; charset=utf-8"
private const val GEOJSON_MEDIA_TYPE = "application/geo+json; charset=utf-8"

class GeoJsonCloudApi(
    private val httpClient: OkHttpClient,
) : GeoJsonPrivateCloudDataSource, GeoJsonPublishCloudDataSource, GeoJsonSharingCloudDataSource {
    override suspend fun listPrivateDocuments(): GeoJsonPrivateDocumentListResponse {
        val response = executeGeoJsonRequest(
            httpClient = httpClient,
            request = Request.Builder()
                .url(com.dmcdev.yama.utils.getGeoJsonPrivateListURL())
                .get()
                .build(),
        )
        return parseGeoJsonPrivateDocumentListResponse(response.body)
    }

    override suspend fun getPrivateDocument(
        documentId: String,
        shareToken: String?,
    ): GeoJsonPrivateDocumentDetail {
        val response = executeGeoJsonRequest(
            httpClient = httpClient,
            request = Request.Builder()
                .url(com.dmcdev.yama.utils.getGeoJsonPrivateDocumentURL(documentId))
                .applyGeoJsonShareToken(shareToken)
                .get()
                .build(),
        )
        return parseGeoJsonPrivateDocumentDetail(response.body)
    }

    override suspend fun downloadPrivateDocument(
        documentId: String,
        shareToken: String?,
    ): String {
        return executeGeoJsonRequest(
            httpClient = httpClient,
            request = Request.Builder()
                .url(com.dmcdev.yama.utils.getGeoJsonPrivateDocumentDownloadURL(documentId))
                .applyGeoJsonShareToken(shareToken)
                .get()
                .build(),
        ).body
    }

    override suspend fun createPrivateDocument(geoJson: String): GeoJsonPrivateDocumentUpsertResponse {
        val response = executeGeoJsonRequest(
            httpClient = httpClient,
            request = Request.Builder()
                .url(com.dmcdev.yama.utils.getGeoJsonPrivateCreateURL())
                .post(geoJson.toRequestBody(GEOJSON_MEDIA_TYPE.toMediaType()))
                .build(),
        )
        return parseGeoJsonPrivateDocumentUpsertResponse(response.body)
    }

    override suspend fun updatePrivateDocument(
        documentId: String,
        geoJson: String,
        expectedVersion: Int?,
        shareToken: String?,
    ): GeoJsonPrivateDocumentUpsertResponse {
        val response = executeGeoJsonRequest(
            httpClient = httpClient,
            request = Request.Builder()
                .url(com.dmcdev.yama.utils.getGeoJsonPrivateDocumentURL(documentId))
                .applyGeoJsonShareToken(shareToken)
                .apply { expectedVersion?.let { header("If-Match", "\"$it\"") } }
                .put(geoJson.toRequestBody(GEOJSON_MEDIA_TYPE.toMediaType()))
                .build(),
        )
        return parseGeoJsonPrivateDocumentUpsertResponse(response.body)
    }

    override suspend fun deletePrivateDocument(documentId: String, expectedVersion: Int?) {
        executeGeoJsonRequest(
            httpClient = httpClient,
            request = Request.Builder()
                .url(com.dmcdev.yama.utils.getGeoJsonPrivateDocumentURL(documentId))
                .apply { expectedVersion?.let { header("If-Match", "\"$it\"") } }
                .delete()
                .build(),
        )
    }

    override suspend fun getPublishMetadata(documentId: String): GeoJsonPublishMetadata {
        val response = executeGeoJsonRequest(
            httpClient = httpClient,
            request = Request.Builder()
                .url(com.dmcdev.yama.utils.getGeoJsonPublishURL(documentId))
                .get()
                .build(),
        )
        return parseGeoJsonPublishMetadata(response.body)
    }

    override suspend fun publishOrRebuildDocument(
        documentId: String,
        requestBody: GeoJsonPublishUpsertRequest?,
        expectedVersion: Int?,
    ): GeoJsonPublishUpsertResponse {
        val request = Request.Builder()
            .url(com.dmcdev.yama.utils.getGeoJsonPublishURL(documentId))
            .apply { expectedVersion?.let { header("If-Match", "\"$it\"") } }
            .put(
                requestBody
                    ?.toJson()
                    ?.toString()
                    ?.toRequestBody(JSON_MEDIA_TYPE.toMediaType())
                    ?: ByteArray(0).toRequestBody(JSON_MEDIA_TYPE.toMediaType()),
            )
            .build()
        val response = executeGeoJsonRequest(httpClient = httpClient, request = request)
        return parseGeoJsonPublishUpsertResponse(response.body)
    }

    override suspend fun patchPublishMetadata(
        documentId: String,
        requestBody: GeoJsonPublishMetadataPatchRequest,
    ) {
        executeGeoJsonRequest(
            httpClient = httpClient,
            request = Request.Builder()
                .url(com.dmcdev.yama.utils.getGeoJsonPublishURL(documentId))
                .patch(requestBody.toJson().toString().toRequestBody(JSON_MEDIA_TYPE.toMediaType()))
                .build(),
        )
    }

    override suspend fun unpublishDocument(documentId: String) {
        executeGeoJsonRequest(
            httpClient = httpClient,
            request = Request.Builder()
                .url(com.dmcdev.yama.utils.getGeoJsonPublishURL(documentId))
                .delete()
                .build(),
        )
    }

    override suspend fun listDocumentMembers(documentId: String): GeoJsonDocumentMembersResponse {
        val response = executeGeoJsonRequest(
            httpClient = httpClient,
            request = Request.Builder()
                .url(com.dmcdev.yama.utils.getGeoJsonDocumentMembersURL(documentId))
                .get()
                .build(),
        )
        return parseGeoJsonDocumentMembersResponse(response.body)
    }

    override suspend fun putDocumentMember(
        documentId: String,
        userId: String,
        permission: GeoJsonDocumentPermission,
        restrictions: Set<String>,
    ) {
        val body = org.json.JSONObject()
            .put("permission", permission.wireValue)
            .put("restrictions", org.json.JSONArray(restrictions.toList()))
            .toString()
            .toRequestBody(JSON_MEDIA_TYPE.toMediaType())
        executeGeoJsonRequest(
            httpClient = httpClient,
            request = Request.Builder()
                .url(com.dmcdev.yama.utils.getGeoJsonDocumentMemberURL(documentId, userId))
                .put(body)
                .build(),
        )
    }

    override suspend fun deleteDocumentMember(documentId: String, userId: String) {
        executeGeoJsonRequest(
            httpClient = httpClient,
            request = Request.Builder()
                .url(com.dmcdev.yama.utils.getGeoJsonDocumentMemberURL(documentId, userId))
                .delete()
                .build(),
        )
    }

    override suspend fun searchUsers(query: String): List<GeoJsonUserSearchResult> {
        val response = executeGeoJsonRequest(
            httpClient = httpClient,
            request = Request.Builder()
                .url(com.dmcdev.yama.utils.getUserSearchURL(query))
                .get()
                .build(),
        )
        return parseGeoJsonUserSearchResponse(response.body)
    }

    override suspend fun listDocumentShareLinks(
        documentId: String,
    ): List<GeoJsonDocumentShareLink> {
        val response = executeGeoJsonRequest(
            httpClient = httpClient,
            request = Request.Builder()
                .url(com.dmcdev.yama.utils.getGeoJsonDocumentShareLinksURL(documentId))
                .get()
                .build(),
        )
        return parseGeoJsonDocumentShareLinksResponse(response.body)
    }

    override suspend fun createDocumentShareLink(
        documentId: String,
        name: String,
        permission: GeoJsonDocumentPermission,
        expiresAt: String?,
        restrictions: Set<String>,
    ): GeoJsonDocumentShareLink {
        require(permission != GeoJsonDocumentPermission.MANAGER) {
            "Share links only support viewer or editor permission"
        }
        val normalizedName = name.trim()
        require(normalizedName.isNotEmpty() && normalizedName.length <= 50) {
            "Share link name must be 1-50 characters"
        }
        val json = org.json.JSONObject()
            .put("name", normalizedName)
            .put("permission", permission.wireValue)
            .put("restrictions", org.json.JSONArray(restrictions.toList()))
            .put("expiresAt", expiresAt ?: org.json.JSONObject.NULL)
        val response = executeGeoJsonRequest(
            httpClient = httpClient,
            request = Request.Builder()
                .url(com.dmcdev.yama.utils.getGeoJsonDocumentShareLinksURL(documentId))
                .post(json.toString().toRequestBody(JSON_MEDIA_TYPE.toMediaType()))
                .build(),
        )
        return parseGeoJsonDocumentShareLinkResponse(response.body)
    }

    override suspend fun patchDocumentShareLink(
        documentId: String,
        linkId: String,
        name: String,
        expiresAt: String?,
        restrictions: Set<String>,
    ): GeoJsonDocumentShareLink {
        val normalizedName = name.trim()
        require(normalizedName.isNotEmpty() && normalizedName.length <= 50) {
            "Share link name must be 1-50 characters"
        }
        val json = org.json.JSONObject()
            .put("name", normalizedName)
            .put("restrictions", org.json.JSONArray(restrictions.toList()))
            .put("expiresAt", expiresAt ?: org.json.JSONObject.NULL)
        val response = executeGeoJsonRequest(
            httpClient = httpClient,
            request = Request.Builder()
                .url(com.dmcdev.yama.utils.getGeoJsonDocumentShareLinkURL(documentId, linkId))
                .patch(json.toString().toRequestBody(JSON_MEDIA_TYPE.toMediaType()))
                .build(),
        )
        return parseGeoJsonDocumentShareLinkResponse(response.body)
    }

    override suspend fun revokeDocumentShareLink(documentId: String, linkId: String) {
        executeGeoJsonRequest(
            httpClient = httpClient,
            request = Request.Builder()
                .url(com.dmcdev.yama.utils.getGeoJsonDocumentShareLinkURL(documentId, linkId))
                .delete()
                .build(),
        )
    }
}

private fun Request.Builder.applyGeoJsonShareToken(shareToken: String?): Request.Builder = apply {
    shareToken?.takeIf(String::isNotBlank)?.let { header("X-GeoJSON-Share-Token", it) }
}

internal data class GeoJsonHttpResponse(
    val code: Int,
    val body: String,
)

internal suspend fun executeGeoJsonRequest(
    httpClient: OkHttpClient,
    request: Request,
): GeoJsonHttpResponse = withContext(Dispatchers.IO) {
    try {
        httpClient.newCall(request).execute().use { response ->
            val body = response.body.string()
            if (!response.isSuccessful) {
                throw mapGeoJsonCloudException(
                    statusCode = response.code,
                    responseBody = body,
                )
            }
            GeoJsonHttpResponse(
                code = response.code,
                body = body,
            )
        }
    } catch (error: GeoJsonCloudException) {
        throw error
    } catch (error: IOException) {
        throw GeoJsonCloudException.NetworkFailure(error)
    }
}
