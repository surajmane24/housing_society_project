package com.hsp.common.export;

import com.hsp.common.error.ErrorCode;
import com.hsp.common.error.HspException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/**
 * "30 exports an hour" (F-012 AC-11.8, RF-1): one row of {@code export_attempt} for each file that was made, over all kinds and all servers. A refused or failed
 * export writes no row, except one that went over the time limit (B-083). Only {@link ExportGate} counts, inside the transaction of the file; only {@code FilePurgeJob} cleans up. On the list of direct SQL (ADR-007).
 */
@Component
public class ExportTries {

    private static final Duration HOUR = Duration.ofHours(1);

    private final JdbcClient jdbc;
    private final Clock clock;
    private final int most;

    public ExportTries(JdbcClient jdbc, Clock clock, ExportProperties properties) {
        this.jdbc = jdbc;
        this.clock = clock;
        this.most = properties.perPersonPerHour();
    }

    /** @throws HspException {@code RATE_LIMITED} with the seconds until the oldest of the last 30 files is an hour old */
    void requireRoom(UUID society, UUID member) {
        Instant now = clock.instant();
        List<Instant> times = jdbc.sql("""
                select made_at from export_attempt
                 where society_id = :society and member_id = :member and made_at > :after
                 order by made_at desc limit :most""")
                .param("society", society).param("member", member).param("after", utc(now.minus(HOUR))).param("most", most)
                .query((rs, i) -> rs.getObject(1, OffsetDateTime.class).toInstant()).list();
        if (times.size() >= most) {
            long wait = Duration.between(now, times.getLast().plus(HOUR)).toSeconds() + 1;
            throw new HspException(ErrorCode.RATE_LIMITED, "Too many exports in an hour").withDetail("error.RATE_LIMITED.exports").with("retryAfterSeconds", wait);
        }
    }

    void record(UUID society, UUID member) {
        jdbc.sql("insert into export_attempt (id, society_id, member_id, made_at) values (:id, :society, :member, :now)")
                .param("id", UUID.randomUUID()).param("society", society).param("member", member).param("now", utc(clock.instant())).update();
    }

    /** B-046: from here to the end of this transaction a statement may take this long, instead of the limit every connection starts with. */
    void allowStatements(Duration limit) {
        jdbc.sql("SET LOCAL statement_timeout = " + limit.toMillis()).update(); // SET takes no parameters; the value is a number of the settings
    }

    /** Deletes the rows of all societies that are older than 24 hours; the age is fixed in the database function. */
    public int purge() {
        return jdbc.sql("select hsp_rls.purge_export_attempts()").query(Integer.class).single();
    }

    private static OffsetDateTime utc(Instant t) {
        return OffsetDateTime.ofInstant(t, ZoneOffset.UTC);
    }
}
