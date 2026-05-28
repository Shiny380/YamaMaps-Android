package com.dmcdev.yama.library

import com.dmcdev.yama.files.ExternalFileOpenKind
import com.dmcdev.yama.files.resolveExternalFileOpenKind
import com.dmcdev.yama.map.screen.GEOJSON_IMPORT_DOCUMENT_MIME_TYPES
import com.dmcdev.yama.map.screen.GPX_IMPORT_DOCUMENT_MIME_TYPES

internal val LIBRARY_IMPORT_DOCUMENT_MIME_TYPES =
    (GEOJSON_IMPORT_DOCUMENT_MIME_TYPES + GPX_IMPORT_DOCUMENT_MIME_TYPES)
        .distinct()
        .toTypedArray()

internal data class LibraryImportRoute(
    val kind: ExternalFileOpenKind,
    val tab: LibraryTab,
)

internal fun resolveLibraryImportRoute(
    mimeType: String?,
    displayName: String?,
    lastPathSegment: String?,
): LibraryImportRoute? {
    val kind = resolveExternalFileOpenKind(
        mimeType = mimeType,
        lastPathSegment = displayName ?: lastPathSegment,
    ) ?: return null
    return LibraryImportRoute(
        kind = kind,
        tab = when (kind) {
            ExternalFileOpenKind.GPX -> LibraryTab.Activities
            ExternalFileOpenKind.GEOJSON -> LibraryTab.Canvases
        },
    )
}
