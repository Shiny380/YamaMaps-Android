# Repository Guidelines

## Project Structure & Module Organization
`MapApp` is a single-module Android app. Application code lives in `app/src/main/java/com/example/mapapp`, with auth code under `auth/`, shared helpers under `utils/`, and Compose theme files under `ui/theme/`. Resources and packaged assets live in `app/src/main/res` and `app/src/main/assets`. Local JVM tests belong in `app/src/test`, and device/emulator tests belong in `app/src/androidTest`.

The project uses Gradle Kotlin DSL: root configuration is in `build.gradle.kts`, `settings.gradle.kts`, and `gradle/libs.versions.toml`. `settings.gradle.kts` also includes a local composite build for `ramani-maplibre`, so keep that dependency path valid when setting up a new machine.

## Build, Test, and Development Commands
Run commands from the repository root:

- `./gradlew assembleDebug` builds the debug APK.
- `./gradlew installDebug` installs the debug build on a connected device or emulator.
- `./gradlew testDebugUnitTest` runs local unit tests in `app/src/test`.
- `./gradlew connectedDebugAndroidTest` runs instrumented tests in `app/src/androidTest`.
- `./gradlew lintDebug` runs Android lint checks.

Use Android Studio for iterative Compose preview and emulator work when possible.

## Coding Style & Naming Conventions
Follow Kotlin conventions already used in the app: 4-space indentation, `UpperCamelCase` for classes/composables (`MainActivity`, `SettingsScreen`), and `lowerCamelCase` for functions and properties (`loadUser`, `signInProvider`). Keep packages under `com.example.mapapp.*` and group files by feature or concern rather than by type alone.

There is no dedicated formatter or ktlint setup in this repo, so rely on Android Studio’s Kotlin formatter and keep changes consistent with nearby code.

## Testing Guidelines
Use JUnit4 for local tests and AndroidX JUnit/Espresso for instrumented tests. Name test classes after the target file or feature, and use descriptive method names such as `loadUser_returnsNullWhenPrefsEmpty`. Add or update tests for logic changes in `utils/` and auth flows when behavior changes.

## Commit & Pull Request Guidelines
Recent commits use short, imperative summaries such as `redo nav and improve layer settings` and `lock map to region`. Keep commit subjects brief, present tense, and focused on one change. For pull requests, include a clear description, note any emulator/device coverage, link related issues, and attach screenshots or recordings for UI changes.

## Configuration & Security Tips
`app/build.gradle.kts` reads `google.server.clientId` from `local.properties`; keep machine-specific secrets there and out of version control. The default `SERVER_URL` points to `http://127.0.0.1:8080`, and `reverse-tcp.sh` is available for local device-to-host networking.

## Preferred Specialists
When delegation is available, prefer these repo-local skills for focused work. They live under `.codex/skills/` and should be invoked by explicit repo-relative path.

- `android-compose-ui-expert` at `.codex/skills/android-compose-ui-expert` for Jetpack Compose, resources, theming, accessibility, and UI/UX tasks.
- `maplibre-ramani-expert` at `.codex/skills/maplibre-ramani-expert` for MapLibre Android, the Ramani wrapper, styles, layers, offline maps, and map behavior.
- `mapapp-project-architect` at `.codex/skills/mapapp-project-architect` for feature placement, package boundaries, refactors, and repository structure decisions.

When using them, be explicit in the prompt. Examples:

- `Use $android-compose-ui-expert at .codex/skills/android-compose-ui-expert to handle this screen redesign.`
- `Use $maplibre-ramani-expert at .codex/skills/maplibre-ramani-expert to debug this offline map issue.`
- `Use $mapapp-project-architect at .codex/skills/mapapp-project-architect to decide where this feature should live before coding.`
