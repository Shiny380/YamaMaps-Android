package com.dmcdev.yama.record

import org.json.JSONObject
import java.io.File

/** Metadata for raw imported GPX files. Keeps Yama-only fields outside source bytes. */
internal class RecordingMetadataStore(private val filesDir: File) {
    fun load(file: File): RecordingRegionMetadata? = runCatching {
        val json = JSONObject(sidecar(file).readText())
        RecordingRegionMetadata(
            regionId = json.optString("regionId").takeIf(String::isNotBlank),
            regionName = json.optString("regionName").takeIf(String::isNotBlank),
            regionSlug = json.optString("regionSlug").takeIf(String::isNotBlank),
            source = json.getString("source"),
            mapOpenKey = json.optString("mapOpenKey").takeIf(String::isNotBlank),
        )
    }.getOrNull()

    fun save(file: File, metadata: RecordingRegionMetadata) {
        sidecar(file).apply {
            parentFile?.mkdirs()
            writeText(JSONObject().apply {
                put("regionId", metadata.regionId)
                put("regionName", metadata.regionName)
                put("regionSlug", metadata.regionSlug)
                put("source", metadata.source)
                put("mapOpenKey", metadata.mapOpenKey)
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
