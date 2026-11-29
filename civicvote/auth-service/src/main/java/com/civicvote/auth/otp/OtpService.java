package com.civicvote.auth.otp;

import com.civicvote.auth.dto.AuthResponse;
import com.civicvote.auth.dto.OtpRequestResponse;
import com.civicvote.auth.entity.OtpChallenge;
import com.civicvote.auth.entity.User;
import com.civicvote.auth.exception.AccountDisabledException;
import com.civicvote.auth.exception.ApiException;
import com.civicvote.auth.exception.InvalidCredentialsException;
import com.civicvote.auth.repository.OtpChallengeRepository;
import com.civicvote.auth.repository.UserRepository;
import com.civicvote.auth.service.AuthService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Optional;

/**
 * Passwordless sign-in with a one-time code (new feature, Review 3).
 *
 * Security properties:
 *  - codes come from SecureRandom and only their BCrypt hash is stored
 *  - valid for app.otp.ttl-seconds (5 min), single use, newer code invalidates older ones
 *  - at most app.otp.max-attempts (5) wrong guesses, then the code is locked
 *  - resend cooldown (30 s) and a cap of 5 codes per 15 minutes per account
 *  - identical response for unknown e-mails (no account enumeration)
 * A successful verification issues the SAME access + refresh token pair as password login,
 * so the gateway and every microservice accept the session without any change.
 */
@Service
public class OtpService {

    private static final int MAX_CODES_PER_WINDOW = 5;
    private static final Duration WINDOW = Duration.ofMinutes(15);

    private final UserRepository users;
    private final OtpChallengeRepository challenges;
    private final PasswordEncoder encoder;
    private final OtpSender sender;
    private final AuthService authService;
    private final SecureRandom random = new SecureRandom();
    private final int length;
    private final long ttlSeconds;
    private final int maxAttempts;
    private final long cooldownSeconds;
    private final boolean exposeInResponse;

    public OtpService(UserRepository users, OtpChallengeRepository challenges, PasswordEncoder encoder,
                      OtpSender sender, AuthService authService,
                      @Value("${app.otp.length:6}") int length,
                      @Value("${app.otp.ttl-seconds:300}") long ttlSeconds,
                      @Value("${app.otp.max-attempts:5}") int maxAttempts,
                      @Value("${app.otp.resend-cooldown-seconds:30}") long cooldownSeconds,
                      @Value("${app.otp.expose-in-response:false}") boolean exposeInResponse) {
        this.users = users;
        this.challenges = challenges;
        this.encoder = encoder;
        this.sender = sender;
        this.authService = authService;
        this.length = length;
        this.ttlSeconds = ttlSeconds;
        this.maxAttempts = maxAttempts;
        this.cooldownSeconds = cooldownSeconds;
        this.exposeInResponse = exposeInResponse;
    }

    @Transactional
    public OtpRequestResponse requestCode(String email) {
        Optional<User> found = users.findByEmailIgnoreCase(email.trim());
        if (found.isEmpty() || !found.get().isEnabled()) {
            // same shape as a real answer — callers cannot tell whether the account exists
            return new OtpRequestResponse("email", ttlSeconds, cooldownSeconds, null);
        }
        User user = found.get();
        LocalDateTime now = LocalDateTime.now();

        challenges.findTopByUserIdOrderByCreatedAtDesc(user.getId()).ifPresent(last -> {
            long elapsed = Duration.between(last.getCreatedAt(), now).getSeconds();
            if (elapsed < cooldownSeconds) {
                throw new ApiException(HttpStatus.TOO_MANY_REQUESTS,
                        "Please wait " + (cooldownSeconds - elapsed) + " s before requesting a new code");
            }
        });
        if (challenges.countByUserIdAndCreatedAtAfter(user.getId(), now.minus(WINDOW)) >= MAX_CODES_PER_WINDOW) {
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "Too many codes requested. Try again in 15 minutes");
        }

        challenges.invalidateActive(user.getId(), now);
        String code = generateCode();
        OtpChallenge challenge = new OtpChallenge(user, encoder.encode(code), now.plusSeconds(ttlSeconds));
        challenge.setCreatedAt(now);
        challenges.save(challenge);

        String channel = sender.send(user, code, ttlSeconds);
        return new OtpRequestResponse(channel, ttlSeconds, cooldownSeconds, exposeInResponse ? code : null);
    }

    /**
     * Wrong guesses must be COUNTED even though we answer with an error, so this transaction does
     * not roll back on ApiException (otherwise attempts++ would be undone and brute force unlimited).
     */
    @Transactional(noRollbackFor = ApiException.class)
    public AuthResponse verifyCode(String email, String code) {
        User user = users.findByEmailIgnoreCase(email.trim())
                .orElseThrow(() -> new InvalidCredentialsException("Invalid or expired code"));
        OtpChallenge challenge = challenges.findTopByUserIdAndConsumedAtIsNullOrderByCreatedAtDesc(user.getId())
                .orElseThrow(() -> new InvalidCredentialsException("Invalid or expired code — request a new one"));
        LocalDateTime now = LocalDateTime.now();

        if (challenge.isExpired(now)) {
            challenge.setConsumedAt(now);
            throw new InvalidCredentialsException("Code expired — request a new one");
        }
        if (challenge.getAttempts() >= maxAttempts) {
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "Too many wrong attempts — request a new code");
        }
        if (!encoder.matches(code, challenge.getCodeHash())) {
            challenge.setAttempts(challenge.getAttempts() + 1);
            int left = maxAttempts - challenge.getAttempts();
            throw left > 0
                    ? new InvalidCredentialsException("Incorrect code — " + left + " attempt" + (left == 1 ? "" : "s") + " left")
                    : new ApiException(HttpStatus.TOO_MANY_REQUESTS, "Too many wrong attempts — request a new code");
        }
        if (!user.isEnabled()) {
            throw new AccountDisabledException("Account is disabled. Contact an administrator.");
        }

        challenge.setConsumedAt(now);                       // single use
        users.updateLastLogin(user.getId(), now);
        return authService.issueTokens(user);
    }

    private String generateCode() {
        StringBuilder sb = new StringBuilder(length);
        for (int i = 0; i < length; i++) {
            sb.append(random.nextInt(10));
        }
        return sb.toString();
    }
}
