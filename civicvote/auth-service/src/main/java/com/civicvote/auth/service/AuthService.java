package com.civicvote.auth.service;

import com.civicvote.auth.dto.AuthResponse;
import com.civicvote.auth.dto.LoginRequest;
import com.civicvote.auth.dto.RefreshRequest;
import com.civicvote.auth.dto.RegisterRequest;
import com.civicvote.auth.dto.UserResponse;
import com.civicvote.auth.entity.Role;
import com.civicvote.auth.entity.User;
import com.civicvote.auth.exception.AccountDisabledException;
import com.civicvote.auth.exception.ApiException;
import com.civicvote.auth.exception.DuplicateResourceException;
import com.civicvote.auth.exception.InvalidCredentialsException;
import com.civicvote.auth.exception.ResourceNotFoundException;
import com.civicvote.auth.repository.UserRepository;
import com.civicvote.auth.security.AuthenticatedUser;
import com.civicvote.auth.security.JwtUtil;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Map;

/**
 * Registration, login and token introspection.
 * Class-level readOnly transaction; write operations override with @Transactional.
 */
@Service
@Transactional(readOnly = true)
public class AuthService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtUtil jwtUtil;

    public AuthService(UserRepository userRepository,
                       PasswordEncoder passwordEncoder,
                       JwtUtil jwtUtil) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtUtil = jwtUtil;
    }

    /** Public registration — always a VOTER. Asking for ADMIN is a privilege-escalation attempt -> 403. */
    @Transactional
    public AuthResponse register(RegisterRequest request) {
        if (request.getRole() != null && !request.getRole().isBlank()
                && !Role.VOTER.name().equalsIgnoreCase(request.getRole().trim())) {
            throw new ApiException(HttpStatus.FORBIDDEN,
                    "Public registration can only create VOTER accounts. ADMIN accounts are created by an existing admin.");
        }

        String email = request.getEmail().trim().toLowerCase();
        if (userRepository.existsByEmailIgnoreCase(email)) {
            throw new DuplicateResourceException("Email already registered: " + email);
        }
        if (userRepository.existsByUsernameIgnoreCase(request.getUsername())) {
            throw new DuplicateResourceException("Username already taken: " + request.getUsername());
        }

        User user = new User(request.getUsername(), email,
                passwordEncoder.encode(request.getPassword()), Role.VOTER);
        User saved = userRepository.save(user);
        return issueTokens(saved);
    }

    /** Login: generic error message for unknown email AND wrong password (prevents user enumeration). */
    @Transactional
    public AuthResponse login(LoginRequest request) {
        User user = userRepository.findByEmailIgnoreCase(request.getEmail().trim())
                .orElseThrow(() -> new InvalidCredentialsException("Invalid email or password"));

        if (!passwordEncoder.matches(request.getPassword(), user.getPassword())) {
            throw new InvalidCredentialsException("Invalid email or password");
        }
        if (!user.isEnabled()) {
            throw new AccountDisabledException("Account is disabled. Contact an administrator.");
        }

        userRepository.updateLastLogin(user.getId(), LocalDateTime.now());
        return issueTokens(user);
    }

    /**
     * Token refresh with rotation: a valid REFRESH token returns a NEW access + refresh pair.
     * Role and enabled-status are re-read from the database, so a promotion / demotion / disable
     * takes effect at the next refresh without waiting for the old refresh token to expire.
     */
    public AuthResponse refresh(RefreshRequest request) {
        JwtUtil.Verification v = jwtUtil.verify(request.getRefreshToken(), JwtUtil.REFRESH);
        if (v.status() == JwtUtil.TokenStatus.EXPIRED) {
            throw new InvalidCredentialsException("Refresh token expired at " + v.expiredAt() + ". Please sign in again");
        }
        if (v.status() != JwtUtil.TokenStatus.VALID) {
            throw new InvalidCredentialsException("Invalid refresh token (an access token cannot be used to refresh)");
        }
        User user = userRepository.findById(v.user().getUserId())
                .orElseThrow(() -> new InvalidCredentialsException("User no longer exists"));
        if (!user.isEnabled()) {
            throw new AccountDisabledException("Account is disabled. Contact an administrator.");
        }
        return issueTokens(user);
    }

    /** Token introspection used by other services / the gateway for debugging. */
    public Map<String, Object> validateToken(String token) {
        AuthenticatedUser user = jwtUtil.authenticate(token)
                .orElseThrow(() -> new InvalidCredentialsException("Token is invalid or expired"));
        return Map.of(
                "valid", true,
                "userId", user.getUserId(),
                "username", user.getUsername(),
                "role", user.getRole(),
                "email", user.getEmail()
        );
    }

    /** Current user's profile, loaded fresh from the database. */
    public UserResponse me(AuthenticatedUser principal) {
        return userRepository.findById(principal.getUserId())
                .map(UserResponse::from)
                .orElseThrow(() -> new ResourceNotFoundException("User no longer exists"));
    }

    /** Issues a fresh access + refresh token pair for the user (shared by password, OTP and refresh flows). */
    public AuthResponse issueTokens(User user) {
        String token = jwtUtil.generateToken(user.getId(), user.getEmail(), user.getUsername(), user.getRole().name());
        AuthResponse response = new AuthResponse(token, jwtUtil.getExpirationMs(), user.getId(),
                user.getUsername(), user.getEmail(), user.getRole().name());
        response.setRefreshToken(jwtUtil.generateRefreshToken(user.getId(), user.getEmail(),
                user.getUsername(), user.getRole().name()));
        response.setRefreshExpiresInMs(jwtUtil.getRefreshExpirationMs());
        return response;
    }
}
