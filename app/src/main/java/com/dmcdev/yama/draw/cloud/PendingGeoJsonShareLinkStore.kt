package com.dmcdev.yama.draw.cloud

import android.content.Context

class PendingGeoJsonShareLinkStore(context: Context) {
    private val preferences = context.applicationContext.getSharedPreferences(
        PREFS_NAME,
        Context.MODE_PRIVATE,
    )

    fun load(): PendingGeoJsonShareLink? {
        val documentId = preferences.getString(KEY_DOCUMENT_ID, null)
            ?.takeIf(String::isNotBlank)
            ?: return null
        val token = preferences.getString(KEY_TOKEN, null)
            ?.takeIf(String::isNotBlank)
            ?: return null
        return PendingGeoJsonShareLink(documentId = documentId, token = token)
    }

    fun save(link: PendingGeoJsonShareLink) {
        preferences.edit()
            .putString(KEY_DOCUMENT_ID, link.documentId)
            .putString(KEY_TOKEN, link.token)
            .apply()
    }

    fun clear() {
        preferences.edit()
            .remove(KEY_DOCUMENT_ID)
            .remove(KEY_TOKEN)
            .apply()
    }

    private companion object {
        const val PREFS_NAME = "pending_geojson_share_link"
        const val KEY_DOCUMENT_ID = "document_id"
        const val KEY_TOKEN = "token"
    }
}
