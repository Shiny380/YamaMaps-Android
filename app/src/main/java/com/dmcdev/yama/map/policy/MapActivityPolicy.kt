package com.dmcdev.yama.map.policy

import com.dmcdev.yama.map.featureTypel.MapActivityState

fun persistedMapActivityState(activityState: MapActivityState): MapActivityState =
    if (activityState == MapActivityState.RECORD) {
        MapActivityState.DEFAULT
    } else {
        activityState
    }
