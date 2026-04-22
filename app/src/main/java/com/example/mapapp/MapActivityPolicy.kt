package com.example.mapapp

fun persistedMapActivityState(activityState: MapActivityState): MapActivityState =
    if (activityState == MapActivityState.RECORD) {
        MapActivityState.DEFAULT
    } else {
        activityState
    }
