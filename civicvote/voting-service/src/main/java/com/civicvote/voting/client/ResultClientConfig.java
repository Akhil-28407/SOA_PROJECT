package com.civicvote.voting.client;

import feign.RequestInterceptor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;

/**
 * Per-client Feign configuration (deliberately NOT annotated with @Configuration, so it applies
 * ONLY to ResultServiceClient). Adds the shared internal API key for service-to-service auth.
 */
public class ResultClientConfig {

    public static final String INTERNAL_KEY_HEADER = "X-Internal-Api-Key";

    @Bean
    public RequestInterceptor internalApiKeyInterceptor(@Value("${app.internal-api-key}") String apiKey) {
        return template -> template.header(INTERNAL_KEY_HEADER, apiKey);
    }
}
