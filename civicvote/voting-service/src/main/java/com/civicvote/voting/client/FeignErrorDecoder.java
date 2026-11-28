package com.civicvote.voting.client;

import com.civicvote.voting.exception.BusinessRuleException;
import com.civicvote.voting.exception.ResourceNotFoundException;
import com.civicvote.voting.exception.ServiceUnavailableException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import feign.Response;
import feign.codec.ErrorDecoder;

import java.io.InputStream;

/**
 * Translates HTTP errors returned by another microservice into this service's domain exceptions,
 * preserving the remote error message from the ApiResponse envelope:
 *   404           -> ResourceNotFoundException (404)
 *   400/409/422   -> BusinessRuleException     (422)
 *   401/403/5xx   -> ServiceUnavailableException (503) — counted by the circuit breaker
 */
public class FeignErrorDecoder implements ErrorDecoder {

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Override
    public Exception decode(String methodKey, Response response) {
        String remoteMessage = readMessage(response);
        int status = response.status();
        String service = response.request() != null ? response.request().url() : methodKey;

        if (status == 404) {
            return new ResourceNotFoundException(remoteMessage != null ? remoteMessage : "Resource not found");
        }
        if (status == 400 || status == 409 || status == 422) {
            return new BusinessRuleException(remoteMessage != null ? remoteMessage : "Request rejected by downstream service");
        }
        return new ServiceUnavailableException("Downstream call failed (HTTP " + status + ") for " + service);
    }

    private String readMessage(Response response) {
        if (response.body() == null) {
            return null;
        }
        try (InputStream body = response.body().asInputStream()) {
            JsonNode node = objectMapper.readTree(body);
            return node != null && node.hasNonNull("message") ? node.get("message").asText() : null;
        } catch (Exception e) {
            return null;
        }
    }
}
