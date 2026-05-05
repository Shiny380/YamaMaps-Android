package com.dmcdev.yama.files
import com.dmcdev.yama.*
import com.dmcdev.yama.R
import com.dmcdev.yama.BuildConfig


import android.content.Intent
import android.net.Uri
import java.util.Locale

internal enum class ExternalFileOpenKind {
    GPX,
    GEOJSON,
}

internal data class ExternalFileOpenRequest(
    val requestToken: String,
    val uri: Uri,
    val kind: ExternalFileOpenKind,
    val mimeType: String?,
    val displayName: String?,
)

internal fun parseExternalFileOpenRequest(intent: Intent?): ExternalFileOpenRequest? {
    if (intent?.action != Intent.ACTION_VIEW) return null
    val uri = intent.data ?: return null
    val kind = resolveExternalFileOpenKind(intent.type, uri.lastPathSegment) ?: return null
    return ExternalFileOpenRequest(
        requestToken = buildExternalFileOpenRequestToken(intent, uri, kind),
        uri = uri,
        kind = kind,
        mimeType = intent.type,
        displayName = resolveExternalFileDisplayName(uri.lastPathSegment),
    )
}

internal fun isUnsupportedExternalFileOpenIntent(intent: Intent?): Boolean {
    if (intent?.action != Intent.ACTION_VIEW) return false
    val uri = intent.data ?: return false
    return resolveExternalFileOpenKind(intent.type, uri.lastPathSegment) == null
}

internal fun resolveExternalFileOpenKind(
    mimeType: String?,
    lastPathSegment: String?,
): ExternalFileOpenKind? {
    val normalizedMimeType = mimeType?.substringBefore(';')?.trim()?.lowercase(Locale.US)
    when (normalizedMimeType) {
        "application/gpx+xml" -> return ExternalFileOpenKind.GPX
        "application/xml",
        "text/xml" -> {
            if (resolveExternalFileExtension(lastPathSegment) == "gpx") {
                return ExternalFileOpenKind.GPX
            }
        }

        "application/geo+json" -> return ExternalFileOpenKind.GEOJSON
        "application/json" -> {
            if (resolveExternalFileExtension(lastPathSegment) == "geojson") {
                return ExternalFileOpenKind.GEOJSON
            }
        }
    }

    return when (resolveExternalFileExtension(lastPathSegment)) {
        "gpx" -> ExternalFileOpenKind.GPX
        "geojson" -> ExternalFileOpenKind.GEOJSON
        else -> null
    }
}

internal fun resolveExternalFileDisplayName(lastPathSegment: String?): String? =
    lastPathSegment?.substringAfterLast('/')

private fun buildExternalFileOpenRequestToken(
    intent: Intent,
    uri: Uri,
    kind: ExternalFileOpenKind,
): String {
    return buildString {
        append(intent.action.orEmpty())
        append('|')
        append(kind.name)
        append('|')
        append(intent.type.orEmpty())
        append('|')
        append(uri.normalizeScheme().toString())
    }
}

private fun resolveExternalFileExtension(lastPathSegment: String?): String? {
    val candidate = lastPathSegment
        ?.substringAfterLast('/')
        ?.substringAfterLast('.', "")
        ?.lowercase(Locale.US)
        ?.takeIf { it.isNotBlank() }
    return candidate
}
