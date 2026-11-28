package com.civicvote.election.exception;

import org.springframework.http.HttpStatus;

/** 422 Unprocessable Entity — syntactically valid request that violates a business rule. */
public class BusinessRuleException extends ApiException {
    public BusinessRuleException(String message) {
        super(HttpStatus.UNPROCESSABLE_ENTITY, message);
    }
}
