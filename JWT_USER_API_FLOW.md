# JWT Validation Flow for `GET /api/user`

This document explains, step by step, what happens when you call the
`GET /api/user` endpoint with a JWT, starting from Postman and ending
with the response. It is based on the exact code in this project.

---

## 1) The endpoint you are calling

Controller method:

```
GET /api/user  -> ApiController.userEndpoint()
```

This method only returns a simple map:
`{"message": "Hello USER"}`.

The important part is **how the request is authenticated and authorized**
before it reaches this controller.

---

## 2) Postman request (example)

**HTTP request**

```
GET http://localhost:8080/api/user
Authorization: Bearer <jwt_token_here>
```

Example token payload (decoded):

```json
{
  "sub": "alice",
  "role": "USER",
  "iat": 1712650000,
  "exp": 1712653600
}
```

Important fields:

- `sub` is the username.
- `role` is the role string stored in DB.
- `exp` is the expiration time.

The token is signed using the secret in `application.properties`:
`jwt.secret=your_secret_key_change_me_please_32_chars_min`.

---

## 3) Security configuration that drives the flow

The security rules are defined in `SecurityConfig`:

- `/auth/**` is **public**.
- `/api/user` requires **ROLE_USER**.
- `/api/admin` requires **ROLE_ADMIN**.
- All other routes require authentication.

Also:

- CSRF is disabled.
- Session policy is STATELESS.
- `JwtAuthenticationFilter` runs **before**
  `UsernamePasswordAuthenticationFilter`.

This ordering is critical: the JWT filter must run early to populate
the `SecurityContext` before authorization happens.

---

## 4) Step-by-step flow for `GET /api/user`

Below is the actual runtime flow in your application.

### Step 1: Request enters Spring Security filter chain

Spring Security wraps the request with a chain of filters.
Some key filters involved in your flow:

1) `SecurityContextHolderFilter`  
   Initializes an empty `SecurityContext` for this request.

2) `JwtAuthenticationFilter`  
   This is your custom JWT filter (described in detail below).

3) `AuthorizationFilter`  
   Enforces the `.hasRole("USER")` rule for `/api/user`.

4) `DispatcherServlet`  
   Routes to `ApiController.userEndpoint()` if authorized.

---

### Step 2: `JwtAuthenticationFilter` executes

This is the core of JWT validation. The filter runs once per request.

**2.1 Read Authorization header**

```
Authorization: Bearer <token>
```

If:

- header is missing, OR
- does not start with `Bearer `

then the filter **does nothing** and immediately continues the chain.
No authentication is set, so the request stays anonymous.

**2.2 Extract token**

The token string is extracted:

```
String token = header.substring(7);
```

**2.3 Parse and verify JWT signature**

The filter calls:

```
jwtUtil.parseClaims(token)
```

This method:

- verifies the signature using `jwt.secret`
- checks the token format
- returns the JWT claims

If parsing fails, the filter **does not authenticate** the request.

**2.4 Extract claims**

From the claims:

- `sub` -> username
- `role` -> role string

If either is missing, the request remains unauthenticated.

**2.5 Load user details from DB**

The filter loads user info:

```
userDetailsService.loadUserByUsername(username)
```

This verifies the user still exists in the database.
If the user is missing, an error is thrown and the request fails.

**2.6 Validate token against user**

The filter validates:

```
jwtUtil.isTokenValid(token, userDetails.getUsername())
```

This ensures:

- the `sub` claim matches the DB user
- the token is not expired

If invalid, authentication is not set.

**2.7 Set authentication in SecurityContext**

If everything is valid, the filter creates:

```
new UsernamePasswordAuthenticationToken(
  userDetails,
  null,
  List.of(new SimpleGrantedAuthority("ROLE_" + role))
)
```

Then it stores it in:

```
SecurityContextHolder.getContext().setAuthentication(authentication);
```

At this point the request is fully authenticated and carries the
`ROLE_USER` authority (because the token had `role: USER`).

---

### Step 3: `AuthorizationFilter` enforces access rules

Now Spring checks authorization rules from `SecurityConfig`:

```
/api/user -> hasRole("USER")
```

If the request has `ROLE_USER` -> it is allowed.
Otherwise -> access is denied.

---

### Step 4: Controller is invoked

If authenticated and authorized, the request reaches:

```
ApiController.userEndpoint()
```

Return value:

```json
{ "message": "Hello USER" }
```

---

## 5) Common outcomes and examples

### Case A: Valid USER token

**Request**

```
GET /api/user
Authorization: Bearer <valid token with role USER>
```

**Response**

```json
{ "message": "Hello USER" }
```

---

### Case B: Missing token

**Request**

```
GET /api/user
```

**Flow**

- No JWT -> filter skips
- No authentication -> `AuthorizationFilter` blocks

**Response (typical)**

```
401 Unauthorized
```

---

### Case C: Invalid or expired token

**Request**

```
GET /api/user
Authorization: Bearer <expired or tampered token>
```

**Flow**

- JWT parsing or expiration check fails
- No authentication is set
- Authorization fails

**Response (typical)**

```
401 Unauthorized
```

---

### Case D: Token with ADMIN role calling /api/user

**Request**

```
GET /api/user
Authorization: Bearer <valid token with role ADMIN>
```

**Flow**

- Authentication is set with ROLE_ADMIN
- Rule requires ROLE_USER

**Response (typical)**

```
403 Forbidden
```

---

## 6) Where each validation happens (quick map)

- **Signature validation**  
  `JwtUtil.parseClaims(...)`

- **Expiration validation**  
  `JwtUtil.isTokenValid(...)`

- **User existence check**  
  `CustomUserDetailsService.loadUserByUsername(...)`

- **Role enforcement**  
  `AuthorizationFilter` using rules in `SecurityConfig`

---

## 7) End-to-end timeline summary

```
Postman Request
  -> SecurityContextHolderFilter
  -> JwtAuthenticationFilter (parse + validate + set context)
  -> AuthorizationFilter (hasRole("USER"))
  -> ApiController.userEndpoint()
  -> Response: { "message": "Hello USER" }
```

