package com.hsp.auth.service;

import com.hsp.auth.config.HspAuthProperties;
import com.hsp.auth.dto.ClientType;
import com.hsp.auth.event.SessionsEnded;
import com.hsp.auth.store.SessionStore;
import com.hsp.common.audit.AuditAction;
import com.hsp.common.audit.AuditLog;
import com.hsp.people.store.AccessDirectory;
import java.util.Map;
import org.springframework.transaction.support.TransactionTemplate;
import com.hsp.people.store.AccessDirectory.Access;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import org.springframework.context.ApplicationEventPublisher;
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

    /** SEC-23: at most this many {@code SESSION_RENEWED_AGAIN} rows per session and hour (a fixed rule, not a setting). */
    static final int REUSE_AUDIT_ROWS_PER_WINDOW = 20;
    static final java.time.Duration REUSE_AUDIT_WINDOW = java.time.Duration.ofHours(1);

    private final HmacHasher hasher;
    private final SessionStore sessions;
    private final AccessTokenService tokens;
    private final HspAuthProperties props;
    private final Clock clock;
    private final AccessDirectory directory;
    private final AuditLog audit;
    private final TransactionTemplate tx;
    private final ApplicationEventPublisher events;
    private final RenewedAgainAudit renewedAgain;

    public SessionService(HmacHasher hasher, SessionStore sessions, AccessTokenService tokens, HspAuthProperties props, Clock clock,
            AccessDirectory directory, AuditLog audit, TransactionTemplate tx, ApplicationEventPublisher events, RenewedAgainAudit renewedAgain) {
        this.hasher = hasher;
        this.sessions = sessions;
        this.tokens = tokens;
        this.props = props;
        this.clock = clock;
        this.directory = directory;
        this.audit = audit;
        this.tx = tx;
        this.events = events;
        this.renewedAgain = renewedAgain;
    }

    /** New session for a person who has just proved the code, with the first renewal token. */
    public IssuedSession create(Access access, ClientType client) {
        // trap 3: PostgreSQL keeps microseconds; the stored time and the sealed time must be the same value
        Instant now = clock.instant().truncatedTo(ChronoUnit.MICROS);
        UUID sessionId = UUID.randomUUID();
        Instant expiresAt = now.plus(props.sessionMax());
        sessions.insert(sessionId, access.personId(), access.memberId(), access.societyId(), client.name(), now, expiresAt,
                sessionSeal(sessionId, access.personId(), access.memberId(), access.societyId(), client.name(), expiresAt, now));
        String refresh = newRefreshToken(sessionId, now);
        return new IssuedSession(sessionId, access.personId(), tokens.issue(access.personId(), sessionId),
                tokens.expiresInSeconds(), refresh, client, refreshLifetime(client, now, now));
    }

    /** The answer to a renewal. {@link Refused} covers every reason, so the client cannot tell them apart. */
    public sealed interface RenewalOutcome {
        record Renewed(IssuedSession session) implements RenewalOutcome {}

        record Refused() implements RenewalOutcome {}

        /** One token was used too often inside the window: nothing is issued, the session lives (design 14.4). */
        record TooManyUses(long retryAfterSeconds) implements RenewalOutcome {}
    }

    /**
     * Exchanges a renewal token for a new one (design 5.4). The session row is locked first, so two tabs renewing at the
     * same moment take turns. A token that was used up to the reuse window ago gets another new token (two tabs, or a lost
     * answer); a token used earlier ends the session. Nothing is thrown inside the transaction: ending the session must
     * stay committed (trap 1).
     *
     * @param client the client type of the way the token came in: a cookie renews only WEB sessions, a body token only MOBILE
     */
    public RenewalOutcome renew(String rawToken, ClientType client) {
        AtomicReference<RenewedAgainAudit.Use> usedAgain = new AtomicReference<>();
        RenewalOutcome outcome = tx.execute(status -> renewInTransaction(rawToken, client, usedAgain));
        if (usedAgain.get() != null) {
            renewedAgain.record(usedAgain.get());
        }
        return outcome == null ? new RenewalOutcome.Refused() : outcome;
    }

    private RenewalOutcome renewInTransaction(String rawToken, ClientType client, AtomicReference<RenewedAgainAudit.Use> usedAgain) {
        Instant now = clock.instant().truncatedTo(ChronoUnit.MICROS);
        var found = sessions.findToken(hasher.hash(rawToken));
        if (found.isEmpty()) {
            return new RenewalOutcome.Refused();
        }
        var session = sessions.findForUpdate(found.get().sessionId());
        // read the token again: another request may have used it while we waited for the lock
        var token = sessions.findToken(hasher.hash(rawToken));
        if (session.isEmpty() || token.isEmpty() || session.get().endedAt() != null
                || !session.get().client().equals(client.name())) {
            return new RenewalOutcome.Refused();
        }
        var s = session.get();
        // SEC-2: the rows must be the ones this service wrote. A row forged or changed in the database has no valid seal.
        if (!sealsHold(s, token.get())) {
            sessions.end(s.id(), "TAMPERED", now);
            return new RenewalOutcome.Refused();
        }
        java.time.Duration idle = client == ClientType.WEB ? props.idleWeb() : props.idleMobile();
        if (!now.isBefore(s.expiresAt())) {
            sessions.end(s.id(), "EXPIRED", now);
            return new RenewalOutcome.Refused();
        }
        if (!now.isBefore(s.lastUsedAt().plus(idle))) {
            sessions.end(s.id(), "IDLE", now);
            return new RenewalOutcome.Refused();
        }
        var used = token.get().usedAt();
        if (used != null && now.isAfter(used.plus(props.reuseWindow()))) {
            sessions.end(s.id(), "REUSED", now);
            audit.record(AuditAction.SESSION_REUSED, s.societyId(), new AuditLog.Target("member", s.memberId()),
                    Map.of("client", s.client()), s.personId().toString());
            return new RenewalOutcome.Refused();
        }
        var access = directory.loadAccess(s.memberId(), now).filter(a -> a.personId().equals(s.personId()));
        if (access.isEmpty()) {
            sessions.end(s.id(), "ACCESS_ENDED", now);
            return new RenewalOutcome.Refused();
        }
        if (used == null) {
            sessions.markTokenUsed(token.get().id(), now);
        } else {
            // A use inside the window: recorded every time. Use number max+1 is refused; the session is NOT ended, because
            // an extra tab is far more likely than a thief (design 14.4). Only the first refusal is recorded.
            int use = token.get().uses() + 1;
            if (use > props.reuseMaxUses()) {
                if (token.get().uses() == props.reuseMaxUses()) {
                    sessions.addTokenUse(token.get().id());
                    usedAgain.set(reuse(s, Map.of("client", s.client(), "use", use, "refused", true), now));
                }
                return new RenewalOutcome.TooManyUses(1);
            }
            sessions.addTokenUse(token.get().id());
            usedAgain.set(reuse(s, Map.of("client", s.client(), "use", use), now));
        }
        sessions.touch(s.id(), now, sessionSeal(s.id(), s.personId(), s.memberId(), s.societyId(), s.client(), s.expiresAt(), now));
        String next = newRefreshToken(s.id(), now);
        return new RenewalOutcome.Renewed(new IssuedSession(s.id(), s.personId(), tokens.issue(s.personId(), s.id()),
                tokens.expiresInSeconds(), next, client, refreshLifetime(client, now, s.createdAt())));
    }

    /**
     * The audit row of a reuse, unless the session has used up its rows of this hour (SEC-23: the audit log is append-only, so one session must not be able to
     * fill it): then null. {@link RenewedAgainAudit} writes it, with the limit of the person. The renewal itself never depends on this.
     */
    private RenewedAgainAudit.Use reuse(SessionStore.Session s, Map<String, Object> detail, Instant now) {
        return sessions.claimReuseAuditRow(s.id(), now, REUSE_AUDIT_WINDOW, REUSE_AUDIT_ROWS_PER_WINDOW)
                .map(number -> new RenewedAgainAudit.Use(s.societyId(), s.memberId(), s.personId(), detail, number == REUSE_AUDIT_ROWS_PER_WINDOW)).orElse(null);
    }

    /** Ends one session (logout). F-010: {@link SessionsEnded} removes the phone registration of the session (AC-7.4). */
    public void endSession(java.util.UUID sessionId, String reason) {
        sessions.end(sessionId, reason, clock.instant());
        events.publishEvent(new SessionsEnded(java.util.List.of(sessionId)));
    }

    /** Ends every session of a person (log out everywhere, deactivation, number change). Returns how many ended. */
    public int endAllSessions(java.util.UUID personId, String reason) {
        return endSessionsExcept(personId, null, reason);
    }

    /** The same for every session but one: the person changed his login address and goes on working (F-025 AC-8.6). Null keeps none. */
    public int endSessionsExcept(UUID personId, UUID keep, String reason) {
        java.util.List<UUID> ended = sessions.endAllOfPerson(personId, keep, reason, clock.instant());
        if (!ended.isEmpty()) {
            events.publishEvent(new SessionsEnded(ended));
        }
        return ended.size();
    }

    /** F-010 (N11): true when the session is open and was made by the phone app; phone registrations belong to such a session only. */
    public boolean isOpenMobileSession(UUID sessionId) {
        return sessions.findActive(sessionId, clock.instant()).map(s -> ClientType.MOBILE.name().equals(s.client())).orElse(false);
    }

    /** A new random renewal token (256 bits); only its keyed MAC is stored. */
    String newRefreshToken(UUID sessionId, Instant now) {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        String hash = hasher.hash(token);
        sessions.insertToken(UUID.randomUUID(), sessionId, hash, tokenSeal(hash, sessionId), now);
        return token;
    }

    /**
     * SEC-2, B-032: keyed MAC of the identity of a session and of its two times (in microseconds); the database cannot produce
     * it without HSP_AUTH_HASH_KEY. An ended session has no seal.
     */
    public String sessionSeal(UUID id, UUID personId, UUID memberId, UUID societyId, String client, Instant expiresAt, Instant lastUsedAt) {
        return hasher.hash("session2|" + id + "|" + personId + "|" + memberId + "|" + societyId + "|" + client + "|"
                + micros(expiresAt) + "|" + micros(lastUsedAt));
    }

    private static long micros(Instant t) {
        return ChronoUnit.MICROS.between(Instant.EPOCH, t);
    }

    /** B-032: true when the session row is the one this service wrote (checked on every request and at renewal). */
    public boolean sessionSealHolds(SessionStore.Session s) {
        return s.endedAt() == null && s.seal() != null
                && HmacHasher.constantTimeEquals(s.seal(),
                        sessionSeal(s.id(), s.personId(), s.memberId(), s.societyId(), s.client(), s.expiresAt(), s.lastUsedAt()));
    }

    /** SEC-2: keyed MAC that ties a stored token hash to its session, so pointing the row at another session fails. */
    String tokenSeal(String tokenHash, UUID sessionId) {
        return hasher.hash("token|" + tokenHash + "|" + sessionId);
    }

    private boolean sealsHold(SessionStore.Session s, SessionStore.Token t) {
        return t.seal() != null && t.sessionId().equals(s.id()) && sessionSealHolds(s)
                && HmacHasher.constantTimeEquals(t.seal(), tokenSeal(t.tokenHash(), s.id()));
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
