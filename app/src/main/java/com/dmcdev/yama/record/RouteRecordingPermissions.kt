package com.dmcdev.yama.record

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat

@SuppressLint("InlinedApi") // POST_NOTIFICATIONS is read only after the API 33 guard.
fun canPostRouteRecordingNotifications(
    context: Context,
    sdkInt: Int = Build.VERSION.SDK_INT,
): Boolean = sdkInt < Build.VERSION_CODES.TIRAMISU ||
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS,
        ) == PackageManager.PERMISSION_GRANTED
