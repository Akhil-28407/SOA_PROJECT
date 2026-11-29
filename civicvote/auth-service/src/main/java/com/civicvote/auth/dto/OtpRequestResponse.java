package com.civicvote.auth.dto;

import com.fasterxml.jackson.annotation.JsonInclude;

/**
 * Answer to an OTP request. Identical whether or not the e-mail exists (no account enumeration).
 * {@code devCode} is present ONLY when app.otp.expose-in-response=true (local demo without SMTP).
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record OtpRequestResponse(String delivery, long expiresInSeconds, long resendAfterSeconds, String devCode) {}
