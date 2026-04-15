package com.example.jwt.service;

import com.example.jwt.dto.AuthResponse;
import com.example.jwt.dto.LoginRequest;
import com.example.jwt.dto.SignupRequest;
import com.example.jwt.dto.UserResponse;
import com.example.jwt.entity.RefreshToken;
import com.example.jwt.entity.UserEntity;
import com.example.jwt.repository.RefreshTokenRepository;
import com.example.jwt.repository.UserRepository;
import com.example.jwt.security.JwtUtil;

import java.util.Date;
import java.util.Map;
import java.util.Objects;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class UserService {
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuthenticationManager authenticationManager;
    private final JwtUtil jwtUtil;
    private final RefreshTokenRepository refreshTokenRepository;

    @Value("${jwt.expiration}")
    private final long expirationMillis;

    public UserService(
            UserRepository userRepository,
            PasswordEncoder passwordEncoder,
            AuthenticationManager authenticationManager,
            JwtUtil jwtUtil,
            RefreshTokenRepository refreshTokenRepository,
            @Value("${jwt.expiration}")
            long expirationMillis
    ) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.authenticationManager = authenticationManager;
        this.jwtUtil = jwtUtil;
        this.refreshTokenRepository = refreshTokenRepository;
        this.expirationMillis = expirationMillis;
    }

    public UserResponse signup(SignupRequest request) {
        if (userRepository.existsByUsername(request.getUsername())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Username already exists");
        }

        UserEntity user = new UserEntity();
        user.setUsername(request.getUsername());
        user.setPassword(passwordEncoder.encode(request.getPassword()));
        user.setRole("USER");
        user.setAge(request.getAge());
        user.setDepartmentId(request.getDepartmentId());

        UserEntity saved = userRepository.save(user);
        return new UserResponse(saved.getId(), saved.getUsername(), saved.getRole());
    }

    public AuthResponse login(LoginRequest request) {
        authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(request.getUsername(), request.getPassword())
        );

        UserEntity user = userRepository.findByUsername(request.getUsername())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid credentials"));

        if (Objects.isNull(user.getRole())) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid credentials");
        }

        String accessToken = jwtUtil.generateToken(user.getUsername(), user.getRole());
        String refreshToken = jwtUtil.generateRefreshToken(user.getUsername(), user.getRole());

        refreshTokenRepository.save(new RefreshToken(refreshToken, request.getUsername(), new Date(System.currentTimeMillis() + expirationMillis * 24 * 60)));

        return new AuthResponse(accessToken, refreshToken);
    }

    public Map<String, String> RefreshToken(String request) {

        if (jwtUtil.isTokenValid(request, "")) {
            throw new RuntimeException("Invalid Refresh Token");
        }

        RefreshToken storedToken = refreshTokenRepository.findByToken(request).orElseThrow(() -> new RuntimeException("Invalid Refresh Token"));

        if (storedToken.getExpiryDate().before(new Date())) {
            throw new RuntimeException("Expired Refresh Token");
        }

        String username = jwtUtil.parseClaims(request).getSubject();
        UserEntity user = userRepository.findByUsername(username)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid credentials"));
        String newAccessToken = jwtUtil.generateToken(username, user.getRole());

        return Map.of("newAccessToken", newAccessToken);
    }

    public void logout(String request){
        refreshTokenRepository.deleteByToken(request);
    }
}
