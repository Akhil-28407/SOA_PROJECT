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
 *  3. Let PUBLIC endpoints through (login/register/token introspection).
 *  4. Everything else needs a valid JWT (signature + expiry + issuer), else 401.
 *  5. Forward trusted user context (X-User-Id / Name / Role) taken from the VERIFIED token.
 * Each microservice re-validates the JWT itself (defence in depth).
 */
@Component
public class JwtAuthenticationFilter implements GlobalFilter, Ordered {

    private static final Set<String> PUBLIC_PATHS = Set.of(
            "/auth/login", "/auth/register", "/auth/validate",
            "/api/auth/login", "/api/auth/register", "/api/auth/validate");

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

        // 4. JWT required
        String authHeader = sanitized.getHeaders().getFirst(HttpHeaders.AUTHORIZATION);
        if (authHeader == null || !authHeader.startsWith("Bearer ")) {
            return errorWriter.write(exchange, HttpStatus.UNAUTHORIZED,
                    "Missing or malformed Authorization header (expected 'Bearer <JWT>')");
        }
        String token = authHeader.substring(7);
        if (!jwtUtil.isTokenValid(token)) {
            return errorWriter.write(exchange, HttpStatus.UNAUTHORIZED, "Invalid or expired JWT token");
        }

        // 5. forward trusted identity derived from the verified token
        Long userId = jwtUtil.extractUserId(token);
        String username = jwtUtil.extractUsername(token);
        String role = jwtUtil.extractRole(token);
        ServerHttpRequest withIdentity = sanitized.mutate()
                .header("X-User-Id", userId != null ? String.valueOf(userId) : "")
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
