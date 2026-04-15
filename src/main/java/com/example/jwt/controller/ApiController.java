package com.example.jwt.controller;

import com.example.jwt.security.CustomUserDetails;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api")
public class ApiController {
    @GetMapping("/user")
    public Map<String, String> userEndpoint() {
        return Map.of("message", "Hello USER");
    }

    @GetMapping("/admin")
    public Map<String, String> adminEndpoint() {
        return Map.of("message", "Hello ADMIN");
    }

    @GetMapping("/vote-eligibility")
    public Map<String, String> voteEligibility() {
        CustomUserDetails userDetails = getAuthenticatedUser();
        Integer age = userDetails.getAge();
        if (age == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "User age is missing");
        }

        String message = age > 18 ? "He is eligible for vote" : "He is not eligible for vote";
        return Map.of("message", message);
    }

    @GetMapping("/department-welcome")
    public Map<String, String> departmentWelcome() {
        CustomUserDetails userDetails = getAuthenticatedUser();
        Long departmentId = userDetails.getDepartmentId();
        if (departmentId == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Department id is missing");
        }

        String message = departmentId == 1L ? "Welcome to department 1" : "No welcome message";
        return Map.of("message", message);
    }

    private CustomUserDetails getAuthenticatedUser() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Unauthenticated");
        }

        Object principal = authentication.getPrincipal();
        if (!(principal instanceof CustomUserDetails customUserDetails)) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Unauthenticated");
        }

        return customUserDetails;
    }
}
