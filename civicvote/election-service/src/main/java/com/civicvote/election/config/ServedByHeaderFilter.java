package com.civicvote.election.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * Adds "X-Served-By: <eureka instance id>" (e.g. VOTING-SERVICE:8093) to every response, so the
 * gateway's round-robin load balancing across several instances is visible to the client.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class ServedByHeaderFilter extends OncePerRequestFilter {

    private final String instanceId;

    public ServedByHeaderFilter(@Value("${eureka.instance.instance-id:${spring.application.name}}") String instanceId) {
        this.instanceId = instanceId;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        response.setHeader("X-Served-By", instanceId);
        chain.doFilter(request, response);
    }
}
