# OAuth2 Login Flow (Google/GitHub) + JWT

This document explains what gets called, when it gets called, and how JWT is generated during OAuth2 login with Google or GitHub in this project.

## High-level overview

1. User starts OAuth2 login by visiting `/oauth2/authorization/{provider}`.
2. Spring Security redirects the user to the provider (Google or GitHub).
3. Provider authenticates the user and redirects back to `/login/oauth2/code/{provider}`.
4. Spring Security exchanges the authorization code for access tokens and loads the user profile (OAuth2 client + user service).
5. `OAuth2SuccessHandler.onAuthenticationSuccess(...)` runs, ensures the user exists (signup if missing) via `OAuth2LoginService.oauth2Login(...)`, and issues a JWT via `JwtUtil.generateToken(...)`.
6. The JWT is returned as JSON `{ "token": "..." }`.

## Detailed call sequence

### 1) Client starts the login flow

- Endpoint: `GET /oauth2/authorization/google` or `GET /oauth2/authorization/github`
- This endpoint is automatically provided by Spring Security when `spring-boot-starter-oauth2-client` is on the classpath.
- `SecurityConfig` permits `/oauth2/**` and `/login/oauth2/**` so the flow can start without a JWT.
- Code executed:
  - `SecurityConfig.securityFilterChain(...)` configures `oauth2Login(...)` and permitted paths.
  - `OAuth2AuthorizationRequestRedirectFilter.doFilter(...)` intercepts `/oauth2/authorization/{provider}` and builds the authorization request.

### 2) Redirect to provider

- Spring Security builds the provider authorization URL using config in:
  - `application.properties`
  - `spring.security.oauth2.client.registration.google.*`
  - `spring.security.oauth2.client.registration.github.*`
- The user is redirected to Google/GitHub for authentication.
- Code executed:
  - `DefaultOAuth2AuthorizationRequestResolver.resolve(...)` creates `OAuth2AuthorizationRequest`.
  - `OAuth2AuthorizationRequestRedirectFilter.sendRedirectForAuthorization(...)` issues the redirect.

### 3) Provider redirects back to the app

- Redirect URI: `/login/oauth2/code/{provider}`
- Example:
  - Google: `/login/oauth2/code/google`
  - GitHub: `/login/oauth2/code/github`
- Spring Security consumes the authorization code and exchanges it for access tokens.
- Spring Security loads the user profile and builds `OAuth2AuthenticationToken`.
- Code executed:
  - `OAuth2LoginAuthenticationFilter.attemptAuthentication(...)` handles the callback.
  - `AuthorizationCodeTokenResponseClient.getTokenResponse(...)` exchanges the code for tokens.
  - `DefaultOAuth2UserService.loadUser(...)` fetches user info.
  - `OAuth2LoginAuthenticationFilter` creates `OAuth2AuthenticationToken` and stores it in the `SecurityContext`.

### 4) `OAuth2SuccessHandler` runs

File: `src/main/java/com/example/jwt/security/OAuth2SuccessHandler.java`

Spring calls `OAuth2SuccessHandler.onAuthenticationSuccess(...)` after the provider login succeeds.

Steps inside the handler:

1. Read the provider id:
   - `oauth2Token.getAuthorizedClientRegistrationId()` → `"google"` or `"github"`.
2. Resolve a stable username:
   - Prefer `email` from the OAuth2 user attributes.
   - If missing (common with GitHub), fallback to:
     - `provider:login` or `provider:id` (e.g., `github:octocat`).
3. Call `OAuth2LoginService.oauth2Login(provider, username)` to "login or signup".
4. Serialize `AuthResponse` and write JSON to the response body.

### 5) `OAuth2LoginService.oauth2Login` (login-or-signup)

File: `src/main/java/com/example/jwt/service/OAuth2LoginService.java`

Flow:

1. Validate username:
   - If blank or null, respond with `400 Bad Request` (throws `IllegalArgumentException`, handled to 400).
2. Check if the user already exists by username:
   - If yes, reuse that user.
   - If no, create a new user:
     - `username` = resolved OAuth2 username
     - `password` = random encoded value (`oauth2:<uuid>`)
     - `role` = `"USER"`
3. If role is missing, default it to `"USER"`.
4. Generate JWT via `JwtUtil.generateToken(username, role)` and return `AuthResponse`.

Code executed:
- `UserService.findByUsername(...)` to check existing user.
- `UserService.createUser(...)` to create new user (if missing).
- `JwtUtil.generateToken(...)` to create the JWT.

### 6) JWT generation

File: `src/main/java/com/example/jwt/security/JwtUtil.java`

JWT is created by `JwtUtil.generateToken(username, role)`:

1. Build a token with:
   - `subject` = username
   - `role` = role
   - `issuedAt` = current timestamp
   - `expiration` = now + `jwt.expiration` (from `application.properties`)
2. Sign using `jwt.secret`.
3. Return a compact JWT string.

The token is then returned to the client in JSON:

```json
{"token":"<jwt>"}
```

## SecurityConfig changes in this flow

File: `src/main/java/com/example/jwt/security/SecurityConfig.java`

- Permits OAuth2 endpoints without JWT:
  - `/oauth2/**`
  - `/login/oauth2/**`
- Enables OAuth2 login with:
  - `.oauth2Login(oauth2 -> oauth2.successHandler(oauth2SuccessHandler))`
- Keeps JWT filter in place for all other requests.
- Session policy set to `IF_REQUIRED` to allow the OAuth2 login redirect flow.

## Configuration required

Set environment variables:

- `GOOGLE_CLIENT_ID`
- `GOOGLE_CLIENT_SECRET`
- `GITHUB_CLIENT_ID`
- `GITHUB_CLIENT_SECRET`

The app reads these in `application.properties`.

## Quick test

1. Start the app.
2. Open `http://localhost:8080/oauth2/authorization/google`
3. Login with Google.
4. You should receive a JSON response with the JWT.
5. Use the JWT in `Authorization: Bearer <token>` for `/api/user` or `/api/admin`.
