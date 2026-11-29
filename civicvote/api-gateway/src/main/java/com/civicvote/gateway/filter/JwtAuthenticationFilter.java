package com.civicvote.gateway.filter;

import com.civicvote.gateway.security.JwtUtil;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.util.List;
import java.util.Set;

/**
 * Edge security for every routed request:
 *  1. STRIP identity headers a client might forge (X-User-*, X-Internal-Api-Key).
 *  2. BLOCK internal-only endpoints from the outside world (403).
 *  3. Let PUBLIC endpoints through (login/register/refresh/token introspection).
 *  4. Everything else needs a valid ACCESS JWT (signature + expiry + issuer + typ), else 401 with
 *     code TOKEN_MISSING / TOKEN_EXPIRED / TOKEN_INVALID and a WWW-Authenticate header.
 *  5. Forward trusted user context (X-User-Id / Name / Role) taken from the VERIFIED token.
 * Each microservice re-validates the JWT itself (defence in depth).
 */
@Component
public class JwtAuthenticationFilter implements GlobalFilter, Ordered {

    private static final Set<String> PUBLIC_PATHS = Set.of(
            "/auth/login", "/auth/register", "/auth/refresh", "/auth/validate", "/auth/otp/request", "/auth/otp/verify",
            "/api/auth/login", "/api/auth/register", "/api/auth/refresh", "/api/auth/validate",
            "/api/auth/otp/request", "/api/auth/otp/verify");

    /** Service-to-service endpoints that must never be reachable through the gateway. */
    private static final List<String> INTERNAL_PATHS = List.of("/results/vote", "/api/results/vote");

    private static final List<String> SPOOFABLE_HEADERS = List.of(
            "X-User-Id", "X-User-Name", "X-User-Role", "X-Internal-Api-Key");

    private final JwtUtil jwtUtil;
    private final GatewayErrorWriter errorWriter;

    public JwtAuthenticationFilter(JwtUtil jwtUtil, GatewayErrorWriter errorWriter) {
        this.jwtUtil = jwtUtil;
        this.errorWriter = errorWriter;
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        String path = exchange.getRequest().getURI().getPath();

        // 1. never trust identity headers coming from the client
        ServerHttpRequest sanitized = exchange.getRequest().mutate()
                .headers(headers -> SPOOFABLE_HEADERS.forEach(headers::remove))
                .build();
        ServerWebExchange sanitizedExchange = exchange.mutate().request(sanitized).build();

        // 2. internal endpoints
        if (INTERNAL_PATHS.stream().anyMatch(path::startsWith)) {
            return errorWriter.write(exchange, HttpStatus.FORBIDDEN,
                    "This endpoint is internal to the platform and cannot be called through the API Gateway");
        }

        // 3. public endpoints and CORS pre-flight
        if (PUBLIC_PATHS.contains(path) || HttpMethod.OPTIONS.equals(sanitized.getMethod())) {
            return chain.filter(sanitizedExchange);
        }

        // 4. JWT required: missing / expired / invalid are reported separately (RFC 6750 WWW-Authenticate)
        String authHeader = sanitized.getHeaders().getFirst(HttpHeaders.AUTHORIZATION);
        if (authHeader == null || !authHeader.startsWith("Bearer ")) {
            exchange.getResponse().getHeaders().set(HttpHeaders.WWW_AUTHENTICATE, "Bearer realm=\"civicvote\"");
            return errorWriter.write(exchange, HttpStatus.UNAUTHORIZED, "TOKEN_MISSING",
                    "Missing or malformed Authorization header (expected 'Bearer <JWT>')");
        }
        String token = authHeader.substring(7);
        JwtUtil.Verification verification = jwtUtil.verify(token);
        if (verification.status() == JwtUtil.TokenStatus.EXPIRED) {
            exchange.getResponse().getHeaders().set(HttpHeaders.WWW_AUTHENTICATE,
                    "Bearer realm=\"civicvote\", error=\"invalid_token\", error_description=\"The access token expired\"");
            return errorWriter.write(exchange, HttpStatus.UNAUTHORIZED, "TOKEN_EXPIRED",
                    "Access token expired at " + verification.expiredAt() + ". Obtain a new one with POST /auth/refresh");
        }
        if (verification.status() != JwtUtil.TokenStatus.VALID) {
            exchange.getResponse().getHeaders().set(HttpHeaders.WWW_AUTHENTICATE,
                    "Bearer realm=\"civicvote\", error=\"invalid_token\", error_description=\"The access token is invalid\"");
            return errorWriter.write(exchange, HttpStatus.UNAUTHORIZED, "TOKEN_INVALID",
                    "Invalid access token (bad signature, wrong issuer, malformed, or not an access token)");
        }

        // 5. forward trusted identity derived from the verified token
        Object userIdClaim = verification.claims().get("userId");
        String username = verification.claims().get("username", String.class);
        String role = verification.claims().get("role", String.class);
        ServerHttpRequest withIdentity = sanitized.mutate()
                .header("X-User-Id", userIdClaim instanceof Number n ? String.valueOf(n.longValue()) : "")
                .header("X-User-Name", username != null ? username : "")
                .header("X-User-Role", role != null ? role : "")
                .build();
        return chain.filter(sanitizedExchange.mutate().request(withIdentity).build());
    }

    @Override
    public int getOrder() {
        return -10; // after LoggingFilter (correlation id), before routing
    }
}
