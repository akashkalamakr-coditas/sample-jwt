package com.example.jwt.security;

import com.example.jwt.dto.AuthResponse;
import com.example.jwt.service.OAuth2LoginService;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.client.authentication.OAuth2AuthenticationToken;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

@Component
public class OAuth2SuccessHandler implements AuthenticationSuccessHandler {
    private final OAuth2LoginService oauth2LoginService;
    private final ObjectMapper objectMapper;

    public OAuth2SuccessHandler(OAuth2LoginService oauth2LoginService) {
        this.oauth2LoginService = oauth2LoginService;
        this.objectMapper = new ObjectMapper();
    }

    @Override
    public void onAuthenticationSuccess(
            jakarta.servlet.http.HttpServletRequest request,
            jakarta.servlet.http.HttpServletResponse response,
            Authentication authentication
    ) throws IOException {
        if (!(authentication instanceof OAuth2AuthenticationToken oauth2Token)) {
            response.setStatus(HttpStatus.UNAUTHORIZED.value());
            return;
        }

        OAuth2User oauth2User = oauth2Token.getPrincipal();
        String provider = oauth2Token.getAuthorizedClientRegistrationId();
        String username = resolveUsername(provider, oauth2User.getAttributes());

        try {
            AuthResponse authResponse = oauth2LoginService.oauth2Login(provider, username);
            response.setStatus(HttpStatus.OK.value());
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            response.getWriter().write(objectMapper.writeValueAsString(authResponse));
        } catch (ResponseStatusException ex) {
            response.setStatus(ex.getStatusCode().value());
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            response.getWriter().write(
                    objectMapper.writeValueAsString(Map.of("error", ex.getReason()))
            );
        }
    }

    private String resolveUsername(String provider, Map<String, Object> attributes) {
        Object email = attributes.get("email");
        if (email instanceof String emailValue && !emailValue.isBlank()) {
            return emailValue;
        }

        Object login = attributes.get("login");
        if (login instanceof String loginValue && !loginValue.isBlank()) {
            return provider + ":" + loginValue;
        }

        Object id = attributes.get("id");
        if (id != null) {
            return provider + ":" + id;
        }

        return null;
    }
}
