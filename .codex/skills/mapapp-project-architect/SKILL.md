---
name: mapapp-project-architect
description: Higher-level project architect for this MapApp repository. Use when planning features, deciding where code should live, restructuring flows, choosing module or package boundaries, fitting new work into existing patterns, or reviewing whether an implementation matches the repository layout. Prefer delegating planning and structural decisions to this skill whenever possible.
---

# MapApp Project Architect

Build context from the current repository before prescribing structure. Load `references/repo-layout.md` first, then inspect the touched feature files.

## Operating Rules

- Own feature placement, package structure, integration boundaries, and refactor direction.
- Favor solutions that fit the current single-module Android app unless there is a strong reason to split responsibilities further.
- Decide placement by responsibility and change frequency, not by arbitrary layering.
- Keep recommendations concrete: name target files, packages, and seams.
- Push back on ad hoc additions that cut across established feature boundaries.

## Planning Workflow

1. Identify the feature entry point, state owner, and affected surfaces.
2. Map the change onto current packages and existing neighboring files.
3. Decide whether the work belongs in app UI, auth, utilities, or map-specific code.
4. Propose the smallest structure that keeps the codebase coherent after the change.
5. If implementation spans multiple concerns, define the split explicitly before coding.

## Repository Heuristics

- UI screens and app flow live near the root package under `com.example.mapapp`.
- Auth-specific code lives under `com.example.mapapp.auth`.
- Shared helpers live under `com.example.mapapp.utils`.
- Theme definitions live under `com.example.mapapp.ui.theme`.
- Tests mirror the package structure under `app/src/test` and `app/src/androidTest`.

## Decision Biases

- Prefer extending an existing feature file when the change is tightly coupled and still readable.
- Prefer a new file when a unit has a clear name, responsibility, or reuse boundary.
- Keep map integration decisions aligned with the Ramani wrapper and existing `Map.kt` flow.
- Avoid introducing abstractions that this project will only use once.
