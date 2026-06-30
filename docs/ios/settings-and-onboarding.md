# Settings and Onboarding

## Purpose

Settings and onboarding behavior for iOS port.
Code wins if doc and code fight.
For auth details, see [auth.md](./auth.md).

## Main source files

- [`MainActivity.kt`](../../app/src/main/java/com/dmcdev/yama/MainActivity.kt)
- [`MapShellScreen.kt`](../../app/src/main/java/com/dmcdev/yama/MapShellScreen.kt)
- [`MainMenuTabs.kt`](../../app/src/main/java/com/dmcdev/yama/MainMenuTabs.kt)
- [`SettingsScreen.kt`](../../app/src/main/java/com/dmcdev/yama/settings/SettingsScreen.kt)
- [`MapUiPreferencesStore.kt`](../../app/src/main/java/com/dmcdev/yama/utils/MapUiPreferencesStore.kt)
- [`MapUiModels.kt`](../../app/src/main/java/com/dmcdev/yama/map/model/MapUiModels.kt)
- [`ActiveColorPreset.kt`](../../app/src/main/java/com/dmcdev/yama/ui/theme/ActiveColorPreset.kt)
- [`Theme.kt`](../../app/src/main/java/com/dmcdev/yama/ui/theme/Theme.kt)
- [`IntroductionDialog.kt`](../../app/src/main/java/com/dmcdev/yama/intro/IntroductionDialog.kt)
- [`IntroSeenStore.kt`](../../app/src/main/java/com/dmcdev/yama/intro/IntroSeenStore.kt)
- [`FeedbackApi.kt`](../../app/src/main/java/com/dmcdev/yama/feedback/FeedbackApi.kt)
- [`Server.kt`](../../app/src/main/java/com/dmcdev/yama/utils/Server.kt)
- [`EmailValidation.kt`](../../app/src/main/java/com/dmcdev/yama/utils/EmailValidation.kt)
- [`app/build.gradle.kts`](../../app/build.gradle.kts)

## High-level behavior

Current Android behavior is simple.

- must sign in before settings or intro exists
- settings is bottom-tab inside signed-in shell
- intro is post-login modal per user on this device
- settings exposes only a small list of options

Do not invent extra parity settings.

## Where settings and intro live

Signed out:

- `MainActivity` shows login
- no settings
- no intro

Signed in:

- shell has bottom tabs:
  - Regions
  - Library
  - Community
  - Profile
  - Settings

Important rules:

- only Settings is real settings surface now
- Community and Profile are placeholders
- intro check happens after signed-in `user.id` exists
- intro is not pre-auth and not generic first-install tutorial

## Onboarding trigger

When `user.id` changes:

- read `IntroSeenStore.hasSeenIntro(userId)`
- if false -> show intro dialog
- if no user id -> no intro

So intro is:

- post-login
- per user
- per device

## Intro persistence

`IntroSeenStore` uses Preferences DataStore:

- store name `intro_seen`
- key `intro_seen_<userId>`

Meaning:

- per-user on this device
- different users on same device are separate
- clearing app data resets intro state

## Intro dialog rules

Dialog is hard modal:

- no back dismiss
- no outside-click dismiss
- no close button

Current pages:

- 8 fixed pages

UI rules:

- horizontal pager
- Back / Next / Done controls
- swipe disabled while final save in progress
- height `550.dp`, capped to 90% of screen height

Current page topics:

1. welcome
2. regions/maps
3. bearing box
4. record
5. plan
6. line tool
7. line tracking
8. completion / feedback / roadmap

Static copy only.
No remote config.
No personalization.

## Intro render gating

Intro hides while these modal flows show:

- external file-open confirm dialog
- canvas close dialog
- canvas save dialog

## Intro completion

On final `Done`:

- shell sets completing state
- app calls `markIntroSeen(userId)`
- success -> close dialog
- failure -> keep dialog open and show toast `Unable to finish introduction right now.`

Important rule:

- intro is not complete until persistence succeeds

## Intro reset

Settings has intro reset.

Reset behavior:

- requires `userId`
- remove this user key from store
- immediately set `showIntroductionDialog = true`
- no logout needed
- no app restart needed
- button text becomes `Resetting...` while in flight

## Settings screen layout

Inside Settings tab.

Layout:

- top app bar `Settings`
- one scrollable list
- bottom fixed action stack:
  - Buy Me A Coffee
  - Send feedback
  - Logout

No nested settings navigation.
Everything on one screen.

## Current settings surface

### 1. Main action button position

Label:

- `Main action button position`

Options:

- Left
- Right

Backed by:

- `BOTTOM_LEFT`
- `BOTTOM_RIGHT`

Persistence:

- DataStore `map_ui_preferences`
- key `action_dock_position`
- default `BOTTOM_RIGHT`

Runtime effect:

- changes map action dock side

### 2. Active Colour

Label:

- `Active Colour`
- copy: `Also used as the app primary colour`

Presets:

- Default
- Sky blue
- Forest green
- Light green
- Dark orange
- Red

Persistence:

- key `active_color_preset`
- default `DEFAULT`

Runtime effect:

- changes Material primary color
- changes status bar color
- changes settings button tint
- changes map UI places using active color

Important rule:

- this is not dark/light theme toggle

### 3. Introduction reset

Section copy:

- `Show the intro dialog again for this account on this device.`

Behavior:

- button `Reset`
- disabled if `userId == null`
- success snackbar `Introduction reset.`
- failure snackbar `Unable to reset introduction.`

### 4. Debug server URL override

Visible only when `BuildConfig.DEBUG == true`.
Not `DEBUG_BUILD`.

Behavior:

- text field `Server URL`
- `Apply` validates URL
- `Reset` clears override
- invalid value text `Enter valid base URL.`

Validation rules:

- trim whitespace
- remove trailing `/`
- must be valid HTTP URL
- query not allowed
- fragment not allowed

UX details:

- focusing field auto-selects host portion
- tapping outside clears focus

Persistence and scope:

- runtime memory only
- not DataStore
- not prefs
- lost on cold launch/process death
- affects auth and non-auth URLs because both derive from current base URL

Important rule:

- applying/resetting server URL does not auto-refetch all content
- it mainly updates current base URL and server-connection monitor target

### 5. Buy Me A Coffee

- opens external browser
- URL `https://buymeacoffee.com/dmcdev`
- no in-app web view
- no confirm dialog

### 6. Send feedback

Opens in-app dialog.

Fields:

- Name optional
- Email optional, prefilled from user email if present
- Feedback required

Validation:

- `userId` required
- optional email must validate or be blank
- feedback must be more than 50 chars

Error strings:

- `Unable to submit feedback: user not available.`
- `Enter a valid email or leave it blank.`
- `Feedback must be more than 50 characters.`

Submit behavior:

- uses authenticated app client
- POST payload: `userId`, `name`, `email`, `feedback`
- success -> close dialog + snackbar `Feedback sent. Thank you!`
- failure -> keep dialog open + show thrown error message

### 7. Logout

- button label `Logout`
- calls shell `onSignOut`
- real logout/session clearing lives in auth layer, not settings

## Preference storage summary

Intro seen-state:

- Preferences DataStore
- file `intro_seen`
- per user, per device

UI preferences:

- Preferences DataStore
- file `map_ui_preferences`
- values:
  - action dock position
  - active colour preset
- defaults:
  - dock right
  - colour default

Debug server override:

- process memory only
- cleared on cold launch

Shell also uses `rememberSaveable` for current session UI resilience.

## Build flags affecting this area

From Gradle:

- `SERVER_URL` -> default backend URL
- `DEBUG_BUILD` -> skip-login button on login screen
- `BuildConfig.DEBUG` -> debug server override section visible

Do not collapse these flags together by accident.

## Things not in settings now

Do not add by assumption:

- account profile edit
- notification preferences
- privacy toggles
- units/measurement system
- default map region
- dark/light theme toggle
- language selection

## Exact behaviors to match

- settings exists only inside signed-in shell
- intro appears only after auth
- intro seen-state is per-user on this device
- intro is hard modal until completion succeeds
- intro has 8 static pages
- intro reset reopens intro immediately
- action dock preference is only left/right
- active colour preference is only 6 presets
- active colour changes app primary tint, not theme mode
- debug server override is debug-only and runtime-only
- debug server override not persisted across cold launch
- feedback requires signed-in user id and >50 chars
- logout entry point lives in settings, logic lives in auth/shell
- no extra settings beyond current ones

## Tests to port

Port all Android settings/onboarding tests.
Add more if missing.
Important groups:

- intro modal gating
- per-user intro seen-state
- UI preference restore/defaults
- debug server URL validation/reset behavior
- feedback validation behavior
