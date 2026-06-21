package com.dmcdev.yama.draw.cloud

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

private const val JSON_MEDIA_TYPE = "application/json; charset=utf-8"

class PublishedGeoJsonApi(
    private val httpClient: OkHttpClient,
) {
    suspend fun listPublishedDocuments(
        query: GeoJsonPublishedListQuery = GeoJsonPublishedListQuery(),
    ): GeoJsonPublishedDocumentListResponse {
        val response = executeGeoJsonRequest(
            httpClient = httpClient,
            request = Request.Builder()
                .url(
                    com.dmcdev.yama.utils.getPublishedGeoJsonListURL(
                        title = query.title,
                        bbox = query.bbox?.toQueryValue(),
                        limit = query.limit,
                        offset = query.offset,
                    ),
                )
                .get()
                .build(),
        )
        return parseGeoJsonPublishedDocumentListResponse(response.body)
    }

    suspend fun getPublishedDocument(slug: String): GeoJsonPublishedDocumentDetail {
        val response = executeGeoJsonRequest(
            httpClient = httpClient,
            request = Request.Builder()
                .url(com.dmcdev.yama.utils.getPublishedGeoJsonDetailURL(slug))
                .get()
                .build(),
        )
        return parseGeoJsonPublishedDocumentDetail(response.body)
    }

    suspend fun downloadPublishedDocumentGeoJson(slug: String): String {
        return executeGeoJsonRequest(
            httpClient = httpClient,
            request = Request.Builder()
                .url(com.dmcdev.yama.utils.getPublishedGeoJsonDownloadURL(slug))
                .get()
                .build(),
        ).body
    }

    suspend fun reportPublishedDocument(
        slug: String,
        requestBody: GeoJsonPublishedReportRequest,
    ): GeoJsonPublishedReportResponse {
        val response = executeGeoJsonRequest(
            httpClient = httpClient,
            request = Request.Builder()
                .url(com.dmcdev.yama.utils.getPublishedGeoJsonReportURL(slug))
                .post(requestBody.toJson().toString().toRequestBody(JSON_MEDIA_TYPE.toMediaType()))
                .build(),
        )
        return parseGeoJsonPublishedReportResponse(response.body)
    }
}
