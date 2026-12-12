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
    public static final String PATH = "/api/v1/auth";

    private final HspAuthProperties props;

    public RefreshCookie(HspAuthProperties props) {
        this.props = props;
    }

    public ResponseCookie issue(String token, Duration maxAge) {
        return base(token).maxAge(maxAge.isNegative() ? Duration.ZERO : maxAge).build();
    }

    /** Tells the browser to forget the cookie. */
    public ResponseCookie clear() {
        return base("").maxAge(Duration.ZERO).build();
    }

    private ResponseCookie.ResponseCookieBuilder base(String value) {
        return ResponseCookie.from(NAME, value).httpOnly(true).secure(props.cookieSecure()).sameSite("Strict").path(PATH);
    }
}
