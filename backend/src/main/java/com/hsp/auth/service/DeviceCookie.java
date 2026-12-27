package com.hsp.auth.service;

import com.hsp.auth.config.HspAuthProperties;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;

/** The mark of a known device in the web app ({@link KnownDevices}). It stays after a log-out: it says "used here", not "logged in" (N-9). */
@Component
public class DeviceCookie {

    public static final String NAME = "hsp_device";

    private final HspAuthProperties props;

    public DeviceCookie(HspAuthProperties props) {
        this.props = props;
    }

    public ResponseCookie issue(String mark) {
        return AuthCookie.of(NAME, mark, props.deviceTtl(), props.cookieSecure());
    }
}
