package com.hsp.notification.email;

import com.hsp.notification.api.MailClass;
import com.hsp.notification.email.MailBudget.Purpose;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.OptionalInt;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/**
 * Direct SQL of the mail limits (ADR-007 amendment 2026-12-27; V29): the counters per day, class and scope, and the codes per target
 * address (keyed hashes only). Only {@link MailBudget} calls it, and the clean-up job the purge.
 */
@Component
public class MailBudgetStore {

    /** The scope of the counter for the whole installation. */
    static final UUID INSTALLATION = new UUID(0, 0);

    private final JdbcClient jdbc;

    public MailBudgetStore(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** Takes one place in one atomic statement: how many are used now, or empty when all {@code limit} places were used already. */
    OptionalInt take(LocalDate day, MailClass mailClass, UUID scope, int limit) {
        return jdbc.sql("""
                insert into mail_daily_count (day, mail_class, scope_id, sent) values (:day, :class, :scope, 1)
                on conflict (day, mail_class, scope_id) do update set sent = mail_daily_count.sent + 1 where mail_daily_count.sent < :limit
                returning sent
                """).param("day", day).param("class", mailClass.name()).param("scope", scope).param("limit", limit)
                .query(Integer.class).optional().map(OptionalInt::of).orElseGet(OptionalInt::empty);
    }

    /** One code to a mailbox; {@code known}: asked for by a known request (V37, B-095). */
    record AddressAttempt(Instant at, boolean known) {}

    /** The newest codes for the address that were counted after {@code since}, the newest first, at most {@code max}. */
    List<AddressAttempt> addressAttempts(String addressHash, Purpose purpose, Instant since, int max) {
        return jdbc.sql("""
                select created_at, known from mail_address_attempt
                where address_hash = :hash and purpose = :purpose and created_at > :since
                order by created_at desc limit :max
                """).param("hash", addressHash).param("purpose", purpose.name()).param("since", at(since)).param("max", max)
                .query((rs, i) -> new AddressAttempt(rs.getObject(1, OffsetDateTime.class).toInstant(), rs.getBoolean(2))).list();
    }

    void addAddressAttempt(String addressHash, Purpose purpose, Instant now, boolean known) {
        jdbc.sql("insert into mail_address_attempt (id, address_hash, purpose, created_at, known) values (:id, :hash, :purpose, :now, :known)")
                .param("id", UUID.randomUUID()).param("hash", addressHash).param("purpose", purpose.name()).param("now", at(now)).param("known", known).update();
    }

    /** The societies that share a daily limit (a number only). Only caller: {@link MailBudget}. */
    public int activeSocieties() {
        return jdbc.sql("select hsp_rls.active_society_count()").query(Integer.class).single();
    }

    /** Counters older than 7 days and address rows older than 48 hours; the number removed. Only caller: {@code NotificationCleanupJob}. */
    public int purge() {
        return jdbc.sql("select hsp_rls.purge_mail_counters()").query(Integer.class).single();
    }

    private static OffsetDateTime at(Instant instant) {
        return instant.atOffset(ZoneOffset.UTC);
    }
}
