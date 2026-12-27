package com.hsp.auth.service;

import com.hsp.auth.config.HspAuthProperties;
import java.time.Duration;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;

/**
 * The renewal cookie of the web app (ADR-006): {@code HttpOnly; Secure; SameSite=Strict; Path=/api/v1/auth}, host-only
 * (no Domain). The token is never in a response body on web.
 */
@Component
public class RefreshCookie {

    public static final String NAME = "hsp_refresh";
    public static final String PATH = AuthCookie.PATH;

    private final HspAuthProperties props;

    public RefreshCookie(HspAuthProperties props) {
        this.props = props;
    }

    public ResponseCookie issue(String token, Duration maxAge) {
        return AuthCookie.of(NAME, token, maxAge, props.cookieSecure());
    }

    /** Tells the browser to forget the cookie. */
    public ResponseCookie clear() {
        return AuthCookie.of(NAME, "", Duration.ZERO, props.cookieSecure());
    }
}
