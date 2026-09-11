package com.dmcdev.yama.record

import org.json.JSONObject
import java.io.File

/** Cached list metadata for saved GPX files. Keeps library listing off full GPX parsing. */
internal class RecordingMetadataStore(private val filesDir: File) {
    fun load(file: File): RecordingRegionMetadata? = readJson(file)?.toRegionMetadata()

    fun loadSummary(file: File): SavedRouteRecording? = runCatching {
        val json = readJson(file) ?: return null
        if (json.optLong("sourceLastModifiedAtEpochMs", Long.MIN_VALUE) != file.lastModified() ||
            !json.has("name") ||
            !json.has("savedAtEpochMs") ||
            !json.has("updatedAtEpochMs") ||
            !json.has("notes")
        ) {
            return null
        }
        val regionMetadata = json.toRegionMetadata() ?: return null
        SavedRouteRecording(
            id = file.absolutePath,
            name = json.getString("name"),
            savedAtEpochMs = json.getLong("savedAtEpochMs"),
            updatedAtEpochMs = json.getLong("updatedAtEpochMs"),
            backingFile = file,
            regionMetadata = regionMetadata,
            notes = json.getString("notes"),
        )
    }.getOrNull()

    fun save(recording: SavedRouteRecording) {
        val file = recording.backingFile
        sidecar(file).apply {
            parentFile?.mkdirs()
            writeText(JSONObject().apply {
                put("name", recording.name)
                put("savedAtEpochMs", recording.savedAtEpochMs)
                put("updatedAtEpochMs", recording.updatedAtEpochMs)
                put("notes", recording.notes)
                put("sourceLastModifiedAtEpochMs", file.lastModified())
                putRegionMetadata(recording.regionMetadata)
            }.toString())
        }
    }

    fun move(oldFile: File, newFile: File) {
        val old = sidecar(oldFile)
        if (old.exists()) old.renameTo(sidecar(newFile))
    }

    fun remove(file: File) {
        sidecar(file).delete()
    }

    private fun readJson(file: File): JSONObject? = runCatching {
        JSONObject(sidecar(file).readText())
    }.getOrNull()

    private fun JSONObject.toRegionMetadata(): RecordingRegionMetadata? = runCatching {
        RecordingRegionMetadata(
            regionId = optString("regionId").takeIf(String::isNotBlank),
            regionName = optString("regionName").takeIf(String::isNotBlank),
            regionSlug = optString("regionSlug").takeIf(String::isNotBlank),
            source = getString("source"),
            mapOpenKey = optString("mapOpenKey").takeIf(String::isNotBlank),
            bounds = if (has("boundsNorth")) {
                RegionBoundsSnapshot(
                    north = getDouble("boundsNorth"),
                    east = getDouble("boundsEast"),
                    south = getDouble("boundsSouth"),
                    west = getDouble("boundsWest"),
                )
            } else {
                null
            },
        )
    }.getOrNull()

    private fun JSONObject.putRegionMetadata(metadata: RecordingRegionMetadata) {
        put("regionId", metadata.regionId)
        put("regionName", metadata.regionName)
        put("regionSlug", metadata.regionSlug)
        put("source", metadata.source)
        put("mapOpenKey", metadata.mapOpenKey)
        metadata.bounds?.let { bounds ->
            put("boundsNorth", bounds.north)
            put("boundsEast", bounds.east)
            put("boundsSouth", bounds.south)
            put("boundsWest", bounds.west)
        }
    }

    private fun sidecar(file: File): File = File(
        File(filesDir, "route_metadata"),
        "${ActivityFileKey.hash(file.absolutePath)}.json",
    )
}

private object ActivityFileKey {
    fun hash(value: String): String = java.security.MessageDigest.getInstance("SHA-256")
        .digest(value.toByteArray())
        .joinToString("") { "%02x".format(it) }
}
