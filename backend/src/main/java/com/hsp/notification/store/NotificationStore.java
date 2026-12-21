package com.hsp.notification.store;

import com.hsp.notification.api.Priority;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.core.namedparam.SqlParameterSource;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/**
 * The direct SQL of the notification service (ADR-007 amendment 2026-12-21, design 5.1): the request insert with
 * {@code ON CONFLICT DO NOTHING}, the claims with {@code FOR UPDATE SKIP LOCKED}, and the two narrow cross-society functions
 * (ADR-012 rules 2 and 3), each with one caller (GuardRails {@code NARROW_PATH_CALLERS}). On the list of direct SQL. Every
 * statement except the two functions runs in the caller's transaction, bound to its society (row-level security).
 */
@Component
public class NotificationStore {

    /** One outbox row as the service builds it. {@code ruleJson} and {@code valuesJson} come from {@code RequestCodec}. */
    public record RequestRow(UUID id, UUID societyId, Instant at, String actor, String type, String key, Priority priority, String sourceKind,
            UUID sourceId, UUID flatId, String ruleJson, String valuesJson, boolean transientValues, Instant notBefore, UUID requestedBy) {}

    // trap 3: the conflict target is exactly the unique index ux_notification_request_key (society_id, type, request_key)
    private static final String INSERT = """
            insert into notification_request (id, society_id, created_at, created_by, updated_at, updated_by, version, type, request_key,
                priority, source_kind, source_id, flat_id, recipient_rule, placeholder_values, transient_values, not_before,
                requested_by_member_id, status)
            values (:id, :society, :at, :actor, :at, :actor, 0, :type, :key, :priority, :sourceKind, :sourceId, :flatId,
                cast(:rule as jsonb), cast(:values as jsonb), :transient, :notBefore, :requestedBy, 'PENDING')
            on conflict (society_id, type, request_key) do nothing
            """;

    private final JdbcClient jdbc;
    private final NamedParameterJdbcTemplate named;

    public NotificationStore(JdbcClient jdbc, NamedParameterJdbcTemplate named) {
        this.jdbc = jdbc;
        this.named = named;
    }

    /** Writes the request; true when it is new, false when the same type and key exist (AC-1.3; the caller's transaction goes on). */
    public boolean insert(RequestRow row) {
        return named.update(INSERT, params(row)) == 1;
    }

    /** One JDBC batch of the same insert (D-16); the number of new rows. */
    public int insertAll(List<RequestRow> rows) {
        if (rows.isEmpty()) {
            return 0;
        }
        int[] counts = named.batchUpdate(INSERT, rows.stream().map(NotificationStore::params).toArray(SqlParameterSource[]::new));
        int n = 0;
        for (int c : counts) {
            // the driver may answer SUCCESS_NO_INFO (-2) in a batch; then the count is unknown, the rows are there or were there
            n += c > 0 ? c : 0;
        }
        return n;
    }

    /** The id of the request with this type and key (the new one or the one that was there). */
    public Optional<UUID> requestId(String type, String key) {
        return jdbc.sql("select id from notification_request where type = :type and request_key = :key")
                .param("type", type).param("key", key).query(UUID.class).optional();
    }

    private static MapSqlParameterSource params(RequestRow r) {
        return new MapSqlParameterSource()
                .addValue("id", r.id())
                .addValue("society", r.societyId())
                .addValue("at", Timestamp.from(r.at()))
                .addValue("actor", r.actor())
                .addValue("type", r.type())
                .addValue("key", r.key())
                .addValue("priority", r.priority().name())
                .addValue("sourceKind", r.sourceKind())
                .addValue("sourceId", r.sourceId())
                .addValue("flatId", r.flatId())
                .addValue("rule", r.ruleJson())
                .addValue("values", r.valuesJson())
                .addValue("transient", r.transientValues())
                .addValue("notBefore", Timestamp.from(r.notBefore()))
                .addValue("requestedBy", r.requestedBy());
    }

    /** Ids of the societies with a request or a Delivery due now (no other data). Only caller: {@code NotificationWorker}. */
    public List<UUID> societiesWithWork() {
        return jdbc.sql("select s from hsp_rls.societies_with_notification_work() s").query(UUID.class).list();
    }

    /** Retention for all societies, ages fixed in the function (BR-16); the number of rows removed. Only caller: {@code NotificationCleanupJob}. */
    public int purgeOld() {
        Integer n = jdbc.sql("select hsp_rls.purge_old_notifications()").query(Integer.class).single();
        return n == null ? 0 : n;
    }
}
