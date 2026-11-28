package com.civicvote.gateway.filter;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.util.UUID;

/**
 * Assigns every request an X-Correlation-Id (or keeps the client's), forwards it to the downstream
 * service (which forwards it again via Feign) and returns it in the response — so one user action
 * can be traced across all microservice logs.
 */
@Component
public class LoggingFilter implements GlobalFilter, Ordered {

    public static final String CORRELATION_HEADER = "X-Correlation-Id";
    private static final Logger log = LoggerFactory.getLogger(LoggingFilter.class);

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        long startTime = System.currentTimeMillis();
        String path = exchange.getRequest().getURI().getPath();
        String method = exchange.getRequest().getMethod().name();

        String incoming = exchange.getRequest().getHeaders().getFirst(CORRELATION_HEADER);
        String correlationId = (incoming != null && incoming.matches("[A-Za-z0-9-]{8,64}"))
                ? incoming : UUID.randomUUID().toString();

        ServerHttpRequest request = exchange.getRequest().mutate()
                .headers(h -> h.set(CORRELATION_HEADER, correlationId))
                .build();
        exchange.getResponse().getHeaders().set(CORRELATION_HEADER, correlationId);

        log.info("[GATEWAY-REQUEST] [{}] {} {}", correlationId, method, path);

        return chain.filter(exchange.mutate().request(request).build()).then(Mono.fromRunnable(() -> {
            long duration = System.currentTimeMillis() - startTime;
            int statusCode = exchange.getResponse().getStatusCode() != null
                    ? exchange.getResponse().getStatusCode().value()
                    : 500;
            log.info("[GATEWAY-RESPONSE] [{}] {} {} -> {} in {} ms", correlationId, method, path, statusCode, duration);
        }));
    }

    @Override
    public int getOrder() {
        return Ordered.HIGHEST_PRECEDENCE;
    }
}
