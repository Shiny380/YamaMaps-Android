package com.example.mapapp.record

import android.content.Context

object RouteRecordingRuntime {
    val session = RouteRecordingSessionState()

    @Volatile
    private var recorderInstance: RouteRecorder? = null

    fun recorder(context: Context): RouteRecorder {
        recorderInstance?.let { return it }
        return synchronized(this) {
            recorderInstance ?: AndroidRouteRecorder(
                context = context.applicationContext,
                session = session,
            ).also { recorderInstance = it }
        }
    }
}
