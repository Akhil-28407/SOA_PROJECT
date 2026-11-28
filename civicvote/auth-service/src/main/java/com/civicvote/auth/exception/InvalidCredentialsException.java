package com.civicvote.auth.exception;

import org.springframework.http.HttpStatus;

/** 401 — wrong email/password or invalid token. Message is deliberately generic (no user enumeration). */
public class InvalidCredentialsException extends ApiException {
    public InvalidCredentialsException(String message) {
        super(HttpStatus.UNAUTHORIZED, message);
    }
}
