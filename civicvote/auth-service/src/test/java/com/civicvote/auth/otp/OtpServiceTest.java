package com.civicvote.auth.otp;

import com.civicvote.auth.dto.AuthResponse;
import com.civicvote.auth.dto.OtpRequestResponse;
import com.civicvote.auth.entity.OtpChallenge;
import com.civicvote.auth.entity.Role;
import com.civicvote.auth.entity.User;
import com.civicvote.auth.exception.ApiException;
import com.civicvote.auth.exception.InvalidCredentialsException;
import com.civicvote.auth.repository.OtpChallengeRepository;
import com.civicvote.auth.repository.UserRepository;
import com.civicvote.auth.service.AuthService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.LocalDateTime;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("OTP Service — passwordless sign-in rules")
class OtpServiceTest {

    @Mock private UserRepository users;
    @Mock private OtpChallengeRepository challenges;
    @Mock private PasswordEncoder encoder;
    @Mock private OtpSender sender;
    @Mock private AuthService authService;

    private OtpService service;
    private User alice;

    @BeforeEach
    void setUp() {
        service = new OtpService(users, challenges, encoder, sender, authService, 6, 300, 5, 30, true);
        alice = new User("alice", "alice@x.edu", "$h", Role.VOTER);
        alice.setId(7L);
    }

    private OtpChallenge challenge(int attempts, LocalDateTime expires) {
        OtpChallenge c = new OtpChallenge(alice, "$otp", expires);
        c.setAttempts(attempts);
        c.setCreatedAt(LocalDateTime.now().minusMinutes(1));
        return c;
    }

    @Test
    @DisplayName("Request: generates a 6-digit code, stores only its hash, invalidates older codes, sends it")
    void requestGeneratesAndSends() {
        when(users.findByEmailIgnoreCase("alice@x.edu")).thenReturn(Optional.of(alice));
        when(encoder.encode(anyString())).thenReturn("$hashed");
        when(sender.send(eq(alice), anyString(), eq(300L))).thenReturn("dev");

        OtpRequestResponse r = service.requestCode("alice@x.edu");

        ArgumentCaptor<OtpChallenge> saved = ArgumentCaptor.forClass(OtpChallenge.class);
        verify(challenges).save(saved.capture());
        verify(challenges).invalidateActive(eq(7L), any());
        assertThat(saved.getValue().getCodeHash()).isEqualTo("$hashed");
        assertThat(r.devCode()).matches("\\d{6}");
        assertThat(saved.getValue().getExpiresAt()).isAfter(LocalDateTime.now().plusSeconds(290));
    }

    @Test
    @DisplayName("Request for an unknown e-mail returns the same answer and sends nothing (no enumeration)")
    void unknownEmail() {
        when(users.findByEmailIgnoreCase(anyString())).thenReturn(Optional.empty());
        OtpRequestResponse r = service.requestCode("ghost@x.edu");
        assertThat(r.devCode()).isNull();
        assertThat(r.expiresInSeconds()).isEqualTo(300);
        verifyNoInteractions(sender, challenges);
    }

    @Test
    @DisplayName("Resend within the 30 s cooldown -> 429")
    void cooldown() {
        when(users.findByEmailIgnoreCase(anyString())).thenReturn(Optional.of(alice));
        OtpChallenge recent = challenge(0, LocalDateTime.now().plusMinutes(5));
        recent.setCreatedAt(LocalDateTime.now().minusSeconds(5));
        when(challenges.findTopByUserIdOrderByCreatedAtDesc(7L)).thenReturn(Optional.of(recent));

        assertThatThrownBy(() -> service.requestCode("alice@x.edu"))
                .isInstanceOf(ApiException.class)
                .satisfies(e -> assertThat(((ApiException) e).getStatus().value()).isEqualTo(429));
        verify(challenges, never()).save(any());
    }

    @Test
    @DisplayName("Verify: correct code is consumed (single use) and the normal token pair is issued")
    void verifySuccess() {
        OtpChallenge c = challenge(0, LocalDateTime.now().plusMinutes(4));
        when(users.findByEmailIgnoreCase("alice@x.edu")).thenReturn(Optional.of(alice));
        when(challenges.findTopByUserIdAndConsumedAtIsNullOrderByCreatedAtDesc(7L)).thenReturn(Optional.of(c));
        when(encoder.matches("123456", "$otp")).thenReturn(true);
        when(authService.issueTokens(alice)).thenReturn(new AuthResponse("jwt", "alice", "VOTER", 7L));

        AuthResponse r = service.verifyCode("alice@x.edu", "123456");

        assertThat(r.getToken()).isEqualTo("jwt");
        assertThat(c.isConsumed()).isTrue();
        verify(users).updateLastLogin(eq(7L), any());
    }

    @Test
    @DisplayName("Verify: wrong code increments attempts and reports how many are left")
    void wrongCode() {
        OtpChallenge c = challenge(1, LocalDateTime.now().plusMinutes(4));
        when(users.findByEmailIgnoreCase(anyString())).thenReturn(Optional.of(alice));
        when(challenges.findTopByUserIdAndConsumedAtIsNullOrderByCreatedAtDesc(7L)).thenReturn(Optional.of(c));
        when(encoder.matches(anyString(), anyString())).thenReturn(false);

        assertThatThrownBy(() -> service.verifyCode("alice@x.edu", "000000"))
                .isInstanceOf(InvalidCredentialsException.class).hasMessageContaining("3 attempts left");
        assertThat(c.getAttempts()).isEqualTo(2);
        verifyNoInteractions(authService);
    }

    @Test
    @DisplayName("Verify: after 5 wrong attempts the code is locked (429) even if the next guess is right")
    void lockedAfterMaxAttempts() {
        OtpChallenge c = challenge(5, LocalDateTime.now().plusMinutes(4));
        when(users.findByEmailIgnoreCase(anyString())).thenReturn(Optional.of(alice));
        when(challenges.findTopByUserIdAndConsumedAtIsNullOrderByCreatedAtDesc(7L)).thenReturn(Optional.of(c));

        assertThatThrownBy(() -> service.verifyCode("alice@x.edu", "123456"))
                .isInstanceOf(ApiException.class).hasMessageContaining("Too many wrong attempts");
        verify(encoder, never()).matches(anyString(), anyString());
    }

    @Test
    @DisplayName("Verify: expired code -> 401 and the challenge is closed")
    void expired() {
        OtpChallenge c = challenge(0, LocalDateTime.now().minusSeconds(1));
        when(users.findByEmailIgnoreCase(anyString())).thenReturn(Optional.of(alice));
        when(challenges.findTopByUserIdAndConsumedAtIsNullOrderByCreatedAtDesc(7L)).thenReturn(Optional.of(c));

        assertThatThrownBy(() -> service.verifyCode("alice@x.edu", "123456"))
                .isInstanceOf(InvalidCredentialsException.class).hasMessageContaining("expired");
        assertThat(c.isConsumed()).isTrue();
    }
}
