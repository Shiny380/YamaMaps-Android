# MapApp Repository Layout

- Single Android app module: `app/`
- Root Gradle files: `build.gradle.kts`, `settings.gradle.kts`, `gradle/libs.versions.toml`, `gradle.properties`
- App code root: `app/src/main/java/com/dmcdev/yama/`
- Auth package: `app/src/main/java/com/dmcdev/yama/auth/`
- Utility package: `app/src/main/java/com/dmcdev/yama/utils/`
- Theme package: `app/src/main/java/com/dmcdev/yama/ui/theme/`
- Resources: `app/src/main/res/`
- Assets: `app/src/main/assets/`
- Local JVM tests: `app/src/test/`
- Instrumented tests: `app/src/androidTest/`

Use these paths as the default placement map for new features and refactors.
