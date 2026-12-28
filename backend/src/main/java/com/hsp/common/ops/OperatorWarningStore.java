package com.hsp.common.ops;

import com.hsp.common.ops.OperatorWarnings.Cause;
import com.hsp.common.ops.OperatorWarnings.Kind;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Collection;
import java.util.List;
import java.util.OptionalInt;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/** Direct SQL of {@code operator_warning} (V36): a platform table, ids only. Each step is one statement, so two servers cannot both take it. Only {@link OperatorWarnings} calls it. */
@Component
public class OperatorWarningStore {

    /** A warning that has ended now. {@code warned}: the operator was told that it began. */
    record Ended(Cause cause, boolean warned) {}

    private final JdbcClient jdbc;

    public OperatorWarningStore(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * Notes that the cause is there; an ended one begins anew. How often in a row it was seen, or empty when it was seen less than {@code gap} ago already (another
     * server in the same run).
     */
    OptionalInt seen(Cause cause, Instant now, Duration gap) {
        return jdbc.sql("""
                insert into operator_warning (cause, kind, society_id, subject_id, fail_count, first_seen_at, last_seen_at)
                values (:cause, :kind, :society, :subject, 1, :now, :now)
                on conflict (cause) do update set
                    fail_count = case when operator_warning.ended_at is null then operator_warning.fail_count + 1 else 1 end,
                    first_seen_at = case when operator_warning.ended_at is null then operator_warning.first_seen_at else excluded.first_seen_at end,
                    last_seen_at = excluded.last_seen_at, ended_at = null
                where operator_warning.ended_at is not null or operator_warning.last_seen_at <= :before
                returning fail_count
                """).param("cause", cause.key()).param("kind", cause.kind().name()).param("society", cause.society(), java.sql.Types.OTHER)
                .param("subject", cause.subject(), java.sql.Types.OTHER).param("now", at(now)).param("before", at(now.minus(gap)))
                .query(Integer.class).optional().map(OptionalInt::of).orElseGet(OptionalInt::empty);
    }

    /** True once in {@code pause} for a cause that is there. */
    boolean claim(Cause cause, Instant now, Duration pause) {
        return jdbc.sql("update operator_warning set last_sent_at = :now where cause = :cause and ended_at is null and (last_sent_at is null or last_sent_at <= :before)")
                .param("now", at(now)).param("cause", cause.key()).param("before", at(now.minus(pause))).update() == 1;
    }

    /** Ends the causes of this kind that nobody has seen since {@code notSeenSince}, apart from those of the societies that could not be looked at. */
    List<Ended> end(Kind kind, String key, Instant now, Instant notSeenSince, Collection<UUID> exceptSocieties) {
        return jdbc.sql("""
                update operator_warning set ended_at = :now
                where kind = :kind and (:key::text is null or cause = :key) and ended_at is null and last_seen_at <= :since
                  and (society_id is null or not society_id = any(:except))
                returning cause, society_id, subject_id, coalesce(last_sent_at >= first_seen_at, false) as warned
                """).param("now", at(now)).param("kind", kind.name()).param("key", key).param("since", at(notSeenSince))
                .param("except", exceptSocieties.toArray(UUID[]::new))
                .query((rs, i) -> new Ended(new Cause(kind, rs.getString("cause"), rs.getObject("society_id", UUID.class), rs.getObject("subject_id", UUID.class)),
                        rs.getBoolean("warned"))).list();
    }

    /** Warnings that ended 30 days ago; the number removed. Only caller: {@code AuthCleanupJob}. */
    public int purge() {
        return jdbc.sql("select hsp_rls.purge_operator_warnings()").query(Integer.class).single();
    }

    private static OffsetDateTime at(Instant instant) {
        return instant.atOffset(ZoneOffset.UTC);
    }
}
