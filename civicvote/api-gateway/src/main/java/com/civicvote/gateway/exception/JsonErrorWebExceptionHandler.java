package com.civicvote.gateway.exception;

import com.civicvote.gateway.filter.GatewayErrorWriter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.web.reactive.error.ErrorWebExceptionHandler;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.net.ConnectException;
import java.util.concurrent.TimeoutException;

/**
 * Converts gateway-level failures into JSON:
 *  - no healthy instance registered in Eureka -> 503
 *  - instance refused the connection          -> 503
 *  - downstream too slow                       -> 504
 *  - unknown route                             -> 404
 */
@Component
@Order(-2)
public class JsonErrorWebExceptionHandler implements ErrorWebExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(JsonErrorWebExceptionHandler.class);

    private final GatewayErrorWriter errorWriter;

    public JsonErrorWebExceptionHandler(GatewayErrorWriter errorWriter) {
        this.errorWriter = errorWriter;
    }

    @Override
    public Mono<Void> handle(ServerWebExchange exchange, Throwable ex) {
        if (exchange.getResponse().isCommitted()) {
            return Mono.error(ex);
        }

        HttpStatus status = HttpStatus.INTERNAL_SERVER_ERROR;
        String message = "Internal gateway error";

        if (ex instanceof ResponseStatusException rse) {
            status = HttpStatus.valueOf(rse.getStatusCode().value());
            if (status == HttpStatus.SERVICE_UNAVAILABLE) {
                message = "Target microservice is not available (no healthy instance registered in Eureka)";
            } else if (status == HttpStatus.NOT_FOUND) {
                message = "No route or resource found for " + exchange.getRequest().getURI().getPath();
            } else {
                message = rse.getReason() != null ? rse.getReason() : status.getReasonPhrase();
            }
        } else if (hasCause(ex, ConnectException.class)) {
            status = HttpStatus.SERVICE_UNAVAILABLE;
            message = "Target microservice is currently unreachable";
        } else if (hasCause(ex, TimeoutException.class)) {
            status = HttpStatus.GATEWAY_TIMEOUT;
            message = "Target microservice did not respond in time";
        }

        if (status.is5xxServerError()) {
            log.error("[GATEWAY-ERROR] {} {} -> {} : {}", exchange.getRequest().getMethod(),
                    exchange.getRequest().getURI().getPath(), status.value(), ex.toString());
        } else {   // client errors (e.g. a browser asking for /favicon.ico) are not server failures
            log.debug("[GATEWAY] {} {} -> {}", exchange.getRequest().getMethod(),
                    exchange.getRequest().getURI().getPath(), status.value());
        }
        return errorWriter.write(exchange, status, message);
    }

    private static boolean hasCause(Throwable ex, Class<? extends Throwable> type) {
        for (Throwable t = ex; t != null; t = t.getCause()) {
            if (type.isInstance(t)) {
                return true;
            }
        }
        return false;
    }
}
