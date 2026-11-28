package com.civicvote.auth.service;

import com.civicvote.auth.dto.AuthResponse;
import com.civicvote.auth.dto.LoginRequest;
import com.civicvote.auth.dto.RegisterRequest;
import com.civicvote.auth.entity.Role;
import com.civicvote.auth.entity.User;
import com.civicvote.auth.exception.AccountDisabledException;
import com.civicvote.auth.exception.ApiException;
import com.civicvote.auth.exception.DuplicateResourceException;
import com.civicvote.auth.exception.InvalidCredentialsException;
import com.civicvote.auth.repository.UserRepository;
import com.civicvote.auth.security.JwtUtil;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("Auth Service — registration & login business rules")
class AuthServiceTest {

    @Mock private UserRepository userRepository;
    @Mock private PasswordEncoder passwordEncoder;
    @Mock private JwtUtil jwtUtil;

    @InjectMocks private AuthService authService;

    private RegisterRequest registerRequest(String role) {
        RegisterRequest r = new RegisterRequest("alice", "Alice@CivicVote.edu", "Secure123");
        r.setRole(role);
        return r;
    }

    private User user(long id, Role role, boolean enabled) {
        User u = new User("alice", "alice@civicvote.edu", "$hash", role);
        u.setId(id);
        u.setEnabled(enabled);
        return u;
    }

    @Test
    @DisplayName("Public registration creates a VOTER with a BCrypt-hashed password and normalised email")
    void register_CreatesVoter() {
        when(userRepository.existsByEmailIgnoreCase("alice@civicvote.edu")).thenReturn(false);
        when(userRepository.existsByUsernameIgnoreCase("alice")).thenReturn(false);
        when(passwordEncoder.encode("Secure123")).thenReturn("$bcrypt");
        when(userRepository.save(any(User.class))).thenAnswer(inv -> {
            User u = inv.getArgument(0);
            u.setId(1L);
            return u;
        });
        when(jwtUtil.generateToken(1L, "alice@civicvote.edu", "alice", "VOTER")).thenReturn("jwt");

        AuthResponse response = authService.register(registerRequest(null));

        ArgumentCaptor<User> saved = ArgumentCaptor.forClass(User.class);
        verify(userRepository).save(saved.capture());
        assertEquals(Role.VOTER, saved.getValue().getRole());
        assertEquals("$bcrypt", saved.getValue().getPassword());
        assertEquals("alice@civicvote.edu", saved.getValue().getEmail());
        assertEquals("jwt", response.getToken());
        assertEquals("VOTER", response.getRole());
    }

    @Test
    @DisplayName("[Security] Self-registration as ADMIN is rejected with 403 (no privilege escalation)")
    void register_AsAdmin_Forbidden() {
        ApiException ex = assertThrows(ApiException.class, () -> authService.register(registerRequest("ADMIN")));
        assertEquals(HttpStatus.FORBIDDEN, ex.getStatus());
        verify(userRepository, never()).save(any());
    }

    @Test
    @DisplayName("Duplicate email -> 409 Conflict")
    void register_DuplicateEmail_Conflict() {
        when(userRepository.existsByEmailIgnoreCase("alice@civicvote.edu")).thenReturn(true);
        assertThrows(DuplicateResourceException.class, () -> authService.register(registerRequest("VOTER")));
        verify(userRepository, never()).save(any());
    }

    @Test
    @DisplayName("Duplicate username -> 409 Conflict")
    void register_DuplicateUsername_Conflict() {
        when(userRepository.existsByEmailIgnoreCase(anyString())).thenReturn(false);
        when(userRepository.existsByUsernameIgnoreCase("alice")).thenReturn(true);
        assertThrows(DuplicateResourceException.class, () -> authService.register(registerRequest(null)));
    }

    @Test
    @DisplayName("Valid login returns a token and records last-login time")
    void login_Valid() {
        User u = user(5L, Role.ADMIN, true);
        when(userRepository.findByEmailIgnoreCase("alice@civicvote.edu")).thenReturn(Optional.of(u));
        when(passwordEncoder.matches("Secure123", "$hash")).thenReturn(true);
        when(jwtUtil.generateToken(5L, "alice@civicvote.edu", "alice", "ADMIN")).thenReturn("jwt");

        AuthResponse response = authService.login(new LoginRequest("alice@civicvote.edu", "Secure123"));

        assertEquals("jwt", response.getToken());
        assertEquals("ADMIN", response.getRole());
        verify(userRepository).updateLastLogin(eq(5L), any());
    }

    @Test
    @DisplayName("Wrong password -> 401 with a generic message (no user enumeration)")
    void login_WrongPassword() {
        when(userRepository.findByEmailIgnoreCase(anyString())).thenReturn(Optional.of(user(5L, Role.VOTER, true)));
        when(passwordEncoder.matches(anyString(), anyString())).thenReturn(false);

        InvalidCredentialsException ex = assertThrows(InvalidCredentialsException.class,
                () -> authService.login(new LoginRequest("alice@civicvote.edu", "bad")));
        assertEquals("Invalid email or password", ex.getMessage());
    }

    @Test
    @DisplayName("Unknown email -> same 401 message as wrong password")
    void login_UnknownEmail() {
        when(userRepository.findByEmailIgnoreCase(anyString())).thenReturn(Optional.empty());
        InvalidCredentialsException ex = assertThrows(InvalidCredentialsException.class,
                () -> authService.login(new LoginRequest("ghost@civicvote.edu", "x")));
        assertEquals("Invalid email or password", ex.getMessage());
    }

    @Test
    @DisplayName("Disabled account -> 403 even with correct password")
    void login_Disabled() {
        when(userRepository.findByEmailIgnoreCase(anyString())).thenReturn(Optional.of(user(5L, Role.VOTER, false)));
        when(passwordEncoder.matches(anyString(), anyString())).thenReturn(true);
        assertThrows(AccountDisabledException.class,
                () -> authService.login(new LoginRequest("alice@civicvote.edu", "Secure123")));
        verify(jwtUtil, never()).generateToken(any(), any(), any(), any());
    }
}
