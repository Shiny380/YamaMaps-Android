# Deferred Route Recording Issues

## No impossible-motion or GPS-jump filter

A point is accepted when it passes basic timestamp and accuracy checks, regardless of implied speed
or jump distance. A poor but nominally acceptable fix can create a large route spike and corrupt
distance, pace, and elevation statistics.

Future filtering should account for elapsed time, distance, reported horizontal accuracy,
activity-appropriate maximum speed, and confirmation by a subsequent fix. A single rigid speed limit
may incorrectly reject valid ski lifts or fast descents.

Relevant files:

- `app/src/main/java/com/dmcdev/yama/record/RouteRecordingCapturePolicy.kt`
- `app/src/main/java/com/dmcdev/yama/record/RouteStats.kt`

## Pauses and outages are not represented as track segments

All points are held, rendered, analyzed, imported, and exported as one continuous sequence. Manual
pauses, provider outages, and imported GPX segment boundaries are lost. Distance and elevation
calculations connect points across those breaks.

GPX export creates one `trkseg`, and GPX import flattens every `trkpt` into one list. A future route
model should retain explicit segments throughout capture, rendering, statistics, import, and export.

Relevant files:

- `app/src/main/java/com/dmcdev/yama/record/RecordingModels.kt`
- `app/src/main/java/com/dmcdev/yama/record/RecordingUi.kt`
- `app/src/main/java/com/dmcdev/yama/record/RouteStats.kt`
- `app/src/main/java/com/dmcdev/yama/record/RouteGpxRepository.kt`

## Recorded active duration is not preserved in saved GPX

The in-memory session tracks active recording duration separately from paused time, but saved routes
later derive duration from earliest and latest point timestamps. Paused periods and outages can
therefore be included after reloading a route.

Relevant files:

- `app/src/main/java/com/dmcdev/yama/record/RouteRecordingSessionState.kt`
- `app/src/main/java/com/dmcdev/yama/record/RecordedRouteDerivedData.kt`
- `app/src/main/java/com/dmcdev/yama/record/RouteGpxRepository.kt`

## Unexpected service destruction does not clean up location updates

`RouteRecordingForegroundService.onDestroy()` cancels its coroutine scope but does not stop or
invalidate the recorder's location subscription. If the service is destroyed while the process
survives, the application-scoped recorder can retain a stale subscription handle and continue
without foreground-service protection or incorrectly assume updates remain active.

Relevant files:

- `app/src/main/java/com/dmcdev/yama/record/RouteRecordingForegroundService.kt`
- `app/src/main/java/com/dmcdev/yama/record/RouteRecordingRuntime.kt`
- `app/src/main/java/com/dmcdev/yama/record/RouteRecorder.kt`
