package com.civicvote.auth.otp;

import com.civicvote.auth.entity.User;

/** Delivers a one-time code to a user. Strategy pattern: e-mail in production, log in development. */
public interface OtpSender {

    /** @return a short label of the channel used, e.g. "email" or "dev-log" */
    String send(User user, String code, long ttlSeconds);
}
