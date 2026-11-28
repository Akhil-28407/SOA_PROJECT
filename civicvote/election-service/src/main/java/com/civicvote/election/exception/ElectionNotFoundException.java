package com.civicvote.election.exception;

/** 404 — no election with the given id. */
public class ElectionNotFoundException extends ResourceNotFoundException {
    public ElectionNotFoundException(String message) {
        super(message);
    }
}
