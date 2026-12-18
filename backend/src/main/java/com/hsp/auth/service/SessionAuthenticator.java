package com.hsp.auth.service;

import com.hsp.auth.store.SessionStore;
import com.hsp.common.security.AccessTokenAuthenticator;
import com.hsp.common.security.CurrentUser;
import com.hsp.people.store.AccessDirectory;
import java.time.Clock;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * Step 2 of the request path (design 5.2): the session by its id, then the access of the membership, both from the
 * database, for every request. Nothing is cached (ADR-006), so logout, deactivation and a role change apply with the
 * next request (BR-9).
 */
@Component
public class SessionAuthenticator implements AccessTokenAuthenticator {

    private final SessionStore sessions;
    private final AccessDirectory directory;
    private final Clock clock;
    private final SessionService sessionService;

    public SessionAuthenticator(SessionStore sessions, AccessDirectory directory, Clock clock, SessionService sessionService) {
        this.sessions = sessions;
        this.directory = directory;
        this.clock = clock;
        this.sessionService = sessionService;
    }

    @Override
    public Optional<CurrentUser> authenticate(UUID personId, UUID sessionId) {
        var now = clock.instant();
        return sessions.findActive(sessionId, now)
                .filter(s -> s.personId().equals(personId))
                .filter(sessionService::sessionSealHolds) // B-032: a row changed or written by SQL is a 401
                .flatMap(s -> directory.loadAccess(s.memberId(), now)
                        .filter(a -> a.personId().equals(personId) && a.societyId().equals(s.societyId()))
                        .map(a -> new CurrentUser(a.personId(), a.memberId(), a.societyId(), s.id(), a.permissions())));
    }
}
