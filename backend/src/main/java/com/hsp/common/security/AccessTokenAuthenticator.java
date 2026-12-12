package com.hsp.common.security;

import java.util.Optional;
import java.util.UUID;

/**
 * Turns the person and the session named in a valid access token into the user of this request, or says no.
 * Implemented in {@code auth}; the security chain in {@code common.security} only knows this interface.
 */
public interface AccessTokenAuthenticator {

    /** Empty when the session ended or expired, or the person may no longer log in (BR-9). */
    Optional<CurrentUser> authenticate(UUID personId, UUID sessionId);
}
