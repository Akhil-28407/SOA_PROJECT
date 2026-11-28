package com.civicvote.result.config;

import com.civicvote.result.client.FeignErrorDecoder;
import feign.RequestInterceptor;
import feign.codec.ErrorDecoder;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/**
 * Global Feign configuration (Result Service):
 *  - propagates the caller's JWT and the gateway's X-Correlation-Id to downstream services
 *  - decodes downstream error responses into domain exceptions
 * Client-supplied identity headers (X-User-*) are intentionally NOT forwarded.
 */
@Configuration
public class FeignConfig {

    @Bean
    public RequestInterceptor forwardAuthAndCorrelationInterceptor() {
        return template -> {
            if (RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attributes) {
                HttpServletRequest request = attributes.getRequest();
                String authHeader = request.getHeader("Authorization");
                if (authHeader != null && !authHeader.isBlank()) {
                    template.header("Authorization", authHeader);
                }
                String correlationId = request.getHeader("X-Correlation-Id");
                if (correlationId != null && !correlationId.isBlank()) {
                    template.header("X-Correlation-Id", correlationId);
                }
            }
        };
    }

    @Bean
    public ErrorDecoder feignErrorDecoder() {
        return new FeignErrorDecoder();
    }
}
