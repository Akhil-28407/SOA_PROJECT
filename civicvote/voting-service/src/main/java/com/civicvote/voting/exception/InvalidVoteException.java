package com.civicvote.voting.exception;

/** 422 — candidate does not belong to the election, or the vote is otherwise invalid. */
public class InvalidVoteException extends BusinessRuleException {
    public InvalidVoteException(String message) {
        super(message);
    }
}
