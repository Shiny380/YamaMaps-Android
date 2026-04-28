package com.example.mapapp.draw

import android.content.ContentResolver
import android.net.Uri
import android.provider.OpenableColumns
import java.io.IOException

object DocumentUriIo {
    fun readTextFromUri(
        contentResolver: ContentResolver,
        sourceUri: Uri,
    ): String {
        val inputStream = contentResolver.openInputStream(sourceUri)
            ?: throw GeoJsonImportException("Unable to open the selected file.")
        return inputStream.bufferedReader(Charsets.UTF_8).use { reader ->
            reader.readText()
        }
    }

    fun writeTextToUri(
        contentResolver: ContentResolver,
        destinationUri: Uri,
        text: String,
    ) {
        val outputStream = contentResolver.openOutputStream(destinationUri)
            ?: throw IOException("Unable to open export destination.")
        outputStream.writer(Charsets.UTF_8).use { writer ->
            writer.write(text)
        }
    }

    fun copyFileToUri(
        contentResolver: ContentResolver,
        sourceFile: java.io.File,
        destinationUri: Uri,
    ) {
        sourceFile.inputStream().use { inputStream ->
            copyToUri(
                contentResolver = contentResolver,
                destinationUri = destinationUri,
                sourceStream = inputStream,
            )
        }
    }

    fun copyToUri(
        contentResolver: ContentResolver,
        destinationUri: Uri,
        sourceStream: java.io.InputStream,
    ) {
        val outputStream = contentResolver.openOutputStream(destinationUri)
            ?: throw IOException("Unable to open export destination.")
        outputStream.use { destinationStream ->
            sourceStream.copyTo(destinationStream)
        }
    }

    fun resolveDisplayName(
        contentResolver: ContentResolver,
        sourceUri: Uri,
    ): String? = contentResolver.query(
        sourceUri,
        arrayOf(OpenableColumns.DISPLAY_NAME),
        null,
        null,
        null,
    )?.use { cursor ->
        val nameColumnIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
        if (nameColumnIndex >= 0 && cursor.moveToFirst()) {
            cursor.getString(nameColumnIndex)?.trim()?.takeIf(String::isNotEmpty)
        } else {
            null
        }
    }
}
