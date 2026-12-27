package com.hsp.auth.store;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/**
 * The only class that touches {@code login_session} (ADR-007). Time comes from the caller's Clock, never from
 * {@code now()} (trap 3).
 */
@Component
public class SessionStore {

    /** One row of {@code login_session}. */
    public record Session(UUID id, UUID personId, UUID memberId, UUID societyId, String client, Instant createdAt,
            Instant lastUsedAt, Instant expiresAt, Instant endedAt, String seal) {}

    private final JdbcClient jdbc;

    public SessionStore(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public void insert(UUID id, UUID personId, UUID memberId, UUID societyId, String client, Instant now, Instant expiresAt,
            String seal) {
        jdbc.sql("""
                insert into login_session (id, person_id, member_id, society_id, client, created_at, last_used_at, expires_at, seal)
                values (:id, :person, :member, :society, :client, :now, :now, :expires, :seal)
                """)
                .param("seal", seal)
                .param("id", id).param("person", personId).param("member", memberId).param("society", societyId)
                .param("client", client).param("now", Timestamp.from(now)).param("expires", Timestamp.from(expiresAt))
                .update();
    }

    /** The session when it has not ended and not passed its last day (BR-9). */
    public Optional<Session> findActive(UUID id, Instant now) {
        return jdbc.sql(SELECT + " where id = :id and ended_at is null and expires_at > :now")
                .param("id", id).param("now", Timestamp.from(now)).query(SessionStore::map).optional();
    }

    /** The session even when it ended: for the renewal, which has to tell "reused" from "unknown". */
    public Optional<Session> findForUpdate(UUID id) {
        return jdbc.sql(SELECT + " where id = :id for update").param("id", id).query(SessionStore::map).optional();
    }

    public void insertToken(UUID id, UUID sessionId, String tokenHash, String seal, Instant now) {
        jdbc.sql("insert into refresh_token (id, session_id, token_hash, seal, created_at) values (:id, :session, :hash, :seal, :now)")
                .param("seal", seal)
                .param("id", id).param("session", sessionId).param("hash", tokenHash).param("now", Timestamp.from(now)).update();
    }

    /** A renewal token row. {@code usedAt} is null until the token has been exchanged for a new one. */
    public record Token(UUID id, UUID sessionId, Instant createdAt, Instant usedAt, int uses, String tokenHash,
            String seal) {}

    public Optional<Token> findToken(String tokenHash) {
        return jdbc.sql("select id, session_id, created_at, used_at, uses, token_hash, seal from refresh_token where token_hash = :hash")
                .param("hash", tokenHash)
                .query((rs, i) -> new Token(rs.getObject("id", UUID.class), rs.getObject("session_id", UUID.class),
                        instant(rs, "created_at"), instant(rs, "used_at"), rs.getInt("uses"), rs.getString("token_hash"),
                        rs.getString("seal")))
                .optional();
    }

    public void markTokenUsed(UUID id, Instant now) {
        jdbc.sql("update refresh_token set used_at = :now, uses = 1 where id = :id and used_at is null")
                .param("id", id).param("now", Timestamp.from(now)).update();
    }

    /** Counts one more use of a token that was used before (design 14.4). */
    public void addTokenUse(UUID id) {
        jdbc.sql("update refresh_token set uses = uses + 1 where id = :id").param("id", id).update();
    }

    /**
     * SEC-23: takes one of the audit rows that a session may write inside the hour that starts at the first of them. Returns
     * the number of this row (1 to {@code maxRows}), or empty when the session has used them up. Call it with the session
     * row locked, as the renewal does; the statement is atomic anyway.
     */
    public Optional<Integer> claimReuseAuditRow(UUID id, Instant now, java.time.Duration window, int maxRows) {
        Timestamp windowStart = Timestamp.from(now.minus(window));
        return jdbc.sql("""
                update login_session set
                    reuse_audit_count = case when reuse_audit_window_start is null or reuse_audit_window_start <= :windowStart
                                             then 1 else reuse_audit_count + 1 end,
                    reuse_audit_window_start = case when reuse_audit_window_start is null or reuse_audit_window_start <= :windowStart
                                             then :now else reuse_audit_window_start end
                where id = :id and (reuse_audit_window_start is null or reuse_audit_window_start <= :windowStart
                                    or reuse_audit_count < :max)
                returning reuse_audit_count
                """).param("id", id).param("now", Timestamp.from(now)).param("windowStart", windowStart).param("max", maxRows)
                .query(Integer.class).optional();
    }

    /** B-032: a renewal writes the new last-use time together with the new seal that covers it. */
    public void touch(UUID id, Instant now, String seal) {
        jdbc.sql("update login_session set last_used_at = :now, seal = :seal where id = :id")
                .param("id", id).param("now", Timestamp.from(now)).param("seal", seal).update();
    }

    /** Ends one session. Safe to call twice: an ended session keeps its first reason. */
    public int end(UUID id, String reason, Instant now) {
        return jdbc.sql("update login_session set ended_at = :now, end_reason = :reason, seal = null where id = :id and ended_at is null")
                .param("id", id).param("now", Timestamp.from(now)).param("reason", reason).update();
    }

    /**
     * Ends every open session of the person, or every one but {@code except} when that is not null; the ids of the sessions it ended (F-010: their
     * phone registrations go with them).
     */
    public java.util.List<UUID> endAllOfPerson(UUID personId, UUID except, String reason, Instant now) {
        return jdbc.sql("update login_session set ended_at = :now, end_reason = :reason, seal = null where person_id = :person and ended_at is null"
                        + " and (cast(:except as uuid) is null or id <> :except) returning id")
                .param("person", personId).param("except", except, java.sql.Types.OTHER).param("now", Timestamp.from(now)).param("reason", reason).query(UUID.class).list();
    }

    /** Really deletes sessions that ended, or ran out, before the cutoff. The renewal tokens go with them (cascade). */
    public int deleteFinishedBefore(Instant cutoff) {
        return jdbc.sql("delete from login_session where coalesce(ended_at, expires_at) < :cutoff")
                .param("cutoff", Timestamp.from(cutoff)).update();
    }

    private static final String SELECT = """
            select id, person_id, member_id, society_id, client, created_at, last_used_at, expires_at, ended_at, seal
            from login_session
            """;

    private static Session map(java.sql.ResultSet rs, int row) throws java.sql.SQLException {
        return new Session(rs.getObject("id", UUID.class), rs.getObject("person_id", UUID.class),
                rs.getObject("member_id", UUID.class), rs.getObject("society_id", UUID.class), rs.getString("client"),
                instant(rs, "created_at"), instant(rs, "last_used_at"), instant(rs, "expires_at"), instant(rs, "ended_at"),
                rs.getString("seal"));
    }

    private static Instant instant(java.sql.ResultSet rs, String column) throws java.sql.SQLException {
        Timestamp t = rs.getTimestamp(column);
        return t == null ? null : t.toInstant();
    }
}
