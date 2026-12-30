package com.hsp.common.limit;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/**
 * The only class that touches {@code action_attempt} (V32). The application can add and count rows, nothing else. On the list of direct SQL
 * (ADR-007), like {@code ExportTries}. Everybody else uses {@link ActionLimiter}.
 */
@Component
public class ActionTries {

    private final JdbcClient jdbc;

    public ActionTries(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** The newest {@code most} times of an action after a moment, newest first. */
    List<Instant> newest(UUID society, UUID member, String action, Instant after, int most) {
        return jdbc.sql("""
                select attempted_at from action_attempt
                 where society_id = :society and member_id = :member and action = :action and attempted_at > :after
                 order by attempted_at desc limit :most""")
                .param("society", society).param("member", member).param("action", action).param("after", utc(after)).param("most", most)
                .query((rs, i) -> rs.getObject(1, OffsetDateTime.class).toInstant()).list();
    }

    /** The same for all people of a society together. */
    List<Instant> newestOfSociety(UUID society, String action, Instant after, int most) {
        return jdbc.sql("""
                select attempted_at from action_attempt
                 where society_id = :society and action = :action and attempted_at > :after
                 order by attempted_at desc limit :most""")
                .param("society", society).param("action", action).param("after", utc(after)).param("most", most)
                .query((rs, i) -> rs.getObject(1, OffsetDateTime.class).toInstant()).list();
    }

    void add(UUID society, UUID member, String action, Instant at) {
        jdbc.sql("insert into action_attempt (id, society_id, member_id, action, attempted_at) values (:id, :society, :member, :action, :at)")
                .param("id", UUID.randomUUID()).param("society", society).param("member", member).param("action", action).param("at", utc(at)).update();
    }

    /** Deletes the rows of all societies that are older than 48 hours; the age is fixed in the database function. */
    public int purge() {
        return jdbc.sql("select hsp_rls.purge_action_attempts()").query(Integer.class).single();
    }

    private static OffsetDateTime utc(Instant t) {
        return OffsetDateTime.ofInstant(t, ZoneOffset.UTC);
    }
}
