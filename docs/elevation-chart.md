# Elevation Chart

Use shared elevation UI in `app/src/main/java/com/dmcdev/yama/elevation/`.

- `ElevationProfileChart(...)`: render chart when profile already exists.
- `ElevationProfileContent(...)`: render chart or standard `No elevation data available` fallback.
- `ElevationProfile` model lives in
  `app/src/main/java/com/dmcdev/yama/elevation/ElevationProfile.kt`.
- Pass `null`, or a profile with at least 2 samples. Fewer samples fall back to no-data UI.

Feature code should build its own `ElevationProfile` in feature package, then pass it into shared
chart. Do not add feature-specific Vico setup outside `elevation/`.

Current reference usage:

- Route profile builder:
  `app/src/main/java/com/dmcdev/yama/record/RecordedRouteElevationProfiles.kt`
- Route stats + chart wrapper:
  `app/src/main/java/com/dmcdev/yama/record/RecordedRouteStatsContent.kt`
- Screen-level usage: `app/src/main/java/com/dmcdev/yama/map/screen/RecordingInfoStatsFooter.kt`
