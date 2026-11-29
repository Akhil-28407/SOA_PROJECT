package com.civicvote.auth.controller;

import com.civicvote.auth.dto.ApiResponse;
import com.civicvote.auth.dto.AuthResponse;
import com.civicvote.auth.dto.LoginRequest;
import com.civicvote.auth.dto.OtpRequest;
import com.civicvote.auth.dto.OtpRequestResponse;
import com.civicvote.auth.dto.OtpVerifyRequest;
import com.civicvote.auth.otp.OtpService;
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
 *  POST /auth/otp/request 202 Accepted / 429                public (passwordless sign-in, step 1)
 *  POST /auth/otp/verify  200 OK / 401 / 429                public (passwordless sign-in, step 2)
 *  GET  /auth/validate   200 OK / 401                       public (token introspection)
 *  GET  /auth/me         200 OK                             any authenticated user
 */
@RestController
@RequestMapping("/auth")
public class AuthController {

    private final AuthService authService;
    private final OtpService otpService;

    public AuthController(AuthService authService, OtpService otpService) {
        this.authService = authService;
        this.otpService = otpService;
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

    /** Step 1 of passwordless sign-in: send a one-time code to the account's e-mail. */
    @PostMapping("/otp/request")
    public ResponseEntity<ApiResponse<OtpRequestResponse>> requestOtp(@Valid @RequestBody OtpRequest request) {
        return ResponseEntity.status(org.springframework.http.HttpStatus.ACCEPTED)
                .body(ApiResponse.success(org.springframework.http.HttpStatus.ACCEPTED,
                        "If an account exists for this e-mail, a sign-in code has been sent", otpService.requestCode(request.getEmail())));
    }

    /** Step 2: exchange the code for the normal access + refresh token pair. */
    @PostMapping("/otp/verify")
    public ResponseEntity<ApiResponse<AuthResponse>> verifyOtp(@Valid @RequestBody OtpVerifyRequest request) {
        return ResponseEntity.ok(ApiResponse.ok("Login successful (one-time code)",
                otpService.verifyCode(request.getEmail(), request.getCode())));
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
