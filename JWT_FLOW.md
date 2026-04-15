# JWT Authentication Flow

This document describes how JWTs are generated and validated in this project, including the exact Spring Security filters and when they execute.

---

## 1) End-to-End Flow

```
Signup -> User saved (BCrypt password) -> Login -> JWT issued -> Client calls secured API
-> JWT filter validates token -> SecurityContext set -> Authorization checks -> Controller
```

---

## 2) Signup Flow (POST /auth/signup)

1. `AuthController.signup(...)` receives JSON payload.
2. `UserService.signup(...)` validates uniqueness.
3. Password is encrypted using `BCryptPasswordEncoder`.
4. User is persisted with default role: `USER`.

---

## 3) Login Flow (POST /auth/login)

### 3.1 AuthenticationManager + DaoAuthenticationProvider

1. `AuthController.login(...)` receives username and password.
2. `UserService.login(...)` creates a `UsernamePasswordAuthenticationToken`.
3. `AuthenticationManager.authenticate(...)` is invoked.
4. `DaoAuthenticationProvider`:
   - Delegates to `CustomUserDetailsService.loadUserByUsername(...)`.
   - Loads user from DB and returns Spring `UserDetails` with role `ROLE_<role>`.
   - Compares raw password with BCrypt hash using `PasswordEncoder`.
5. If credentials are valid, control returns to `UserService.login(...)`.

### 3.2 JWT Generation

1. `JwtUtil.generateToken(username, role)` is called.
2. The JWT is built with:
   - `sub` (subject): username
   - `role`: user role
   - `iat`: issued-at
   - `exp`: expiration (now + `jwt.expiration`)
3. JWT is signed using:
   - Secret: `jwt.secret` from `application.properties`
   - Algorithm: `HS256`
4. Token is returned as JSON:
   ```json
   { "token": "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9..." }
   ```

---

## 4) Validation Flow (Detailed Filter Execution)

Spring Security processes every request through a filter chain.  
The JWT validation is done inside a custom filter that executes **before** the standard username/password filter.

### 4.1 Security Filter Chain Setup

Configured in `SecurityConfig`:

```
addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class)
```

This guarantees the JWT filter runs early and can populate the `SecurityContext` before authorization checks.

### 4.2 Request Lifecycle with Filters

Below is the relevant filter flow for a secured request (e.g., `GET /api/user`):

1. **SecurityContextHolderFilter**
   - Initializes `SecurityContext` for the request.
2. **CorsFilter** (if enabled)
   - Handles CORS preflight checks.
3. **CsrfFilter**
   - Disabled in this project (`csrf.disable()`).
4. **LogoutFilter**
   - Skips because no logout endpoint is triggered.
5. **JwtAuthenticationFilter** (custom, OncePerRequestFilter)
   - Extracts `Authorization` header.
   - Validates and parses token.
   - Sets authentication in `SecurityContext`.
6. **UsernamePasswordAuthenticationFilter**
   - Not used for JWT endpoints (login is handled manually in controller).
7. **AnonymousAuthenticationFilter**
   - Sets anonymous authentication if `SecurityContext` is empty.
8. **ExceptionTranslationFilter**
   - Converts authentication/authorization exceptions into HTTP responses.
9. **AuthorizationFilter**
   - Enforces `hasRole("USER")` or `hasRole("ADMIN")`.
10. **DispatcherServlet**
    - Routes request to controller if authorized.

### 4.3 JwtAuthenticationFilter: Step-by-Step

Executed once per request:

1. **Read Header**
   - Looks for `Authorization: Bearer <token>`.
   - If missing or malformed, continues without authentication.
2. **Parse Token**
   - `JwtUtil.parseClaims(token)` verifies signature and extracts claims.
   - If parsing fails, request continues unauthenticated.
3. **Extract Claims**
   - Reads `sub` (username) and `role`.
   - If either is missing, request continues unauthenticated.
4. **Load UserDetails**
   - `UserDetailsService.loadUserByUsername(...)` loads the user.
5. **Validate Token**
   - `JwtUtil.isTokenValid(token, username)` checks:
     - Subject matches username
     - Expiration is in the future
6. **Set SecurityContext**
   - Creates `UsernamePasswordAuthenticationToken` with:
     - Principal: `UserDetails`
     - Authorities: `ROLE_<role>` from JWT claim
   - Sets authentication in `SecurityContextHolder`.

At this point, downstream filters and controllers see the request as authenticated.

---

## 5) Authorization Rules

Configured in `SecurityConfig`:

```
/auth/**   -> permitAll
/api/user  -> hasRole("USER")
/api/admin -> hasRole("ADMIN")
```

### Example Outcomes

- `ROLE_USER` token calling `/api/user` → ✅ Allowed
- `ROLE_USER` token calling `/api/admin` → ❌ 403 Forbidden
- Missing/invalid token calling `/api/user` → ❌ 401 Unauthorized

---

## 6) Quick Reference: What Validates the Token

- **Signature**: verified in `JwtUtil.parseClaims(...)`
- **Expiration**: checked in `JwtUtil.isTokenValid(...)`
- **User existence**: verified by `UserDetailsService`
- **Role enforcement**: checked by `AuthorizationFilter` using `hasRole(...)`

---

## 7) Flow Summary

```
Client -> Bearer Token -> JwtAuthenticationFilter -> SecurityContext -> AuthorizationFilter
-> Controller (if authorized)
```

