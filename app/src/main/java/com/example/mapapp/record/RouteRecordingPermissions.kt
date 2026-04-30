package com.example.mapapp.record

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat

fun requiresRouteRecordingNotificationPermission(
    sdkInt: Int = Build.VERSION.SDK_INT,
): Boolean = sdkInt >= Build.VERSION_CODES.TIRAMISU

fun hasRouteRecordingNotificationPermission(
    context: Context,
    sdkInt: Int = Build.VERSION.SDK_INT,
): Boolean = !requiresRouteRecordingNotificationPermission(sdkInt) ||
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS,
        ) == PackageManager.PERMISSION_GRANTED
