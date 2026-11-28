package com.civicvote.election.exception;

import org.springframework.http.HttpStatus;

/**
 * Base class for every business exception. Each subclass carries the HTTP status it maps to,
 * so the GlobalExceptionHandler needs only ONE handler for all domain errors.
 */
public class ApiException extends RuntimeException {

    private final HttpStatus status;

    public ApiException(HttpStatus status, String message) {
        super(message);
        this.status = status;
    }

    public HttpStatus getStatus() {
        return status;
    }
}
