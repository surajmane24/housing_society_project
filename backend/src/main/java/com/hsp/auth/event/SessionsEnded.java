package com.hsp.auth.event;

import java.util.List;
import java.util.UUID;

/**
 * Published by {@code SessionService} in the transaction that ends sessions (logout, log out everywhere, and through
 * {@code AccessEnded} deactivation and number change). Listeners remove what belongs to those sessions, for example the phone
 * registrations of F-010 (AC-7.4, design 8.3). Ids only.
 */
public record SessionsEnded(List<UUID> sessionIds) {

    public SessionsEnded {
        sessionIds = List.copyOf(sessionIds);
    }
}
