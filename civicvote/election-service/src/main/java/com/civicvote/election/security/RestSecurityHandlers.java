package com.civicvote.election.security;

import com.civicvote.election.dto.ApiResponse;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.stereotype.Component;

import java.io.IOException;

/**
 * Writes 401 / 403 responses in the standard {@link ApiResponse} format, with a machine-readable
 * {@code code} and an RFC 6750 {@code WWW-Authenticate} header:
 *   TOKEN_MISSING  no Authorization header
 *   TOKEN_EXPIRED  genuine token past its expiry  -> client should call POST /auth/refresh
 *   TOKEN_INVALID  bad signature, wrong issuer, malformed, or a refresh token used as access token
 *   ACCESS_DENIED  valid token, role not permitted (403)
 */
@Component
public class RestSecurityHandlers implements AuthenticationEntryPoint, AccessDeniedHandler {

    /** Code + message + WWW-Authenticate value describing why a request is unauthenticated. */
    public record AuthFailure(String code, String message, String wwwAuthenticate) {}

    private final ObjectMapper objectMapper;

    public RestSecurityHandlers(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public static AuthFailure describe(HttpServletRequest request) {
        Object attr = request.getAttribute(JwtAuthenticationFilter.VERIFICATION_ATTRIBUTE);
        if (attr instanceof JwtUtil.Verification v && v.status() == JwtUtil.TokenStatus.EXPIRED) {
            return new AuthFailure("TOKEN_EXPIRED",
                    "Access token expired at " + v.expiredAt() + ". Obtain a new one with POST /auth/refresh",
                    "Bearer realm=\"civicvote\", error=\"invalid_token\", error_description=\"The access token expired\"");
        }
        if (attr instanceof JwtUtil.Verification) {
            return new AuthFailure("TOKEN_INVALID",
                    "Invalid access token (bad signature, wrong issuer, malformed, or not an access token)",
                    "Bearer realm=\"civicvote\", error=\"invalid_token\", error_description=\"The access token is invalid\"");
        }
        return new AuthFailure("TOKEN_MISSING",
                "Authentication required: provide a valid 'Authorization: Bearer <JWT>' header",
                "Bearer realm=\"civicvote\"");
    }

    /** 401 — no token, bad signature, wrong issuer, wrong type or expired token. */
    @Override
    public void commence(HttpServletRequest request, HttpServletResponse response,
                         AuthenticationException authException) throws IOException {
        AuthFailure failure = describe(request);
        response.setHeader(HttpHeaders.WWW_AUTHENTICATE, failure.wwwAuthenticate());
        write(request, response, HttpStatus.UNAUTHORIZED, failure.code(), failure.message());
    }

    /** 403 — valid token, but the role is not allowed on this endpoint. */
    @Override
    public void handle(HttpServletRequest request, HttpServletResponse response,
                       AccessDeniedException accessDeniedException) throws IOException {
        write(request, response, HttpStatus.FORBIDDEN, "ACCESS_DENIED",
                "Access denied: your role is not permitted to perform this operation");
    }

    private void write(HttpServletRequest request, HttpServletResponse response,
                       HttpStatus status, String code, String message) throws IOException {
        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        objectMapper.writeValue(response.getOutputStream(),
                ApiResponse.authError(status, code, message, request.getRequestURI()));
    }
}
