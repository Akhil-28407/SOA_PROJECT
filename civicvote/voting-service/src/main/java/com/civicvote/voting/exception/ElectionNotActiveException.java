package com.civicvote.voting.exception;

/** 422 — votes are accepted only while the election is ACTIVE. */
public class ElectionNotActiveException extends BusinessRuleException {
    public ElectionNotActiveException(String message) {
        super(message);
    }
}
