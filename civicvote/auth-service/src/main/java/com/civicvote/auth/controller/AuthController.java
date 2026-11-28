package com.civicvote.auth.controller;

import com.civicvote.auth.dto.ApiResponse;
import com.civicvote.auth.dto.AuthResponse;
import com.civicvote.auth.dto.LoginRequest;
import com.civicvote.auth.dto.RefreshRequest;
import com.civicvote.auth.dto.RegisterRequest;
import com.civicvote.auth.dto.UserResponse;
import com.civicvote.auth.exception.InvalidCredentialsException;
import com.civicvote.auth.security.AuthenticatedUser;
import com.civicvote.auth.service.AuthService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.util.Map;

/**
 * Authentication endpoints.
 *  POST /auth/register   201 Created  (+ Location header)   public
 *  POST /auth/login      200 OK                             public
 *  POST /auth/refresh    200 OK / 401                       public (needs a valid REFRESH token)
 *  GET  /auth/validate   200 OK / 401                       public (token introspection)
 *  GET  /auth/me         200 OK                             any authenticated user
 */
@RestController
@RequestMapping("/auth")
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    @PostMapping("/register")
    public ResponseEntity<ApiResponse<AuthResponse>> register(@Valid @RequestBody RegisterRequest request) {
        AuthResponse response = authService.register(request);
        return ResponseEntity
                .created(ServletUriComponentsBuilder.fromCurrentContextPath()
                        .path("/users/{id}").buildAndExpand(response.getUserId()).toUri())
                .body(ApiResponse.created("Registration successful", response));
    }

    @PostMapping("/login")
    public ResponseEntity<ApiResponse<AuthResponse>> login(@Valid @RequestBody LoginRequest request) {
        return ResponseEntity.ok(ApiResponse.ok("Login successful", authService.login(request)));
    }

    @PostMapping("/refresh")
    public ResponseEntity<ApiResponse<AuthResponse>> refresh(@Valid @RequestBody RefreshRequest request) {
        return ResponseEntity.ok(ApiResponse.ok("Token refreshed", authService.refresh(request)));
    }

    @GetMapping("/validate")
    public ResponseEntity<ApiResponse<Map<String, Object>>> validateToken(
            @RequestHeader(value = "Authorization", required = false) String authHeader) {
        if (authHeader == null || !authHeader.startsWith("Bearer ")) {
            throw new InvalidCredentialsException("Missing or invalid Authorization header");
        }
        return ResponseEntity.ok(ApiResponse.ok("Token is valid", authService.validateToken(authHeader.substring(7))));
    }

    @GetMapping("/me")
    public ResponseEntity<ApiResponse<UserResponse>> me(@AuthenticationPrincipal AuthenticatedUser user) {
        return ResponseEntity.ok(ApiResponse.ok("Current user profile", authService.me(user)));
    }
}
