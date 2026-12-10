package com.hsp.auth.service;

import com.hsp.auth.config.HspAuthProperties;
import com.hsp.auth.dto.ClientType;
import com.hsp.auth.store.SessionStore;
import com.hsp.people.store.AccessDirectory.Access;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.util.Base64;
import java.util.UUID;
import org.springframework.stereotype.Service;

/** Sessions and renewal tokens (ADR-006). The methods take part in the caller's transaction. */
@Service
public class SessionService {

    /** What a login or a renewal hands to the client. {@code refreshToken} is the clear token: show it once, never store it. */
    public record IssuedSession(UUID sessionId, UUID personId, String accessToken, long expiresInSeconds,
            String refreshToken, ClientType client, java.time.Duration refreshLifetime) {

        @Override
        public String toString() {
            return "IssuedSession[sessionId=" + sessionId + "]";
        }
    }

    private static final SecureRandom RANDOM = new SecureRandom();

    private final SessionStore sessions;
    private final AccessTokenService tokens;
    private final HspAuthProperties props;
    private final Clock clock;

    public SessionService(SessionStore sessions, AccessTokenService tokens, HspAuthProperties props, Clock clock) {
        this.sessions = sessions;
        this.tokens = tokens;
        this.props = props;
        this.clock = clock;
    }

    /** New session for a person who has just proved the code, with the first renewal token. */
    public IssuedSession create(Access access, ClientType client) {
        Instant now = clock.instant();
        UUID sessionId = UUID.randomUUID();
        sessions.insert(sessionId, access.personId(), access.memberId(), access.societyId(), client.name(), now,
                now.plus(props.sessionMax()));
        String refresh = newRefreshToken(sessionId, now);
        return new IssuedSession(sessionId, access.personId(), tokens.issue(access.personId(), sessionId),
                tokens.expiresInSeconds(), refresh, client, refreshLifetime(client, now, now));
    }

    /** A new random renewal token (256 bits); only its SHA-256 is stored. */
    String newRefreshToken(UUID sessionId, Instant now) {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        sessions.insertToken(UUID.randomUUID(), sessionId, HmacHasher.sha256(token), now);
        return token;
    }

    /** How long the client may keep the token: the shorter of the idle limit and the 90-day limit (BR-8). */
    java.time.Duration refreshLifetime(ClientType client, Instant lastUsed, Instant created) {
        java.time.Duration idle = client == ClientType.WEB ? props.idleWeb() : props.idleMobile();
        Instant byIdle = lastUsed.plus(idle);
        Instant byMax = created.plus(props.sessionMax());
        Instant end = byIdle.isBefore(byMax) ? byIdle : byMax;
        return java.time.Duration.between(lastUsed, end);
    }
}
