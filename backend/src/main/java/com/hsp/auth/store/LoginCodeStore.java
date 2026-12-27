package com.hsp.auth.store;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/** The only class that touches {@code login_code} (ADR-007). Time comes from the caller's Clock (trap 3). */
@Component
public class LoginCodeStore {

    /** A code row. {@code codeHash} is the HMAC over the row id and the code; {@code mailHash} of the address it was mailed to, null before arming. */
    public record Row(UUID id, String codeHash, String mailHash, boolean deliverable, int attempts, Instant createdAt, Instant expiresAt, Instant usedAt) {}

    private final JdbcClient jdbc;

    public LoginCodeStore(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * Stores a request. Its code cannot be used until {@link #arm}.
     *
     * @param reserve it used the reserve of a known device (F-025 AC-12.3)
     */
    public void insert(UUID id, String mobileHash, String addressHash, String codeHash, Instant now, Instant expiresAt, boolean reserve) {
        jdbc.sql("""
                insert into login_code (id, mobile_hash, address_hash, code_hash, deliverable, attempts, created_at, expires_at, reserve)
                values (:id, :mobile, :address, :code, false, 0, :now, :expires, :reserve)
                """)
                .param("id", id).param("mobile", mobileHash).param("address", addressHash).param("code", codeHash)
                .param("now", Timestamp.from(now)).param("expires", Timestamp.from(expiresAt)).param("reserve", reserve)
                .update();
    }

    /**
     * F-025 design 5.4: the code may be used from now on, by the person who has this address. False when the row was used or cancelled before, or
     * is gone; then nothing may be mailed. {@code mailHash}: the keyed hash of the address the code goes to.
     */
    public boolean arm(UUID id, String mailHash) {
        return jdbc.sql("update login_code set deliverable = true, mail_hash = :h where id = :id and used_at is null")
                .param("h", mailHash).param("id", id).update() == 1;
    }

    /** An accepted request for a code; {@code reserve}: it used the reserve of a known device and does not count for the limits of the number. */
    public record Asked(Instant at, boolean reserve) {}

    /** The requests for one number since a moment, oldest first. */
    public List<Asked> askedSinceForMobile(String mobileHash, Instant since) {
        return jdbc.sql("select created_at, reserve from login_code where mobile_hash = :h and created_at > :since order by created_at")
                .param("h", mobileHash).param("since", Timestamp.from(since))
                .query((rs, i) -> new Asked(rs.getTimestamp(1).toInstant(), rs.getBoolean(2))).list();
    }

    /** Creation times of the codes of one number asked for from one network address, without the reserve, oldest first (F-025 AC-12.2). */
    public List<Instant> createdSinceForMobileAndAddress(String mobileHash, String addressHash, Instant since) {
        return jdbc.sql("select created_at from login_code where mobile_hash = :m and address_hash = :a and not reserve and created_at > :since order by created_at")
                .param("m", mobileHash).param("a", addressHash).param("since", Timestamp.from(since))
                .query((rs, i) -> rs.getTimestamp(1).toInstant()).list();
    }

    public List<Instant> createdSinceForAddress(String addressHash, Instant since) {
        return jdbc.sql("select created_at from login_code where address_hash = :h and created_at > :since order by created_at")
                .param("h", addressHash).param("since", Timestamp.from(since))
                .query((rs, i) -> rs.getTimestamp(1).toInstant()).list();
    }

    /**
     * The code with this id AND this number, locked until the end of the transaction, so two checks cannot use it at once
     * (AC-1.9). The id selects the code; "the newest" no longer decides (SEC-12, design 14.2).
     */
    public Optional<Row> lockByIdAndMobile(UUID id, String mobileHash) {
        return jdbc.sql("""
                select id, code_hash, mail_hash, deliverable, attempts, created_at, expires_at, used_at
                from login_code where id = :id and mobile_hash = :h for update
                """)
                .param("id", id).param("h", mobileHash)
                .query((rs, i) -> new Row(rs.getObject("id", UUID.class), rs.getString("code_hash").trim(), rs.getString("mail_hash"), rs.getBoolean("deliverable"),
                        rs.getInt("attempts"), rs.getTimestamp("created_at").toInstant(), rs.getTimestamp("expires_at").toInstant(),
                        rs.getTimestamp("used_at") == null ? null : rs.getTimestamp("used_at").toInstant()))
                .optional();
    }

    public void addAttempt(UUID id) {
        jdbc.sql("update login_code set attempts = attempts + 1 where id = :id").param("id", id).update();
    }

    public void markUsed(UUID id, Instant now) {
        jdbc.sql("update login_code set used_at = :now where id = :id and used_at is null")
                .param("id", id).param("now", Timestamp.from(now)).update();
    }

    /** Every code of the number that could still be used, or be armed, is marked used (F-025 AC-8.6, 9.4). Returns how many. */
    public int cancelOpen(String mobileHash, Instant now) {
        return jdbc.sql("update login_code set used_at = :now where mobile_hash = :h and used_at is null and expires_at > :now")
                .param("h", mobileHash).param("now", Timestamp.from(now)).update();
    }

    /** One wrong code from this address (table {@code login_failure}, V5). Only the keyed hash of the address is stored. */
    public void insertFailure(String addressHash, Instant now) {
        jdbc.sql("insert into login_failure (id, address_hash, created_at) values (:id, :h, :now)")
                .param("id", UUID.randomUUID()).param("h", addressHash).param("now", Timestamp.from(now)).update();
    }

    /** Times of the wrong codes of one address since a moment, oldest first. */
    public List<Instant> failuresSinceForAddress(String addressHash, Instant since) {
        return jdbc.sql("select created_at from login_failure where address_hash = :h and created_at > :since order by created_at")
                .param("h", addressHash).param("since", Timestamp.from(since))
                .query((rs, i) -> rs.getTimestamp(1).toInstant()).list();
    }

    /** Wrong codes of the whole system since a moment, and from how many addresses (for the warning, design 14.3 rule 6). */
    public record FailureTotals(long wrongCodes, long addresses) {}

    public FailureTotals failureTotalsSince(Instant since) {
        return jdbc.sql("select count(*), count(distinct address_hash) from login_failure where created_at > :since")
                .param("since", Timestamp.from(since))
                .query((rs, i) -> new FailureTotals(rs.getLong(1), rs.getLong(2))).single();
    }

    public int deleteFailuresBefore(Instant cutoff) {
        return jdbc.sql("delete from login_failure where created_at < :cutoff").param("cutoff", Timestamp.from(cutoff)).update();
    }

    public int deleteCreatedBefore(Instant cutoff) {
        return jdbc.sql("delete from login_code where created_at < :cutoff").param("cutoff", Timestamp.from(cutoff)).update();
    }
}
