package com.dmcdev.yama

fun persistedMapActivityState(activityState: MapActivityState): MapActivityState =
    if (activityState == MapActivityState.RECORD) {
        MapActivityState.DEFAULT
    } else {
        activityState
    }
