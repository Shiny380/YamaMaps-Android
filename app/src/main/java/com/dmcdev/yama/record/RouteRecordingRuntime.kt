package com.dmcdev.yama.record

import android.content.Context

object RouteRecordingRuntime {
    val session = RouteRecordingSessionState()

    @Volatile
    private var recorderInstance: RouteRecorder? = null

    @Volatile
    private var recordingDemElevationProvider: RecordingDemElevationProvider? = null

    fun setDemElevationProvider(provider: RecordingDemElevationProvider?) {
        recordingDemElevationProvider = provider
    }

    fun demElevationProvider(): RecordingDemElevationProvider? = recordingDemElevationProvider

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
