# Android profile implementation plan

## Scope

Implement the optional Yama user profile on the existing Profile main-menu tab.

The profile feature is intentionally independent from document-sharing user search. User search and
member discovery are deferred to the document-sharing implementation.

The Android profile UI does not display database created/updated timestamps.

## Backend contract

Profiles live in `public.profiles` and are accessed directly through the existing authenticated
Supabase client/PostgREST integration.

Fields used by Android:

- `id`: authenticated user UUID; immutable
- `username`: required, unique, lowercase `[a-z0-9_]`, 3-30 characters
- `display_name`: optional, max 50 characters
- `avatar_path`: optional Supabase Storage object path
- `bio`: optional, max 250 characters
- `website_url`: optional, max 250 characters

Profiles are optional. The client must not automatically create one for a signed-in account.

The `avatars` Supabase Storage bucket is public, limited to 5 MiB and accepts JPEG, PNG and WebP.
Storage RLS restricts authenticated mutation/listing to `{auth.uid()}/...`. The profiles RLS also
requires `avatar_path` to use the owner's UUID prefix.

There is no normal Go API avatar endpoint. The Go account-deletion flow only cleans all avatar
objects during full account deletion.

## Android architecture

Feature package:

~~~text
com.dmcdev.yama.profile
~~~

Files:

- `ProfileModels.kt`: profile/domain/editor models
- `ProfileValidation.kt`: pure validation and normalization
- `ProfileCacheStore.kt`: DataStore cache keyed by authenticated user ID
- `ProfileRepository.kt`: PostgREST + Storage orchestration
- `ProfileAvatarProcessor.kt`: Android image decode/downscale/WebP encoding
- `ProfileViewModel.kt`: profile state machine
- `ProfileRoute.kt`: Android/Compose integration, photo picker, snackbar and URL launching
- `ProfileScreen.kt`: profile view/create/edit UI

The repository retains the Supabase client supplied at construction time. Runtime server URL
switching is an obsolete debug-only path and does not need to rebuild profile dependencies.

## Offline behaviour

Yama remains offline-first.

Cached profile state distinguishes:

- no cache yet
- confirmed no profile
- cached profile

The Profile tab renders cached state immediately, then refreshes from Supabase when online.

When the existing app server connection flag reports offline/server failure:

- profile data remains readable from cache
- create/edit/delete/avatar mutation controls are disabled
- no profile mutation queue is maintained
- an edit already in progress becomes read-only until connectivity recovers

A network failure that occurs despite the flag must keep the current edit draft intact and surface a
retryable error.

## Profile creation and editing

No-profile state explains that profiles are optional and allow other Yama users to identify the
account for sharing.

Creation defaults:

- username: blank
- display name: authenticated provider display name when available
- bio: blank
- website: blank
- avatar: none

Existing profiles render in view mode. Editing is explicit.

Client validation:

- username is lowercased while entering and limited to ASCII lowercase letters, digits and underscore
- username: 3-30 characters
- display name: max 50 Unicode code points
- bio: max 250 Unicode code points
- website: max 250 Unicode code points
- blank optional fields are persisted as SQL null

Reserved usernames remain server-authoritative instead of duplicating the reserved list in Android.

Expected PostgREST write failures are mapped to useful username errors for duplicate/reserved
usernames.

## Avatar lifecycle

Use Android Photo Picker; no broad media/storage permission is required.

Selected images are decoded with `ImageDecoder`, downscaled to at most 1024 px on the longest side,
and encoded as WebP before upload.

Object keys are immutable:

~~~text
{user-id}/{random-uuid}.webp
~~~

Replacement sequence:

1. Process selected image.
2. Upload a new candidate object.
3. Update `profiles.avatar_path`.
4. Persist the updated profile cache.
5. Best-effort delete the previous avatar object.

If the profile update fails after candidate upload, delete the candidate and leave the old profile
pointer unchanged.

Avatar removal first clears `avatar_path`, then best-effort deletes the old object.

Profile deletion deletes the profile row first, stores the local no-profile state, then best-effort
deletes the currently referenced avatar. Full account deletion remains responsible for sweeping any
older orphan avatar objects.

Public avatar URLs come from Supabase Storage. Coil is used for Compose image loading/caching.

## UI

The existing Profile bottom-navigation destination in `MapShellScreen.kt` is replaced with
`ProfileRoute`.

View mode:

- circular avatar or initials fallback
- display name when present
- `@username`
- bio when present
- clickable website when present
- Edit profile button
- offline notice when mutation is disabled

Create/edit mode:

- avatar change/remove controls
- username
- display name
- bio + character count
- website
- Save/Cancel
- Delete profile for existing profiles
- discard confirmation for dirty edits
- destructive confirmation before profile deletion

Created/updated timestamps are intentionally not displayed.

## Tests

Local tests cover:

- username normalization/validation and Unicode length limits
- cache encoding/decoding including explicit no-profile state
- avatar target-size policy
- repository create/update/delete orchestration
- immutable avatar replacement and rollback cleanup
- public avatar path generation/error classification

Run:

~~~text
./gradlew testDebugUnitTest --no-daemon
./gradlew assembleDebug --no-daemon
./gradlew lintDebug --no-daemon
~~~

Instrumented/profile interaction testing can be expanded after the first device pass.
