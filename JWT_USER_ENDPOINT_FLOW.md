# JWT /api/user Validation Flow

This document explains the end-to-end flow when calling `/api/user` with a JWT
token and which methods are invoked, in order, with the reason for each call.

## Preconditions (token issuance)

- A token is created during login in `UserService.login(...)`, which calls
  `JwtUtil.generateToken(username, role)` to embed `sub` (username), `role`,
  `iat`, and `exp`. This JWT is then sent by the client in the
  `Authorization: Bearer <token>` header on `/api/user`.

## Runtime flow for `GET /api/user`

1. **Spring Security filter chain starts**
   - `SecurityConfig.securityFilterChain(...)` defines the security pipeline.
   - It registers `JwtAuthenticationFilter` before
     `UsernamePasswordAuthenticationFilter`, so JWT parsing runs early on every
     request.

2. **`JwtAuthenticationFilter.doFilterInternal(...)` runs**
   - Why: it is a `OncePerRequestFilter`, so it executes once for each request.
   - It reads the `Authorization` header and checks for `"Bearer "` prefix.
   - If no header or wrong prefix, it calls `filterChain.doFilter(...)` and
     exits early (request is treated as unauthenticated).

3. **Token parsing via `JwtUtil.parseClaims(token)`**
   - Why: to validate the signature and extract `sub` and `role`.
   - If parsing fails (invalid signature/format), the filter exits early and
     continues the chain without authentication.

4. **Claims sanity checks**
   - `username = claims.getSubject()` and `role = claims.get("role")`.
   - If `username` or `role` is missing, or if an authentication is already set
     in `SecurityContextHolder`, the filter exits early.

5. **User lookup via `CustomUserDetailsService.loadUserByUsername(...)`**
   - Why: ensure the user still exists and load core identity details.
   - Internally calls `UserRepository.findByUsername(...)`.
   - If not found, a `ResponseStatusException(401)` is thrown.

6. **Token validation via `JwtUtil.isTokenValid(token, username)`**
   - Why: confirm the JWT subject matches the loaded user and that the token
     has not expired.
   - Internally re-parses claims and checks `exp > now` and
     `subject == username`.
   - If invalid, the filter exits early without authentication.

7. **Authentication is created and stored**
   - `UsernamePasswordAuthenticationToken` is created with:
     - `principal = userDetails`
     - `authorities = ROLE_<role>` from the JWT claim
   - `SecurityContextHolder.getContext().setAuthentication(...)` stores the
     authentication for downstream authorization.

8. **Authorization check for `/api/user`**
   - `SecurityConfig.securityFilterChain(...)` defines:
     - `requestMatchers("/api/user").hasRole("USER")`
   - Spring Security checks for `ROLE_USER` in the current authentication.

9. **Controller execution**
   - If authorized, Spring calls `ApiController.userEndpoint()`, which returns
     the response `{"message":"Hello USER"}`.

## What happens on failures

- **Missing/invalid token**: the filter does not authenticate the request, so
  the authorization check fails and Spring Security returns 401/403.
- **Expired token or username mismatch**: `JwtUtil.isTokenValid(...)` fails and
  the request is treated as unauthenticated.
- **User not found**: `CustomUserDetailsService` throws 401, terminating the
  request.
