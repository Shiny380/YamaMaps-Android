package com.dmcdev.yama.map.policy

import com.dmcdev.yama.map.model.MapActivityState

fun persistedMapActivityState(activityState: MapActivityState): MapActivityState =
    if (activityState == MapActivityState.RECORD) {
        MapActivityState.DEFAULT
    } else {
        activityState
    }
