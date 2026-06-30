# Yama iOS Port Guidelines

## Goal

Build native iOS SwiftUI app. Not Android app in Swift clothes.

Do not copy 1:1 Android internals unless truly needed.

## Rules

- Use Swift and iOS naming. Not Android naming.
- Use Apple terms. `View`, `Sheet`, `Toolbar`, `NavigationStack`. Not `Activity`, `Fragment`, `Intent`.
- File and type names follow normal Swift style. Name by job.
- Do not keep Android names just for parity.
- SwiftUI first.
- Keep seams clear: auth, networking, map, recording, drawing, storage.
- Do not cargo-cult Android patterns into SwiftUI.
- Keep views thin. Put logic in small focused types.
- Use native iOS navigation. Not Android back-stack thinking.
- Use native iOS controls and gestures.
- Follow Apple HIG.
- Do not force Android visual parity when bad for iOS.
- Prefer Apple APIs first.
- Every Android lib is fresh iOS decision. No auto-swap brain.
- Rewrite permission and background flows for iOS rules.
- Use iOS file and deep-link terms and behavior.
- Use `async/await`. No callback soup unless forced.
- Organize by iOS feature/domain. Do not mirror Android packages.
- Models may change shape. Do not clone Kotlin DTOs or persistence models blind.
- Port all tests.
- Add missing tests where Android coverage weak or iOS risk high.

## Default tie-breaker

If Android way and iOS way differ, pick proper iOS way unless backend contract says no.
