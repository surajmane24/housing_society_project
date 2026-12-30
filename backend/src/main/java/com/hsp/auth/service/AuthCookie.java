package com.hsp.auth.service;

import java.time.Duration;
import org.springframework.http.ResponseCookie;

/**
 * How every cookie of the login looks (ADR-006): {@code HttpOnly; Secure; SameSite=Strict; Path=/api/v1/auth}, host-only (no Domain), so no page
 * script can read it and it goes to the login calls only.
 */
final class AuthCookie {

    static final String PATH = "/api/v1/auth";

    private AuthCookie() {}

    static ResponseCookie of(String name, String value, Duration maxAge, boolean secure) {
        return ResponseCookie.from(name, value).httpOnly(true).secure(secure).sameSite("Strict").path(PATH)
                .maxAge(maxAge.isNegative() ? Duration.ZERO : maxAge).build();
    }
}
