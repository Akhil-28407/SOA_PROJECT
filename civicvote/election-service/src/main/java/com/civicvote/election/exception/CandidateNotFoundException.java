package com.civicvote.election.exception;

/** 404 — no candidate with the given id in this election. */
public class CandidateNotFoundException extends ResourceNotFoundException {
    public CandidateNotFoundException(String message) {
        super(message);
    }
}
