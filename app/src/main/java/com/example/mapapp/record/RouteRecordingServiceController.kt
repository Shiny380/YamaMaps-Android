package com.example.mapapp.record

import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat

object RouteRecordingServiceController {
    const val ACTION_START = "com.example.mapapp.record.action.START"
    const val ACTION_RESUME = "com.example.mapapp.record.action.RESUME"
    const val ACTION_PAUSE = "com.example.mapapp.record.action.PAUSE"
    const val ACTION_STOP = "com.example.mapapp.record.action.STOP"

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
