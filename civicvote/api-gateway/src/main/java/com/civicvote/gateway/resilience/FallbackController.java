package com.civicvote.gateway.resilience;

import org.springframework.cloud.gateway.support.ServerWebExchangeUtils;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ServerWebExchange;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Target of every route's circuit breaker (fallbackUri: forward:/fallback/{service}).
 * Returns a clean JSON 503 instead of a timeout or connection-refused error page.
 */
@RestController
public class FallbackController {

    @RequestMapping("/fallback/{service}")
    public ResponseEntity<Map<String, Object>> fallback(@PathVariable String service, ServerWebExchange exchange) {
        Throwable cause = exchange.getAttribute(ServerWebExchangeUtils.CIRCUITBREAKER_EXECUTION_EXCEPTION_ATTR);
        String reason = cause == null ? "unavailable"
                : cause.getClass().getSimpleName().contains("CallNotPermitted") ? "circuit breaker OPEN"
                : cause.getClass().getSimpleName().contains("Timeout") ? "timed out" : "unreachable";

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("success", false);
        body.put("status", 503);
        body.put("code", "SERVICE_UNAVAILABLE");
        body.put("message", service.toUpperCase() + " is temporarily unavailable (" + reason
                + "). The gateway circuit breaker answered instead — please retry shortly.");
        body.put("path", exchange.getRequest().getURI().getPath());
        body.put("timestamp", Instant.now().toString());
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(body);
    }
}
