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
    private val lock = Any()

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

    fun refreshInferredRegions(userId: String, regionRoot: NavRegion?) = synchronized(lock) {
        if (regionRoot == null) return@synchronized
        load(userId).takeIf { it.isNotEmpty() }?.let { save(userId, it, regionRoot) }
    }

    fun upsert(userId: String, summary: GeoJsonPrivateDocumentListItem) = synchronized(lock) {
        val summaries = load(userId).toMutableList()
        val existingIndex = summaries.indexOfFirst { it.documentId == summary.documentId }
        if (existingIndex >= 0) {
            summaries[existingIndex] = summaries[existingIndex].copy(
                owner = summary.owner ?: summaries[existingIndex].owner,
                name = summary.name,
                version = summary.version,
                sizeBytes = summary.sizeBytes,
                restrictions = summary.restrictions,
            )
        } else {
            summaries += summary
        }
        write(userId, summaries)
    }

    fun remove(userId: String, documentId: String) = synchronized(lock) {
        write(userId, load(userId).filterNot { it.documentId == documentId })
    }

    fun save(
        userId: String,
        remoteDocuments: List<GeoJsonPrivateDocumentListItem>,
        regionRoot: NavRegion? = null,
    ) = synchronized(lock) {
        val cachedById = load(userId).associateBy(GeoJsonPrivateDocumentListItem::documentId)
        val catalog = regionRoot?.let(::CloudRegionCatalog)
        val summaries = remoteDocuments.map { remote ->
            enrichInference(remote, cachedById[remote.documentId], catalog)
        }
        write(userId, summaries)
    }

    private fun write(userId: String, summaries: List<GeoJsonPrivateDocumentListItem>) {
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
            ownerUserId = remote.ownerUserId,
            name = remote.name,
            version = remote.version,
            permission = remote.permission,
            sizeBytes = remote.sizeBytes,
            createdAt = remote.createdAt,
            updatedAt = remote.updatedAt,
            publishedSlug = remote.publishedSlug,
            bbox = remote.bbox,
            centroid = remote.centroid,
            restrictions = remote.restrictions,
        )

    private fun cacheFile(userId: String) = File(
        File(filesDir, "geojson_cloud_summaries"),
        "${ActivityCloudStateStore.sha256(userId.toByteArray())}.json",
    )
}

private fun JSONObject.toSummary() = GeoJsonPrivateDocumentListItem(
    documentId = getString("documentId"),
    ownerUserId = optString("ownerUserId").takeIf(String::isNotBlank),
    owner = optJSONObject("owner")?.toGeoJsonDocumentMemberUser(),
    name = getString("name"),
    version = getInt("version"),
    permission = optString("permission").takeIf(String::isNotBlank)
        ?.let(GeoJsonDocumentPermission::fromWireValue)
        ?: GeoJsonDocumentPermission.MANAGER,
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
    restrictions = optStringSet("restrictions"),
)

private fun GeoJsonPrivateDocumentListItem.toJson() = JSONObject().apply {
    put("documentId", documentId)
    put("ownerUserId", ownerUserId)
    owner?.let { owner ->
        put("owner", JSONObject().apply {
            put("userId", owner.userId)
            put("username", owner.username)
            put("displayName", owner.displayName)
            put("avatarPath", owner.avatarPath)
        })
    }
    put("name", name)
    put("version", version)
    put("permission", permission.wireValue)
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
    put("restrictions", JSONArray(restrictions.toList()))
}
