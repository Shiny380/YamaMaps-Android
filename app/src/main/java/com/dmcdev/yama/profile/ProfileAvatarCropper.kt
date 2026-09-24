package com.dmcdev.yama.profile

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import com.yalantis.ucrop.UCrop
import java.io.File
import java.util.UUID

private const val PROFILE_AVATAR_CROP_MAX_DIMENSION = 2048

internal fun profileAvatarCropIntent(
    context: Context,
    sourceUri: Uri,
): Intent {
    val cropDirectory = File(context.cacheDir, "profile-avatar-crops").apply {
        mkdirs()
    }
    val destinationUri = Uri.fromFile(
        File(
            cropDirectory,
            "avatar-${UUID.randomUUID()}.jpg",
        ),
    )

    val options = UCrop.Options().apply {
        setCompressionFormat(Bitmap.CompressFormat.JPEG)
        setCompressionQuality(95)
        setCircleDimmedLayer(true)
        setShowCropFrame(false)
        setShowCropGrid(false)
        setFreeStyleCropEnabled(false)
        setHideBottomControls(true)
        setToolbarTitle("Crop photo")
    }

    return UCrop.of(sourceUri, destinationUri)
        .withAspectRatio(1f, 1f)
        .withMaxResultSize(
            PROFILE_AVATAR_CROP_MAX_DIMENSION,
            PROFILE_AVATAR_CROP_MAX_DIMENSION,
        )
        .withOptions(options)
        .getIntent(context)
}
