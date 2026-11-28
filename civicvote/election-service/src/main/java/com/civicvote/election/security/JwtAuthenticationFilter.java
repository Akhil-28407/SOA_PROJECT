package com.civicvote.election.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;

/**
 * Validates the Bearer JWT on every request (defence in depth: the gateway validates it too, but
 * each service re-verifies the signature so it stays secure even if called directly on its port).
 *
 * VALID   -> AuthenticatedUser principal with authority ROLE_&lt;role&gt;
 * EXPIRED -> request stays anonymous; the verification is stored so the 401 says "TOKEN_EXPIRED"
 * INVALID -> request stays anonymous; the 401 says "TOKEN_INVALID"
 */
@Component
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    /** Request attribute holding the failed {@link JwtUtil.Verification} (read by RestSecurityHandlers). */
    public static final String VERIFICATION_ATTRIBUTE = "civicvote.jwt.verification";

    private final JwtUtil jwtUtil;

    public JwtAuthenticationFilter(JwtUtil jwtUtil) {
        this.jwtUtil = jwtUtil;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        String authHeader = request.getHeader("Authorization");

        if (authHeader != null && authHeader.startsWith("Bearer ")
                && SecurityContextHolder.getContext().getAuthentication() == null) {
            JwtUtil.Verification verification = jwtUtil.verify(authHeader.substring(7));
            if (verification.status() == JwtUtil.TokenStatus.VALID) {
                AuthenticatedUser user = verification.user();
                UsernamePasswordAuthenticationToken authentication = new UsernamePasswordAuthenticationToken(
                        user, null, List.of(new SimpleGrantedAuthority("ROLE_" + user.getRole().toUpperCase())));
                authentication.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
                SecurityContextHolder.getContext().setAuthentication(authentication);
            } else {
                request.setAttribute(VERIFICATION_ATTRIBUTE, verification);
            }
        }

        filterChain.doFilter(request, response);
    }
}
