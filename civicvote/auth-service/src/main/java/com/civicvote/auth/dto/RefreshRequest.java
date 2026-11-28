package com.civicvote.auth.dto;

import jakarta.validation.constraints.NotBlank;

/** Body of POST /auth/refresh. */
public class RefreshRequest {

    @NotBlank(message = "refreshToken is required")
    private String refreshToken;

    public RefreshRequest() {}

    public RefreshRequest(String refreshToken) { this.refreshToken = refreshToken; }

    public String getRefreshToken() { return refreshToken; }
    public void setRefreshToken(String refreshToken) { this.refreshToken = refreshToken; }
}
