package com.hsp.auth.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.util.UUID;

/**
 * The answer of login and renewal. {@code refreshToken} is there only for MOBILE; on web the renewal token travels in
 * a cookie that scripts cannot read and never in a body (AC-2.8).
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record TokenResponse(String accessToken, long expiresInSeconds, UUID personId, String refreshToken) {

    @Override
    public String toString() {
        return "TokenResponse[personId=" + personId + "]";
    }
}
