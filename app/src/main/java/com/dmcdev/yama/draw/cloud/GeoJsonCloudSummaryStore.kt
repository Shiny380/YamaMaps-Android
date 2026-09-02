package com.dmcdev.yama.draw.cloud

import android.content.Context
import com.dmcdev.yama.offline.NavRegion
import com.dmcdev.yama.record.cloud.ActivityCloudStateStore
import com.dmcdev.yama.record.cloud.CloudRegionCatalog
import com.dmcdev.yama.record.cloud.CloudRegionGeometry
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** Offline cache for private cloud plan metadata. GeoJSON stays download-on-restore. */
class GeoJsonCloudSummaryStore(private val filesDir: File) {
    constructor(context: Context) : this(context.filesDir)

    fun load(userId: String): List<GeoJsonPrivateDocumentListItem> = runCatching {
        val file = cacheFile(userId)
        if (!file.exists()) return emptyList()
        val documents = JSONObject(file.readText()).optJSONArray("documents") ?: JSONArray()
        buildList {
            for (index in 0 until documents.length()) add(
                documents.getJSONObject(index).toSummary()
            )
        }
    }.getOrDefault(emptyList())

    fun refreshInferredRegions(userId: String, regionRoot: NavRegion?) {
        if (regionRoot == null) return
        load(userId).takeIf { it.isNotEmpty() }?.let { save(userId, it, regionRoot) }
    }

    fun save(
        userId: String,
        remoteDocuments: List<GeoJsonPrivateDocumentListItem>,
        regionRoot: NavRegion? = null,
    ) {
        val cachedById = load(userId).associateBy(GeoJsonPrivateDocumentListItem::documentId)
        val catalog = regionRoot?.let(::CloudRegionCatalog)
        val summaries = remoteDocuments.map { remote ->
            enrichInference(remote, cachedById[remote.documentId], catalog)
        }
        val file = cacheFile(userId)
        file.parentFile?.mkdirs()
        val temp = File(file.parentFile, "${file.name}.tmp")
        temp.writeText(JSONObject().put("documents", JSONArray().apply {
            summaries.forEach { put(it.toJson()) }
        }).toString())
        check(temp.renameTo(file)) { "Failed to persist cloud plan summaries." }
    }

    private fun enrichInference(
        remote: GeoJsonPrivateDocumentListItem,
        cached: GeoJsonPrivateDocumentListItem?,
        catalog: CloudRegionCatalog?,
    ): GeoJsonPrivateDocumentListItem {
        if (catalog == null) return cached?.takeIf { it.sameGeometryAs(remote) }?.copyFrom(remote)
            ?: remote
        if (cached != null && cached.sameGeometryAs(remote)) {
            if (cached.inferredRegionId != null &&
                cached.regionCatalogFingerprint == catalog.fingerprint &&
                cached.inferredRegionBoundsFingerprint == catalog.regionFingerprint(cached.inferredRegionId)
            ) return cached.copyFrom(remote)
            if (cached.isRegionUnmatched && cached.regionCatalogFingerprint == catalog.fingerprint) {
                return cached.copyFrom(remote)
            }
        }
        val inferred =
            catalog.resolve(CloudRegionGeometry(remote.bbox?.toList(), remote.centroid?.toList()))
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

    private fun GeoJsonPrivateDocumentListItem.sameGeometryAs(other: GeoJsonPrivateDocumentListItem) =
        bbox == other.bbox && centroid == other.centroid

    private fun GeoJsonPrivateDocumentListItem.copyFrom(remote: GeoJsonPrivateDocumentListItem) =
        copy(
            name = remote.name,
            version = remote.version,
            sizeBytes = remote.sizeBytes,
            createdAt = remote.createdAt,
            updatedAt = remote.updatedAt,
            publishedSlug = remote.publishedSlug,
            bbox = remote.bbox,
            centroid = remote.centroid,
        )

    private fun cacheFile(userId: String) = File(
        File(filesDir, "geojson_cloud_summaries"),
        "${ActivityCloudStateStore.sha256(userId.toByteArray())}.json",
    )
}

private fun JSONObject.toSummary() = GeoJsonPrivateDocumentListItem(
    documentId = getString("documentId"),
    name = getString("name"),
    version = getInt("version"),
    sizeBytes = getLong("sizeBytes"),
    createdAt = optString("createdAt").takeIf(String::isNotBlank),
    updatedAt = optString("updatedAt").takeIf(String::isNotBlank),
    publishedSlug = optString("publishedSlug").takeIf(String::isNotBlank),
    bbox = GeoJsonBoundingBox.fromJsonArray(optJSONArray("bbox")),
    centroid = GeoJsonCoordinate.fromJsonArray(optJSONArray("centroid")),
    inferredRegionId = optString("inferredRegionId").takeIf(String::isNotBlank),
    inferredRegionLabel = optString("inferredRegionLabel").takeIf(String::isNotBlank),
    inferredRegionBoundsFingerprint = optString("inferredRegionBoundsFingerprint").takeIf(String::isNotBlank),
    regionCatalogFingerprint = optString("regionCatalogFingerprint").takeIf(String::isNotBlank),
    isRegionUnmatched = optBoolean("isRegionUnmatched"),
)

private fun GeoJsonPrivateDocumentListItem.toJson() = JSONObject().apply {
    put("documentId", documentId)
    put("name", name)
    put("version", version)
    put("sizeBytes", sizeBytes)
    put("createdAt", createdAt)
    put("updatedAt", updatedAt)
    put("publishedSlug", publishedSlug)
    put("bbox", bbox?.toList()?.let(::JSONArray))
    put("centroid", centroid?.toList()?.let(::JSONArray))
    put("inferredRegionId", inferredRegionId)
    put("inferredRegionLabel", inferredRegionLabel)
    put("inferredRegionBoundsFingerprint", inferredRegionBoundsFingerprint)
    put("regionCatalogFingerprint", regionCatalogFingerprint)
    put("isRegionUnmatched", isRegionUnmatched)
}
