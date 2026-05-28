package com.dmcdev.yama.record

import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat

object RouteRecordingServiceController {
    const val ACTION_START = "com.dmcdev.yama.record.action.START"
    const val ACTION_RESUME = "com.dmcdev.yama.record.action.RESUME"
    const val ACTION_PAUSE = "com.dmcdev.yama.record.action.PAUSE"
    const val ACTION_STOP = "com.dmcdev.yama.record.action.STOP"

    fun start(context: Context) {
        val intent = Intent(context, RouteRecordingForegroundService::class.java).apply {
            action = ACTION_START
        }
        ContextCompat.startForegroundService(context, intent)
    }

    fun resume(context: Context) {
        val intent = Intent(context, RouteRecordingForegroundService::class.java).apply {
            action = ACTION_RESUME
        }
        ContextCompat.startForegroundService(context, intent)
    }

    fun pause(context: Context) {
        val intent = Intent(context, RouteRecordingForegroundService::class.java).apply {
            action = ACTION_PAUSE
        }
        context.startService(intent)
    }

    fun stop(context: Context) {
        val intent = Intent(context, RouteRecordingForegroundService::class.java).apply {
            action = ACTION_STOP
        }
        context.startService(intent)
    }
}
