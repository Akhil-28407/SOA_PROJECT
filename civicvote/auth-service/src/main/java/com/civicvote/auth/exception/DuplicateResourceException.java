package com.civicvote.auth.exception;

/** 409 — email or username already registered. */
public class DuplicateResourceException extends ConflictException {
    public DuplicateResourceException(String message) {
        super(message);
    }
}
