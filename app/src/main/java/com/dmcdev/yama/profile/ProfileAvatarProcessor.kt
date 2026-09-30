package com.dmcdev.yama.profile

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import kotlin.math.roundToInt

internal const val PROFILE_AVATAR_MAX_DIMENSION = 1024
internal const val PROFILE_AVATAR_MAX_BYTES = 5 * 1024 * 1024

internal class ProfileAvatarProcessingException(
    message: String,
    cause: Throwable? = null,
) : Exception(message, cause)

internal class ProfileAvatarProcessor(
    private val context: Context,
) {
    suspend fun process(uri: Uri): ProcessedProfileAvatar = withContext(Dispatchers.IO) {
        try {
            val source = ImageDecoder.createSource(context.contentResolver, uri)
            val bitmap = ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                val (targetWidth, targetHeight) = calculateProfileAvatarTargetSize(
                    width = info.size.width,
                    height = info.size.height,
                )
                if (
                    targetWidth != info.size.width ||
                    targetHeight != info.size.height
                ) {
                    decoder.setTargetSize(targetWidth, targetHeight)
                }
            }

            try {
                ProcessedProfileAvatar(
                    bytes = encodeProfileAvatar(bitmap),
                    mimeType = "image/webp",
                    fileExtension = "webp",
                    previewUri = uri.toString(),
                )
            } finally {
                bitmap.recycle()
            }
        } catch (error: ProfileAvatarProcessingException) {
            throw error
        } catch (error: Throwable) {
            throw ProfileAvatarProcessingException(
                message = "Unable to process the selected image.",
                cause = error,
            )
        }
    }
}

internal fun calculateProfileAvatarTargetSize(
    width: Int,
    height: Int,
    maxDimension: Int = PROFILE_AVATAR_MAX_DIMENSION,
): Pair<Int, Int> {
    require(width > 0 && height > 0) { "Image dimensions must be positive." }
    require(maxDimension > 0) { "maxDimension must be positive." }

    val longest = maxOf(width, height)
    if (longest <= maxDimension) return width to height

    val scale = maxDimension.toDouble() / longest.toDouble()
    return maxOf(1, (width * scale).roundToInt()) to
            maxOf(1, (height * scale).roundToInt())
}

private fun encodeProfileAvatar(bitmap: Bitmap): ByteArray {
    val qualitySteps = intArrayOf(85, 75, 65, 55)
    qualitySteps.forEach { quality ->
        val bytes = ByteArrayOutputStream().use { output ->
            val encoded = bitmap.compress(
                Bitmap.CompressFormat.WEBP_LOSSY,
                quality,
                output,
            )
            if (!encoded) {
                throw ProfileAvatarProcessingException(
                    "Unable to encode the selected image.",
                )
            }
            output.toByteArray()
        }
        if (bytes.size <= PROFILE_AVATAR_MAX_BYTES) {
            return bytes
        }
    }

    throw ProfileAvatarProcessingException(
        "The selected image is too large after processing.",
    )
}
