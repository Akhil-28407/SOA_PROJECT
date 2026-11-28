package com.civicvote.voting.exception;

/** 409 — one-voter-one-vote rule: the user already voted in this election. */
public class UserAlreadyVotedException extends ConflictException {
    public UserAlreadyVotedException(String message) {
        super(message);
    }
}
