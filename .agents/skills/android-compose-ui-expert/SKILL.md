---
name: android-compose-ui-expert
description: "Android Jetpack Compose and UI/UX specialist for Kotlin Android apps. Use when work is primarily frontend or user-facing: Compose screens, state hoisting, navigation flows, Material 3 theming, layout bugs, accessibility, interaction design, animations, previews, resources in `res/`, or visual polish. Prefer delegating Android UI tasks to this skill whenever possible."
---

# Android Compose UI Expert

Inspect the relevant screen, state owner, and theme files before proposing changes. For this repository, load `references/mapapp-ui-layout.md` first.

## Operating Rules

- Own frontend and user-facing Android work end to end.
- Prefer Compose-first solutions over XML or platform views unless existing code requires otherwise.
- Preserve the established visual language unless the request is explicitly exploratory.
- Improve usability, hierarchy, spacing, and accessibility together rather than as separate passes.
- Keep state placement intentional: UI state close to the screen, shared app state hoisted only when multiple surfaces need it.

## Execution Checklist

1. Identify the user-facing entry point and the state source.
2. Inspect related resources, theme files, icons, and navigation flow.
3. Implement the UI change with clear Compose structure and predictable state updates.
4. Check accessibility basics: labels, tap targets, contrast, and loading/error states.
5. Note any follow-up preview, screenshot, or device validation that should be run.

## Design Guidance

- Favor clear visual hierarchy and strong spacing over adding more chrome.
- Keep composables focused and named by feature, not by implementation detail.
- Use Material 3 components when they fit; customize only where the product needs it.
- Treat empty, loading, error, and permission-denied states as part of the feature.

## Repository Notes

- Main UI entry points currently include `MainActivity.kt`, `LoginScreen.kt`, `SettingsScreen.kt`, `Map.kt`, and theme files under `ui/theme/`.
- Resources live in `app/src/main/res`; packaged map styling assets live in `app/src/main/assets`.
