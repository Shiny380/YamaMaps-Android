package com.dmcdev.yama.record.cloud

import com.dmcdev.yama.utils.getActivityDeleteUrl
import com.dmcdev.yama.utils.getActivityGpxDownloadUrl
import com.dmcdev.yama.utils.getActivityListUrl
import com.dmcdev.yama.utils.getActivityUploadUrl
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException

private const val GPX_MEDIA_TYPE = "application/gpx+xml"

interface ActivityCloudDataSource {
    suspend fun create(activityId: String, gpxBytes: ByteArray): ActivityCloudUpsertResponse
    suspend fun replace(activityId: String, gpxBytes: ByteArray): ActivityCloudUpsertResponse
    suspend fun delete(activityId: String)
    suspend fun list(): ActivityCloudListResponse
    suspend fun downloadGpx(activityId: String): ByteArray
}

class ActivityCloudApi(
    private val httpClient: OkHttpClient,
) : ActivityCloudDataSource {
    override suspend fun create(
        activityId: String,
        gpxBytes: ByteArray
    ): ActivityCloudUpsertResponse =
        executeActivityRequest(
            httpClient,
            Request.Builder()
                .url(getActivityUploadUrl(activityId))
                .post(gpxBytes.toRequestBody(GPX_MEDIA_TYPE.toMediaType()))
                .build(),
        ).let { response -> parseActivityCloudUpsertResponse(response.body) }

    override suspend fun replace(
        activityId: String,
        gpxBytes: ByteArray
    ): ActivityCloudUpsertResponse =
        executeActivityRequest(
            httpClient,
            Request.Builder()
                .url(getActivityUploadUrl(activityId))
                .put(gpxBytes.toRequestBody(GPX_MEDIA_TYPE.toMediaType()))
                .build(),
        ).let { response -> parseActivityCloudUpsertResponse(response.body) }

    override suspend fun delete(activityId: String) {
        executeActivityRequest(
            httpClient,
            Request.Builder().url(getActivityDeleteUrl(activityId)).delete().build(),
        )
    }

    override suspend fun list(): ActivityCloudListResponse = executeActivityRequest(
        httpClient,
        Request.Builder().url(getActivityListUrl()).get().build(),
    ).let { response -> parseActivityCloudListResponse(response.body) }

    override suspend fun downloadGpx(activityId: String): ByteArray = withContext(Dispatchers.IO) {
        try {
            httpClient.newCall(
                Request.Builder().url(getActivityGpxDownloadUrl(activityId)).get().build(),
            ).execute().use { response ->
                if (!response.isSuccessful) throw mapActivityCloudException(response.code)
                response.body.bytes()
            }
        } catch (error: ActivityCloudException) {
            throw error
        } catch (error: IOException) {
            throw ActivityCloudException.NetworkFailure(error)
        }
    }
}

internal data class ActivityHttpResponse(val code: Int, val body: String)

internal suspend fun executeActivityRequest(
    httpClient: OkHttpClient,
    request: Request,
): ActivityHttpResponse = withContext(Dispatchers.IO) {
    try {
        httpClient.newCall(request).execute().use { response ->
            val body = response.body.string()
            if (!response.isSuccessful) throw mapActivityCloudException(response.code)
            ActivityHttpResponse(response.code, body)
        }
    } catch (error: ActivityCloudException) {
        throw error
    } catch (error: IOException) {
        throw ActivityCloudException.NetworkFailure(error)
    }
}
