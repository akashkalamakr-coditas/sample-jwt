package com.example.jwt.service;

import com.example.jwt.dto.AuthResponse;
import com.example.jwt.entity.UserEntity;
import com.example.jwt.repository.UserRepository;
import com.example.jwt.security.JwtUtil;

import java.util.Objects;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class OAuth2LoginService {
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtUtil jwtUtil;

    public OAuth2LoginService(
            UserRepository userRepository,
            PasswordEncoder passwordEncoder,
            JwtUtil jwtUtil
    ) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtUtil = jwtUtil;
    }

    public AuthResponse oauth2Login(String provider, String username) {
        if (Objects.isNull(username) || username.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, provider + " did not return a user email");
        }

        UserEntity user = userRepository.findByUsername(username)
                .orElseGet(() -> createOauthUser(username));

        if (Objects.isNull(user.getRole())) {
            user.setRole("USER");
            user = userRepository.save(user);
        }

        String accessToken = jwtUtil.generateToken(user.getUsername(), user.getRole());
        String refreshToken = jwtUtil.generateRefreshToken(user.getUsername(), user.getRole());
        return new AuthResponse(accessToken, refreshToken);
    }

    private UserEntity createOauthUser(String username) {
        UserEntity user = new UserEntity();
        user.setUsername(username);
        user.setPassword(passwordEncoder.encode("oauth2:" + UUID.randomUUID()));
        user.setRole("USER");
        return userRepository.save(user);
    }
}
