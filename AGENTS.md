# Repository Guidelines

## Response Mode

Always use `caveman:caveman` skill for work in this repo unless user explicitly says `stop caveman`
or `normal mode`.

## Project Structure & Module Organization

`MapApp`/`Yama` is single-module Android app with `:app` only. Root build files live in
`build.gradle.kts`,
`settings.gradle.kts`, and `gradle/libs.versions.toml`.

App was renamed from MapApp (example.mapapp) to Yama (dmcdev.yama)

Main code lives in `app/src/main/java/com/dmcdev/yama`:

- root package holds app entry points, map screen orchestration, offline region flows, style/layer
  policy, repositories, and shared map UI files
- `auth/` holds sign-in models, providers, token/session handling, interceptor/authenticator, and
  user management
- `draw/` holds drawing canvas state, overlays, import/export, persistence, hit testing, and
  save/export policy
- `record/` holds route recording UI, runtime, foreground service, GPX repository, capture policy,
  and permissions
- `ui/` holds shared Compose components
- `ui/theme/` holds theme, type, colors, and active color preset
- `utils/` holds stores, server helpers, math, file naming, validation, and location helpers

Keep `MapScreen` and other large composables thin. Move feature logic, state machines, and helper
flows into dedicated files or controllers where possible so no single composable becomes a
catch-all.

Resources live in `app/src/main/res`. Packaged assets live in `app/src/main/assets`. JVM resource
files live in `app/src/main/resources`.

Local tests live in `app/src/test/java/com/dmcdev/yama`, split across root package plus `draw/`,
`record/`, and `utils/`. Instrumented tests live in `app/src/androidTest`.

Project docs live in `docs/`. Local device reverse proxy helper lives in `reverse-tcp.sh`.

## Build, Test, and Development Commands

- Always add `--no-daemon` to `./gradlew` commands in this repo. Agent env can fail when Gradle uses
  daemon/test-executor spawn path.
- Agents should use `ctx_execute` or `ctx_batch_execute` for Gradle compile/test/lint runs so large
  build output stays out of conversation context; return only the derived result or failures.
- only ever run 1 Gradle compile/test/lint command at a time to avoid racing compiles

Run from repo root:

- `./gradlew assembleDebug --no-daemon`
- `./gradlew installDebug --no-daemon`
- `./gradlew testDebugUnitTest --no-daemon`
- `./gradlew connectedDebugAndroidTest --no-daemon`
- `./gradlew lintDebug --no-daemon`

Use Android Studio for Compose previews, emulator work, and final formatting pass.

## Coding Style & Naming Conventions

Follow Kotlin style already in repo:

- 4-space indentation
- `UpperCamelCase` for classes, objects, composables
- `lowerCamelCase` for functions, properties, params
- keep packages under `com.dmcdev.yama.*`
- place new files by feature area, not by type alone

No repo formatter or ktlint setup. Match nearby code and use Android Studio formatter.

## Testing Guidelines

Use JUnit4 for local tests. Use AndroidX JUnit and Espresso for instrumented tests.

Add or update tests when changing logic in `auth/`, `draw/`, `record/`, `utils/`, or map
policy/state files. Mirror target feature/package when adding tests. Use descriptive test names like
`loadUser_returnsNullWhenPrefsEmpty`.

## Commit & Pull Request Guidelines

Keep commit subjects short, imperative, present tense, one change per commit. Recent style:
`lock map to region`, `redo nav and improve layer settings`.

PRs should include:

- short behavior summary
- test/device coverage
- linked issue if any
- screenshots or recording for UI changes

## Configuration & Security Tips

Keep machine-specific values in `local.properties`. Current Gradle config reads:

- `serverUrl` with default `http://127.0.0.1:8080`
- `debugBuild` with default `false`

Do not commit local secrets or machine-only overrides.

## Preferred Specialists

When delegation available, prefer repo-local skills:

- `android-compose-ui-expert` at `.agents/skills/android-compose-ui-expert` for Compose UI,
  resources, theming, accessibility, and UX polish
- `maplibre-ramani-expert` at `.agents/skills/maplibre-ramani-expert` for MapLibre, Ramani, styles,
  layers, offline maps, and map behavior
- `mapapp-project-architect` at `.agents/skills/mapapp-project-architect` for feature placement,
  refactors, package boundaries, and repo structure

Be explicit in prompt when using them:

-

`Use $android-compose-ui-expert at .agents/skills/android-compose-ui-expert for this screen change.`

- `Use $maplibre-ramani-expert at .agents/skills/maplibre-ramani-expert for this map bug.`
-

`Use $mapapp-project-architect at .agents/skills/mapapp-project-architect before coding this refactor.`
