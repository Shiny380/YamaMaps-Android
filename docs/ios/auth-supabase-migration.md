# Supabase Auth Migration Plan

## Purpose

Branch catch-up plan for iOS.
This covers auth changes after Android moved from SuperTokens to Supabase.
Android source code wins if doc and code disagree.
Use Supabase Swift SDK on iOS, not Android SDK.

## Main source files

- `app/src/main/java/com/dmcdev/yama/MainActivity.kt`
- `app/src/main/java/com/dmcdev/yama/auth/SignInProvider.kt`
- `app/src/main/java/com/dmcdev/yama/auth/GoogleCredentialSignIn.kt`
- `app/src/main/java/com/dmcdev/yama/auth/SupabaseClientProvider.kt`
- `app/src/main/java/com/dmcdev/yama/auth/SupabaseAuthRepository.kt`
- `app/src/main/java/com/dmcdev/yama/auth/SupabaseSecureSessionManager.kt`
- `app/src/main/java/com/dmcdev/yama/auth/SupabaseSessionInterceptor.kt`
- `app/src/main/java/com/dmcdev/yama/auth/SupabaseRefreshAuthenticator.kt`
- `app/src/main/java/com/dmcdev/yama/auth/SupabaseSignInProvider.kt`
- `app/src/main/java/com/dmcdev/yama/auth/UserManager.kt`
- `app/src/main/java/com/dmcdev/yama/MapShellScreen.kt`
- `app/build.gradle.kts`
- `gradle/libs.versions.toml`

Removed Android sources:

- `app/src/main/java/com/dmcdev/yama/auth/Auth.kt`
- `app/src/main/java/com/dmcdev/yama/auth/SessionTokens.kt`
- `app/src/main/java/com/dmcdev/yama/auth/SuperTokensAuthInterceptor.kt`
- `app/src/main/java/com/dmcdev/yama/auth/SuperTokensHeaders.kt`
- `app/src/main/java/com/dmcdev/yama/auth/SuperTokensRefreshAuthenticator.kt`
- `app/src/main/java/com/dmcdev/yama/auth/SuperTokensSignInProvider.kt`

## What changed on Android

- auth backend changed from SuperTokens to Supabase
- app now builds one Supabase client from server base URL + publishable key
- email OTP now goes through Supabase Auth
- Google sign-in still starts with device Google ID token, then exchanges with Supabase Auth using ID token + nonce
- session restore now uses Supabase stored session, then refreshes current user
- access token now comes from Supabase session state
- `401` recovery now refreshes Supabase session, then retries request once
- invalid/expired refresh clears local session and notifies unauthorized listeners
- session storage moved to encrypted Supabase session persistence

## iOS plan

1. Build shared Supabase client with Supabase Swift SDK.
   - inputs: server base URL, Supabase publishable key
   - mirror Android `SupabaseClientProvider`
2. Replace old direct SuperTokens auth code.
   - keep `SignInProvider`-style surface for app shell
   - remove token/header assumptions tied to SuperTokens
3. Persist Supabase session in Keychain.
   - mirror Android `SupabaseSecureSessionManager`
4. Keep startup auth gate behavior.
   - app restores session on launch
   - if restore fails, clear local auth state
   - if restore succeeds, resolve current user before entering app
5. Implement email OTP auth with Supabase.
   - request OTP by email
   - verify OTP and persist resolved user
   - no password flow
6. Implement Google sign-in with nonce.
   - get Google ID token on device
   - send ID token + nonce to Supabase Auth
   - persist resolved user
7. Expose current access token to shared protected HTTP client.
   - attach bearer token on normal protected requests
   - refresh session on `401`
   - use single-flight refresh lock
8. Keep logout semantics.
   - best-effort remote sign-out
   - always clear local auth state
   - clear cached Google credential state if used on iOS
9. Keep unauthorized handling hook.
   - app shell still needs one place to react to forced sign-out

## Exact parity to keep

- login methods: email OTP + Google only
- `UserManager`-style local current-user cache still exists
- blank/failed restore signs user out locally
- Google sign-in uses nonce
- refresh failure that proves session invalid clears local auth state
- local sign-out does not depend on remote sign-out success
- protected app client and auth state stay wired together

## iOS notes

- prefer Supabase Swift SDK auth/session APIs over manual HTTP auth calls
- Android uses `BuildConfig.SUPABASE_PUBLISHABLE_KEY`; iOS needs equivalent config source
- Android server base URL doubles as Supabase URL; keep same assumption unless backend split later
- current `docs/ios/auth.md` and `docs/ios/networking.md` describe old SuperTokens behavior; use this doc for branch parity work

## Tests to port

- session restore success/failure
- email OTP request + verify
- Google ID token sign-in
- bearer token injection
- single-flight refresh
- invalid refresh -> forced local sign-out
- logout when remote sign-out fails
