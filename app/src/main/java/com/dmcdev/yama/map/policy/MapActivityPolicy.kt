package com.dmcdev.yama
import com.dmcdev.yama.offline.*
import com.dmcdev.yama.settings.*
import com.dmcdev.yama.feedback.*
import com.dmcdev.yama.files.*


fun persistedMapActivityState(activityState: MapActivityState): MapActivityState =
    if (activityState == MapActivityState.RECORD) {
        MapActivityState.DEFAULT
    } else {
        activityState
    }
