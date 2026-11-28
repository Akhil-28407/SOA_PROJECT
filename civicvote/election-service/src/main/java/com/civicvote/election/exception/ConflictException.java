package com.civicvote.election.exception;

import org.springframework.http.HttpStatus;

/** 409 Conflict — the request conflicts with the current state (duplicates, immutable state). */
public class ConflictException extends ApiException {
    public ConflictException(String message) {
        super(HttpStatus.CONFLICT, message);
    }
}
