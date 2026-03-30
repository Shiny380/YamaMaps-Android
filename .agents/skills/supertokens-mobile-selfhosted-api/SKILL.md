---
name: supertokens-mobile-selfhosted-api
description: Build and maintain SuperTokens integrations for native mobile apps (Android/iOS/React Native/Flutter) using a self-hosted SuperTokens deployment and direct HTTP APIs instead of frontend SDKs. Use when implementing login, session refresh, sign out, OAuth2/unified login handoff, token storage, backend route protection, or tenant-aware auth flows where mobile clients call backend-auth endpoints directly.
---

# SuperTokens Mobile (Self-Hosted, API-Only)

Use this skill to implement SuperTokens auth for mobile apps without using frontend SDKs.

## Core Operating Rules

- Use HTTP APIs and server-side verification only; do not add SuperTokens frontend/mobile SDKs.
- Prefer self-hosted deployment assumptions (own Core + own backend API service).
- Treat mobile as an untrusted client: keep privileged operations on backend services.
- Prefer short-lived access tokens and refresh through dedicated refresh APIs.
- Store tokens in platform-secure storage (Android Keystore / EncryptedSharedPreferences, iOS Keychain, secure equivalents).
- Use official docs in markdown form (`.md` URLs) and `llms.txt` discovery when adding or updating flows.

## Documentation-first workflow

1. Open docs in markdown format by appending `.md` to URLs.
2. Start from `https://supertokens.com/docs/llms.txt` to discover exact pages.
3. Use these anchors first:
   - Quickstart AI docs: `https://supertokens.com/docs/quickstart/build-with-ai-tools.md`
   - Self-hosting: `https://supertokens.com/docs/deployment/self-host-supertokens.md`
   - Session verification: `https://supertokens.com/docs/additional-verification/session-verification/protect-api-routes.md`
   - Unified login mobile handoff: `https://supertokens.com/docs/authentication/unified-login/quickstart-guides/reuse-website-login.md`
4. If endpoint behavior is unclear, resolve from reference docs (FDI/CDI) before coding.

## Architecture pattern (API-only mobile)

Use this split:

- **Mobile app**
  - Calls your backend auth endpoints over HTTPS.
  - Stores tokens securely.
  - Sends bearer access token to protected APIs.
  - Performs refresh when receiving auth-expired responses.

- **Backend API**
  - Integrates SuperTokens backend SDK.
  - Exposes auth endpoints (sign in/up, refresh, sign out, password reset, etc.).
  - Verifies session/access token for protected routes.
  - Applies claims / RBAC / tenant checks.

- **Self-hosted SuperTokens Core**
  - Runs in your infrastructure with persistent database.
  - Protected via API key and network controls.
  - Used by backend SDK and admin/tenant operations.

## Recommended implementation sequence

1. **Deploy Core (self-hosted)**
   - Stand up SuperTokens Core and database in your environment.
   - Keep Core API key and DB credentials in server-side secrets.
   - Ensure TLS termination and restricted network access.

2. **Initialize backend auth service**
   - Configure backend SDK (`connectionURI`, `apiKey`, `appInfo`).
   - Enable only required recipes (EmailPassword / Passwordless / ThirdParty / Session / Unified Login).
   - Add route-level session verification middleware or equivalent.

3. **Expose mobile-friendly auth endpoints**
   - Create endpoints for sign-up/sign-in, refresh, sign-out, and profile/session checks.
   - Return API responses that mobile clients can parse deterministically.
   - Map backend auth errors to stable error codes for app UX.

4. **Implement mobile token lifecycle (no SDK)**
   - Save access + refresh token securely.
   - Attach access token as `Authorization: Bearer <token>` on protected API calls.
   - On expired/invalid access token, call refresh endpoint, rotate tokens, retry once.
   - If refresh fails (revoked/expired), clear local auth state and force re-auth.

5. **Secure protected APIs**
   - Verify sessions server-side on each protected route.
   - Enforce claim checks for role/tenant constraints.
   - Never trust client-side role flags or tenant IDs without verification.

6. **Add logout and revocation behavior**
   - Call sign-out endpoint from mobile.
   - Clear local token storage.
   - Handle remote revocation by treating refresh failure as logged-out.

## Mobile-specific guidance

- Implement an HTTP interceptor/authenticator that:
  - Adds bearer token on each protected request.
  - Serializes concurrent refresh attempts (single-flight lock).
  - Retries original request exactly once after refresh success.
- Keep refresh token out of logs/crash reports.
- Do not store tokens in plain SharedPreferences/UserDefaults.
- Enforce HTTPS and certificate validation.
- Use deep links/app links when implementing OAuth2 / Unified Login redirects.

## Unified login for mobile (web-to-app handoff)

When reusing website login UX for mobile:

- Create OAuth2 clients in SuperTokens Core.
- Use authorize + token endpoints from the created client configuration.
- Handle callback via app deep link.
- Exchange authorization code for tokens via OAuth/OIDC client flow.
- Persist returned tokens in secure storage and treat them like normal API-only session credentials.

## Self-hosted operational checklist

- Core database persistence enabled and backed up.
- API key configured and never shipped to the mobile client.
- Core and backend version compatibility verified before upgrades.
- Metrics/logging enabled for auth failures, refresh churn, and suspicious activity.
- Environment parity (dev/staging/prod) for domains, callback URIs, and tenant IDs.

## Common pitfalls to avoid

- Adding frontend SDK dependencies in mobile app despite API-only requirement.
- Calling privileged Core admin endpoints directly from mobile.
- Not rotating tokens after refresh.
- Retrying failed requests infinitely on 401/403.
- Mixing tenant context incorrectly (missing tenant_id propagation/validation).
- Skipping backend session verification because token appears structurally valid.

## Definition of done (integration task)

Consider work complete only when all are true:

- Self-hosted Core connection works from backend.
- Mobile sign-in works and returns usable tokens.
- Protected endpoint access succeeds with valid access token.
- Expired access token path refreshes and retries successfully.
- Refresh failure path forces clean sign-out and re-auth.
- Backend route protection and claim checks are active.
- OAuth2 deep-link callback flow works (if Unified Login is used).
- Secrets are server-side only; no privileged keys in mobile binaries.
