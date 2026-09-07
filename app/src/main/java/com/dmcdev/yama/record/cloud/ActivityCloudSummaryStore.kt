package com.dmcdev.yama.record.cloud

import android.content.Context
import com.dmcdev.yama.offline.NavRegion
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** Offline cache for remote summaries. Raw GPX remains download-on-demand. */
internal class ActivityCloudSummaryStore(private val filesDir: File) {
    constructor(context: Context) : this(context.filesDir)

    fun load(userId: String): List<ActivityCloudSummary> = runCatching {
        val file = cacheFile(userId)
        if (!file.exists()) return emptyList()
        val activities = JSONObject(file.readText()).optJSONArray("activities") ?: JSONArray()
        buildList {
            for (index in 0 until activities.length()) add(
                activities.getJSONObject(index).toSummary()
            )
        }
    }.getOrDefault(emptyList())

    fun remove(userId: String, activityId: String) {
        val summaries = load(userId)
        if (summaries.none { it.activityId == activityId }) return
        save(userId, summaries.filterNot { it.activityId == activityId })
    }

    fun save(
        userId: String,
        remoteSummaries: List<ActivityCloudSummary>,
        regionRoot: NavRegion? = null
    ) {
        val cachedById = load(userId).associateBy(ActivityCloudSummary::activityId)
        val catalog = regionRoot?.let(::CloudRegionCatalog)
        val summaries = remoteSummaries.map { remote ->
            enrichRegionInference(remote, cachedById[remote.activityId], catalog)
        }
        val file = cacheFile(userId)
        file.parentFile?.mkdirs()
        val payload = JSONObject().put("activities", JSONArray().apply {
            summaries.forEach { summary -> put(summary.toJson()) }
        })
        val temp = File(file.parentFile, "${file.name}.tmp")
        temp.writeText(payload.toString())
        check(temp.renameTo(file)) { "Failed to persist activity cloud summaries." }
    }

    private fun enrichRegionInference(
        remote: ActivityCloudSummary,
        cached: ActivityCloudSummary?,
        catalog: CloudRegionCatalog?,
    ): ActivityCloudSummary {
        if (catalog == null) return cached?.takeIf { it.sameLocationAs(remote) }?.copyFrom(remote)
            ?: remote
        if (cached != null && cached.sameLocationAs(remote)) {
            if (cached.inferredRegionId != null &&
                cached.regionCatalogFingerprint == catalog.fingerprint &&
                cached.inferredRegionBoundsFingerprint == catalog.regionFingerprint(cached.inferredRegionId)
            ) return cached.copyFrom(remote)
            if (cached.isRegionUnmatched && cached.regionCatalogFingerprint == catalog.fingerprint) {
                return cached.copyFrom(remote)
            }
        }
        val inferred = catalog.resolve(CloudRegionGeometry(remote.bbox, remote.centroid))
        return if (inferred == null) {
            remote.copy(isRegionUnmatched = true, regionCatalogFingerprint = catalog.fingerprint)
        } else {
            remote.copy(
                inferredRegionId = inferred.metadata.regionId,
                inferredRegionLabel = inferred.metadata.regionName,
                inferredRegionBoundsFingerprint = inferred.boundsFingerprint,
                regionCatalogFingerprint = catalog.fingerprint,
            )
        }
    }

    private fun ActivityCloudSummary.copyFrom(remote: ActivityCloudSummary): ActivityCloudSummary =
        copy(
            name = remote.name,
            version = remote.version,
            sizeBytes = remote.sizeBytes,
            startedAt = remote.startedAt,
            endedAt = remote.endedAt,
            bbox = remote.bbox,
            centroid = remote.centroid,
            createdAt = remote.createdAt,
            updatedAt = remote.updatedAt,
        )

    private fun ActivityCloudSummary.sameLocationAs(other: ActivityCloudSummary): Boolean =
        bbox == other.bbox && centroid == other.centroid

    private fun cacheFile(userId: String): File = File(
        File(filesDir, "activity_cloud_summaries"),
        "${ActivityCloudStateStore.sha256(userId.toByteArray())}.json",
    )
}

private fun JSONObject.toSummary(): ActivityCloudSummary = ActivityCloudSummary(
    activityId = getString("activityId"),
    name = optString("name", "Untitled"),
    version = getInt("version"),
    sizeBytes = getLong("sizeBytes"),
    startedAt = optString("startedAt").takeIf(String::isNotBlank),
    endedAt = optString("endedAt").takeIf(String::isNotBlank),
    bbox = optJSONArray("bbox")?.toDoubleListOrNull(4),
    centroid = optJSONArray("centroid")?.toDoubleListOrNull(2),
    createdAt = getString("createdAt"),
    updatedAt = getString("updatedAt"),
    inferredRegionId = optString("inferredRegionId").takeIf(String::isNotBlank),
    inferredRegionLabel = optString("inferredRegionLabel").takeIf(String::isNotBlank),
    inferredRegionBoundsFingerprint = optString("inferredRegionBoundsFingerprint").takeIf(String::isNotBlank),
    regionCatalogFingerprint = optString("regionCatalogFingerprint").takeIf(String::isNotBlank),
    isRegionUnmatched = optBoolean("isRegionUnmatched", false),
)

private fun ActivityCloudSummary.toJson(): JSONObject = JSONObject().apply {
    put("activityId", activityId)
    put("name", name)
    put("version", version)
    put("sizeBytes", sizeBytes)
    put("startedAt", startedAt)
    put("endedAt", endedAt)
    put("bbox", bbox?.let(::JSONArray))
    put("centroid", centroid?.let(::JSONArray))
    put("createdAt", createdAt)
    put("updatedAt", updatedAt)
    put("inferredRegionId", inferredRegionId)
    put("inferredRegionLabel", inferredRegionLabel)
    put("inferredRegionBoundsFingerprint", inferredRegionBoundsFingerprint)
    put("regionCatalogFingerprint", regionCatalogFingerprint)
    put("isRegionUnmatched", isRegionUnmatched)
}

private fun JSONArray.toDoubleListOrNull(expectedSize: Int): List<Double>? =
    takeIf { length() == expectedSize }?.let { array ->
        buildList { for (index in 0 until array.length()) add(array.getDouble(index)) }
    }
