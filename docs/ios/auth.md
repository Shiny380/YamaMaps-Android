# Auth

## Purpose

Auth behavior for iOS port.
Source code wins if doc and code disagree.

## Main source files

- [`MainActivity.kt`](../../app/src/main/java/com/dmcdev/yama/MainActivity.kt)
- [`LoginScreen.kt`](../../app/src/main/java/com/dmcdev/yama/LoginScreen.kt)
- [`Auth.kt`](../../app/src/main/java/com/dmcdev/yama/auth/Auth.kt)
- [`GoogleCredentialSignIn.kt`](../../app/src/main/java/com/dmcdev/yama/auth/GoogleCredentialSignIn.kt)
- [`SuperTokensSignInProvider.kt`](../../app/src/main/java/com/dmcdev/yama/auth/SuperTokensSignInProvider.kt)
- [`SuperTokensAuthInterceptor.kt`](../../app/src/main/java/com/dmcdev/yama/auth/SuperTokensAuthInterceptor.kt)
- [`SuperTokensRefreshAuthenticator.kt`](../../app/src/main/java/com/dmcdev/yama/auth/SuperTokensRefreshAuthenticator.kt)
- [`SuperTokensHeaders.kt`](../../app/src/main/java/com/dmcdev/yama/auth/SuperTokensHeaders.kt)
- [`UserManager.kt`](../../app/src/main/java/com/dmcdev/yama/auth/UserManager.kt)
- [`Server.kt`](../../app/src/main/java/com/dmcdev/yama/utils/Server.kt)

## What exists now

- direct SuperTokens HTTP auth
- no frontend SDK
- login methods:
  - Google OIDC
  - email OTP
- no password login
- no username login
- no separate signup screen

## Startup gate

`MainActivity` does auth gate.

- `UserManager.init(context)` on launch
- app loads cached user
- cached user exists -> enter app
- no cached user -> show login
- no eager session validation on launch
- expired session found later on protected request

Match this unless product wants change.

## Local storage

`UserManager` stores:

- user JSON in plain prefs
- access token in encrypted prefs
- refresh token in encrypted prefs
- in-memory cached `currentUser`

User data and token data are separate.

## Login UI behavior

Main login branches:

- Google sign-in
- email -> request OTP
- OTP verify
- reset email flow
- debug skip-login when `BuildConfig.DEBUG_BUILD == true`

Email validation:

- max length 254
- reject `..`
- regex: `^[A-Za-z0-9+_.%-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}$`

OTP UI rules:

- challenge kept in memory only
- OTP digits only
- max 8 chars

Debug skip-login:

- fake local user only
- no real tokens
- internal/debug behavior only

## Google flow

Flow:

1. get Google ID token on device
2. send token to backend `/v0/auth/signinup`
3. backend returns session headers
4. app parses user from body
5. app saves user + tokens

Google payload:

```json
{
  "thirdPartyId": "google",
  "oAuthTokens": {
    "id_token": "<google-id-token>"
  }
}
```

Google token fetch details:

- uses `BuildConfig.GOOGLE_WEB_CLIENT_ID`
- blank client id throws
- fresh random nonce per attempt
- cancel stays cancel
- other provider failures surface as auth error

User parsing:

- expects `user.id`, `user.displayName`, `user.email`
- blank user id falls back to email
- blank display name -> `null`

## Email OTP flow

Start:

- POST `/v0/auth/signinup/code`
- body: `{ "email": "user@example.com" }`

Challenge parse is defensive.
Use first non-blank:

- `deviceId` from `deviceId` or `challengeId` or `flowId`
- `preAuthSessionId` from `preAuthSessionId` or `flowId` or `challengeId`

If missing -> fail.

Verify:

- POST `/v0/auth/signinup/code/consume`
- sends all code aliases

```json
{
  "email": "user@example.com",
  "otp": "123456",
  "code": "123456",
  "deviceId": "...",
  "preAuthSessionId": "...",
  "userInputCode": "123456"
}
```

Keep this defensive shape unless backend contract is cleaned up on purpose.

## Backend auth contract

Base auth path: `/v0/auth`

Endpoints:

- `/signinup/code`
- `/signinup/code/consume`
- `/signinup`
- `/session/refresh`
- `/signout`

Every auth/protected request uses:

- header `st-auth-mode: header`

Session headers expected from backend:

- `st-access-token` required
- `st-refresh-token` optional

Protected request auth:

- `Authorization: Bearer <access_token>`

Refresh request auth:

- `Authorization: Bearer <refresh_token>`

Header tokens. Not cookies.

## Protected request behavior

Shared client does:

- add `st-auth-mode: header`
- add access token if present
- update tokens from normal response headers too
- refresh on auth failure

Refresh behavior:

- single-flight lock
- if another request already refreshed, retry with newest token
- refresh call is `POST {}` to `/v0/auth/session/refresh`
- `401` or `403` on refresh -> sign out locally + unauthorized notify
- other refresh failures -> no retry, no forced sign-out

Important: invalid session != transient backend failure.

## Unauthorized and logout

Unauthorized handling:

- `UserManager.notifyUnauthorized()` callback list
- current listener wiring lives through map screen effect
- not clearly global app-shell observer

Manual logout:

- backend sign-out attempted
- Google credential state cleared best-effort
- local auth state always cleared
- local logout does not depend on backend success

## Exact behaviors to match

- startup auth gate uses cached user only
- Google + email OTP only
- debug skip-login may exist for internal builds
- OTP challenge is in-memory only
- all auth requests use `st-auth-mode: header`
- Google payload shape stays exact
- OTP verify payload sends `otp` + `code` + `userInputCode`
- access token required for token extraction
- refresh token may reuse previous value
- normal responses may rotate tokens
- refresh is single-flight
- invalid refresh token clears local auth state
- transient refresh failure does not clear session
- logout clears local auth state even if backend sign-out fails
- blank backend user id falls back to email

## Tests to port

Port all Android auth tests.
Add tests for:

- OTP challenge fallback keys
- OTP verify payload shape
- token extraction fallback behavior
- interceptor token updates from normal responses
- concurrent refresh single-flight behavior
- invalid refresh token logout
- transient refresh failure no logout
- logout when backend sign-out fails
- startup gate from cached user
