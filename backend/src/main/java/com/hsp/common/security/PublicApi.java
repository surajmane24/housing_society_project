package com.hsp.common.security;

import java.util.List;

/**
 * The API paths that need no login (BR-14), besides health. All are POST. Every one of them has a method with
 * {@link PublicEndpoint}; a test compares both lists, so a path cannot be opened by only one of the two.
 */
public final class PublicApi {

    public static final String OTP = "/api/v1/auth/otp";
    public static final String LOGIN = "/api/v1/auth/login";
    public static final String REFRESH = "/api/v1/auth/refresh";
    public static final List<String> POST_PATHS = List.of(OTP, LOGIN, REFRESH);

    private PublicApi() {}
}
