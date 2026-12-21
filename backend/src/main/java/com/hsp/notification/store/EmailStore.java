package com.hsp.notification.store;

import java.time.LocalDate;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/**
 * Direct SQL of the e-mail Channel (ADR-007 amendment, design 4.1): the installation-wide daily counter {@code email_daily_count}
 * (technical table, no society, one upsert per e-mail, AC-18.6) and the masked address of a Delivery. On the approved list of direct SQL.
 */
@Component
public class EmailStore {

    private final JdbcClient jdbc;

    public EmailStore(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * Takes one slot of the day in one atomic statement: true while fewer than {@code limit} e-mails were counted. Two servers cannot
     * both take the last slot.
     */
    public boolean takeDailySlot(LocalDate day, int limit) {
        return jdbc.sql("""
                insert into email_daily_count (day, sent) values (:day, 1)
                on conflict (day) do update set sent = email_daily_count.sent + 1 where email_daily_count.sent < :limit
                returning sent
                """).param("day", day).param("limit", limit).query(Integer.class).optional().isPresent();
    }

    /** The masked form of the address of a Delivery (for the log, AC-18.3); needs the society bound (inside a transaction). */
    public void setAddressMasked(UUID deliveryId, String masked) {
        jdbc.sql("update delivery set address_masked = :masked where id = :id and deleted_at is null")
                .param("masked", masked).param("id", deliveryId).update();
    }
}
