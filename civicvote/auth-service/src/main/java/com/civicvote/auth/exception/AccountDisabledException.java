package com.civicvote.auth.exception;

import org.springframework.http.HttpStatus;

/** 403 — correct credentials, but an administrator has disabled the account. */
public class AccountDisabledException extends ApiException {
    public AccountDisabledException(String message) {
        super(HttpStatus.FORBIDDEN, message);
    }
}
