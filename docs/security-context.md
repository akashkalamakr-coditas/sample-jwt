## Security Context Enhancements (Age + Department)

This document explains what was added to include `age` and `departmentId` in the Spring Security
context, why those changes were needed, and how the data is retrieved through
`SecurityContextHolder.getContext().getAuthentication()`.

### Goal

Store extra user metadata (age and department id) in the authenticated principal so every request
can access it from the security context without extra queries in controllers.

### What Changed and Why

#### 1) Added fields to the user entity

**Files:** `src/main/java/com/example/jwt/entity/UserEntity.java`

**Change:**
- Added `age` and `departmentId` fields to `UserEntity`.

**Why:**
- These values are part of the user profile and must be persisted in the database so they are
  available every time the user logs in and a security principal is built.

#### 2) Accept the fields during signup

**Files:** `src/main/java/com/example/jwt/dto/SignupRequest.java`,
`src/main/java/com/example/jwt/service/UserService.java`

**Change:**
- `SignupRequest` now carries `age` and `departmentId`.
- `UserService.signup(...)` stores them in the created `UserEntity`.

**Why:**
- The values need to be persisted on user creation. Once stored, they can be loaded later and
  attached to the authenticated principal.

#### 3) Custom principal to hold extra data

**Files:** `src/main/java/com/example/jwt/security/CustomUserDetails.java`

**Change:**
- Introduced a custom `UserDetails` implementation that includes:
  - `age`
  - `departmentId`
- The class builds authorities from the user role, just like the standard Spring `User` does.

**Why:**
- Spring Security’s default `User` class only stores username, password, and authorities. To keep
  extra attributes in the security context, a custom `UserDetails` is required.

#### 4) Loading the custom principal

**Files:** `src/main/java/com/example/jwt/security/CustomUserDetailsService.java`

**Change:**
- `loadUserByUsername(...)` now returns `CustomUserDetails` instead of Spring’s `User`.

**Why:**
- The authentication pipeline always uses `UserDetailsService` to build the principal. Returning
  `CustomUserDetails` ensures the security context includes age and department id for every
  authenticated request.

#### 5) Authentication filter uses the principal’s authorities

**Files:** `src/main/java/com/example/jwt/security/JwtAuthenticationFilter.java`

**Change:**
- The filter builds `UsernamePasswordAuthenticationToken` using:
  - `userDetails` (now `CustomUserDetails`)
  - `userDetails.getAuthorities()` (instead of recomputing from the JWT)

**Why:**
- The principal already has authorities and extra attributes. Using its authorities keeps the
  authentication object consistent with the principal’s data.

#### 6) APIs that read from the security context

**Files:** `src/main/java/com/example/jwt/controller/ApiController.java`

**Change:**
- Added:
  - `GET /api/vote-eligibility` (age > 18)
  - `GET /api/department-welcome` (departmentId == 1)
- Both endpoints fetch user data from the security context.

**Why:**
- This demonstrates how any endpoint can read user metadata without extra database queries.

### How `SecurityContextHolder` Fetches the Data

When a request arrives with a valid JWT:

1. **`JwtAuthenticationFilter` extracts the token**  
   The filter parses claims, reads the username, and then calls:
   `CustomUserDetailsService.loadUserByUsername(...)`.

2. **`CustomUserDetailsService` loads the user**  
   It queries the database for the user entity and builds `CustomUserDetails`, which contains
   `age` and `departmentId`.

3. **Authentication is created and stored**  
   The filter creates a `UsernamePasswordAuthenticationToken` using the
   `CustomUserDetails` as the principal and stores it in the security context:
   `SecurityContextHolder.getContext().setAuthentication(authentication)`.

4. **Controllers fetch the same principal**  
   Inside any controller or service:
   - `Authentication authentication = SecurityContextHolder.getContext().getAuthentication();`
   - `CustomUserDetails user = (CustomUserDetails) authentication.getPrincipal();`
   - `user.getAge()` and `user.getDepartmentId()` are now available.

### Example Usage in a Controller

```java
Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
CustomUserDetails user = (CustomUserDetails) authentication.getPrincipal();

Integer age = user.getAge();
Long departmentId = user.getDepartmentId();
```

### Summary

- `age` and `departmentId` are stored in the database.
- The custom principal (`CustomUserDetails`) carries these values into the security context.
- The `Authentication` object exposes the principal, so every request can access those values
  through `SecurityContextHolder`.
