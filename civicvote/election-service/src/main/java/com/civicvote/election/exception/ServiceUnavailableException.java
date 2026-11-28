package com.civicvote.election.exception;

import org.springframework.http.HttpStatus;

/** 503 Service Unavailable — a downstream microservice is down or its circuit breaker is open. */
public class ServiceUnavailableException extends ApiException {
    public ServiceUnavailableException(String message) {
        super(HttpStatus.SERVICE_UNAVAILABLE, message);
    }
}
