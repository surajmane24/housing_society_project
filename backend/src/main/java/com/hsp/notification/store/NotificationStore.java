package com.hsp.notification.store;

import com.hsp.notification.api.Channel;
import com.hsp.notification.api.DeliveryReason;
import com.hsp.notification.api.Priority;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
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

    // the same insert for many rows at once: one statement per chunk over arrays (T-E2 budget, AC-1.6: a bill run of 2,000 flats)
    private static final String INSERT_MANY = """
            insert into notification_request (id, society_id, created_at, created_by, updated_at, updated_by, version, type, request_key,
                priority, source_kind, source_id, flat_id, recipient_rule, placeholder_values, transient_values, not_before,
                requested_by_member_id, status)
            select r.id, r.society, r.at, r.actor, r.at, r.actor, 0, r.type, r.key, r.priority, r.source_kind, r.source_id, r.flat_id,
                   cast(r.rule as jsonb), cast(r.vals as jsonb), r.transient, r.not_before, r.requested_by, 'PENDING'
              from unnest(?::uuid[], ?::uuid[], ?::timestamptz[], ?::text[], ?::text[], ?::text[], ?::text[], ?::text[], ?::uuid[], ?::uuid[],
                          ?::text[], ?::text[], ?::boolean[], ?::timestamptz[], ?::uuid[])
                   as r(id, society, at, actor, type, key, priority, source_kind, source_id, flat_id, rule, vals, transient, not_before, requested_by)
            on conflict (society_id, type, request_key) do nothing
            """;
    private static final int CHUNK = 1000;

    /**
     * Many requests in one statement per {@value #CHUNK} rows (D-16: one round trip instead of one per row), the same conflict target as
     * {@link #insert}; the number of new rows (exact: a row whose type and key exist is not counted).
     */
    public int insertAll(List<RequestRow> rows) {
        if (rows.isEmpty()) {
            return 0;
        }
        int created = 0;
        for (int from = 0; from < rows.size(); from += CHUNK) {
            List<RequestRow> part = rows.subList(from, Math.min(rows.size(), from + CHUNK));
            created += named.getJdbcTemplate().execute((java.sql.Connection c) -> {
                try (java.sql.PreparedStatement ps = c.prepareStatement(INSERT_MANY)) {
                    ps.setArray(1, c.createArrayOf("uuid", part.stream().map(RequestRow::id).toArray()));
                    ps.setArray(2, c.createArrayOf("uuid", part.stream().map(RequestRow::societyId).toArray()));
                    ps.setArray(3, c.createArrayOf("timestamptz", part.stream().map(r -> Timestamp.from(r.at())).toArray()));
                    ps.setArray(4, c.createArrayOf("text", part.stream().map(RequestRow::actor).toArray()));
                    ps.setArray(5, c.createArrayOf("text", part.stream().map(RequestRow::type).toArray()));
                    ps.setArray(6, c.createArrayOf("text", part.stream().map(RequestRow::key).toArray()));
                    ps.setArray(7, c.createArrayOf("text", part.stream().map(r -> r.priority().name()).toArray()));
                    ps.setArray(8, c.createArrayOf("text", part.stream().map(RequestRow::sourceKind).toArray()));
                    ps.setArray(9, c.createArrayOf("uuid", part.stream().map(RequestRow::sourceId).toArray()));
                    ps.setArray(10, c.createArrayOf("uuid", part.stream().map(RequestRow::flatId).toArray()));
                    ps.setArray(11, c.createArrayOf("text", part.stream().map(RequestRow::ruleJson).toArray()));
                    ps.setArray(12, c.createArrayOf("text", part.stream().map(RequestRow::valuesJson).toArray()));
                    ps.setArray(13, c.createArrayOf("boolean", part.stream().map(RequestRow::transientValues).toArray()));
                    ps.setArray(14, c.createArrayOf("timestamptz", part.stream().map(r -> Timestamp.from(r.notBefore())).toArray()));
                    ps.setArray(15, c.createArrayOf("uuid", part.stream().map(RequestRow::requestedBy).toArray()));
                    return ps.executeUpdate();
                }
            });
        }
        return created;
    }

    /** The id of the request with this type and key (the new one or the one that was there). */
    public Optional<UUID> requestId(String type, String key) {
        return jdbc.sql("select id from notification_request where type = :type and request_key = :key")
                .param("type", type).param("key", key).query(UUID.class).optional();
    }

    /** How many phones the member has registered (a count for the settings screen; never a token, slice C owns the rows). */
    public int deviceCount(UUID memberId) {
        return jdbc.sql("select count(*) from device_registration where member_id = :member").param("member", memberId).query(Integer.class).single();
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


    // ---- processing (design 5.2 step 5): claims hold the row lock until the processing transaction ends

    /** Up to {@code limit} due PENDING requests, oldest first, locked; rows another server holds are skipped (AC-8.5). */
    public List<UUID> claimRequests(Instant now, int limit) {
        return jdbc.sql("""
                select id from notification_request
                 where status = 'PENDING' and not_before <= :now and deleted_at is null
                 order by created_at, id
                 limit :limit
                 for update skip locked
                """).param("now", Timestamp.from(now)).param("limit", limit).query(UUID.class).list();
    }

    /** The one request, locked, when it is still PENDING and nobody else holds it. */
    public boolean claimRequest(UUID id) {
        return jdbc.sql("select id from notification_request where id = :id and status = 'PENDING' for update skip locked")
                .param("id", id).query(UUID.class).optional().isPresent();
    }

    /** Marks a request FAILED in its own transaction (nothing of it was created, AC-1.4). */
    public void markRequestFailed(UUID id, String code, Instant now, String actor) {
        jdbc.sql("""
                update notification_request set status = 'FAILED', failure_code = :code, recipient_count = 0, processed_at = :now,
                       updated_at = :now, updated_by = :actor, version = version + 1
                 where id = :id and status = 'PENDING'
                """).param("id", id).param("code", code).param("now", Timestamp.from(now)).param("actor", actor).update();
    }

    // ---- Deliveries (design 5.4)

    /** A claimed Delivery with what the sender needs (no address, no token). */
    public record ClaimedDelivery(UUID id, UUID attemptId, UUID notificationId, UUID inboxItemId, UUID memberId, Channel channel,
            Priority priority, String type, String title, String body, int attemptCount) {

        @Override
        public String toString() {
            return "ClaimedDelivery[" + id + " " + channel + " " + type + " attempt " + attemptCount + "]";
        }
    }

    /**
     * Step 5 (R-1): a Delivery whose lease ran out still has an unfinished attempt: the server stopped during the provider call. The
     * attempt becomes INTERRUPTED and the Delivery FAILED INTERRUPTED; it is never sent again (it may have reached the provider).
     */
    public int interruptExpired(Instant now, String actor) {
        List<UUID> ids = jdbc.sql("""
                select id from delivery
                 where status in ('QUEUED', 'HELD') and claimed_until is not null and claimed_until < :now and deleted_at is null
                 order by claimed_until, id
                 limit 200
                 for update skip locked
                """).param("now", Timestamp.from(now)).query(UUID.class).list();
        if (ids.isEmpty()) {
            return 0;
        }
        jdbc.sql("""
                update delivery_attempt set result = 'INTERRUPTED', reason = 'INTERRUPTED', finished_at = :now,
                       updated_at = :now, updated_by = :actor, version = version + 1
                 where delivery_id in (:ids) and result is null and deleted_at is null
                """).param("ids", ids).param("now", Timestamp.from(now)).param("actor", actor).update();
        return jdbc.sql("""
                update delivery set status = 'FAILED', reason = 'INTERRUPTED', next_attempt_at = null, claimed_until = null,
                       finished_at = :now, updated_at = :now, updated_by = :actor, version = version + 1
                 where id in (:ids)
                """).param("ids", ids).param("now", Timestamp.from(now)).param("actor", actor).update();
    }

    /**
     * Step 1: up to {@code limit} due Deliveries with a free lease ({@code SKIP LOCKED}: two servers take different rows, AC-8.5); each
     * gets the lease, one more attempt and an attempt row without result (started). The caller commits before calling a provider.
     */
    public List<ClaimedDelivery> claimDeliveries(Instant now, Instant leaseUntil, int limit, String actor) {
        List<UUID> ids = jdbc.sql("""
                select id from delivery
                 where status in ('QUEUED', 'HELD') and next_attempt_at <= :now and claimed_until is null and deleted_at is null
                 order by next_attempt_at, id
                 limit :limit
                 for update skip locked
                """).param("now", Timestamp.from(now)).param("limit", limit).query(UUID.class).list();
        return claim(ids, now, leaseUntil, actor);
    }

    /** The same claim for given Deliveries of one Notification (dispatcher, test message); ones held by a worker are skipped. */
    public List<ClaimedDelivery> claimDeliveriesOf(UUID notificationId, Instant now, Instant leaseUntil, String actor) {
        List<UUID> ids = jdbc.sql("""
                select id from delivery
                 where notification_id = :notification and status in ('QUEUED', 'HELD') and claimed_until is null and deleted_at is null
                 order by id
                 for update skip locked
                """).param("notification", notificationId).query(UUID.class).list();
        return claim(ids, now, leaseUntil, actor);
    }

    private List<ClaimedDelivery> claim(List<UUID> ids, Instant now, Instant leaseUntil, String actor) {
        if (ids.isEmpty()) {
            return List.of();
        }
        jdbc.sql("""
                update delivery set claimed_until = :lease, attempt_count = attempt_count + 1,
                       updated_at = :now, updated_by = :actor, version = version + 1
                 where id in (:ids)
                """).param("ids", ids).param("lease", Timestamp.from(leaseUntil)).param("now", Timestamp.from(now))
                .param("actor", actor).update();
        UUID society = com.hsp.common.tenancy.SocietyContext.require();
        List<MapSqlParameterSource> attempts = new ArrayList<>();
        java.util.Map<UUID, UUID> attemptOf = new java.util.HashMap<>();
        for (UUID id : ids) {
            UUID attempt = UUID.randomUUID();
            attemptOf.put(id, attempt);
            attempts.add(new MapSqlParameterSource().addValue("id", attempt).addValue("society", society).addValue("delivery", id)
                    .addValue("now", Timestamp.from(now)).addValue("actor", actor));
        }
        named.batchUpdate("""
                insert into delivery_attempt (id, society_id, created_at, created_by, updated_at, updated_by, version, delivery_id, started_at)
                values (:id, :society, :now, :actor, :now, :actor, 0, :delivery, :now)
                """, attempts.toArray(SqlParameterSource[]::new));
        return jdbc.sql("""
                select d.id, d.notification_id, i.id as inbox_item_id, d.recipient_member_id, d.channel, d.priority, n.type, d.title, d.body,
                       d.attempt_count
                  from delivery d
                  join notification n on n.id = d.notification_id
                  left join inbox_item i on i.notification_id = d.notification_id
                 where d.id in (:ids)
                 order by d.next_attempt_at, d.id
                """).param("ids", ids).query((rs, n) -> new ClaimedDelivery(rs.getObject("id", UUID.class),
                attemptOf.get(rs.getObject("id", UUID.class)), rs.getObject("notification_id", UUID.class),
                rs.getObject("inbox_item_id", UUID.class), rs.getObject("recipient_member_id", UUID.class),
                Channel.valueOf(rs.getString("channel")), Priority.valueOf(rs.getString("priority")), rs.getString("type"),
                rs.getString("title"), rs.getString("body"), rs.getInt("attempt_count"))).list();
    }

    /** How a claimed Delivery ends this round. {@code retryAt} only for {@code QUEUED} (temporary failure with tries left). */
    public enum Finish {
        SENT, QUEUED, FAILED, SKIPPED
    }

    /**
     * Step 4: finishes the attempt and the Delivery and frees the lease, only while this server still holds it ({@code claimed_until}
     * unchanged). False when the lease was lost (the Delivery was marked INTERRUPTED meanwhile): then nothing changes.
     */
    public boolean finish(UUID deliveryId, UUID attemptId, Instant leaseUntil, String attemptResult, DeliveryReason reason, Finish finish,
            Instant retryAt, Instant now, String actor) {
        int changed = jdbc.sql("""
                update delivery set status = :status, reason = :reason,
                       next_attempt_at = :retryAt, claimed_until = null,
                       sent_at = case when :status = 'SENT' then cast(:now as timestamptz) else null end,
                       finished_at = case when :status = 'QUEUED' then null else cast(:now as timestamptz) end,
                       updated_at = :now, updated_by = :actor, version = version + 1
                 where id = :id and claimed_until = :lease
                """).param("id", deliveryId).param("status", finish.name())
                .param("reason", finish == Finish.SENT || finish == Finish.QUEUED ? null : reason == null ? null : reason.name())
                .param("retryAt", retryAt == null ? null : Timestamp.from(retryAt)).param("lease", Timestamp.from(leaseUntil))
                .param("now", Timestamp.from(now)).param("actor", actor).update();
        if (changed == 0) {
            return false;
        }
        jdbc.sql("""
                update delivery_attempt set result = :result, reason = :reason, finished_at = :now,
                       updated_at = :now, updated_by = :actor, version = version + 1
                 where id = :id and result is null
                """).param("id", attemptId).param("result", attemptResult).param("reason", reason == null ? null : reason.name())
                .param("now", Timestamp.from(now)).param("actor", actor).update();
        return true;
    }

    /**
     * BUG-2 (rework round 3): a claimed Delivery whose provider call never started (it waited too long for a send thread) goes back
     * to Queued or Held as it was: the lease is freed, the attempt count goes back by one and the open attempt is withdrawn (soft
     * deleted: it never happened), so a later round sends it. Only while this server still holds the lease ({@code claimed_until}
     * unchanged), like {@link #finish}; false when the lease was lost, then nothing changes. Never used for a call that started (R-1).
     */
    public boolean requeueNotStarted(UUID deliveryId, UUID attemptId, Instant leaseUntil, Instant now, String actor) {
        int changed = jdbc.sql("""
                update delivery set claimed_until = null, attempt_count = attempt_count - 1,
                       updated_at = :now, updated_by = :actor, version = version + 1
                 where id = :id and claimed_until = :lease and status in ('QUEUED', 'HELD') and attempt_count > 0
                """).param("id", deliveryId).param("lease", Timestamp.from(leaseUntil)).param("now", Timestamp.from(now))
                .param("actor", actor).update();
        if (changed == 0) {
            return false;
        }
        jdbc.sql("""
                update delivery_attempt set deleted_at = :now, deleted_by = :actor, updated_at = :now, updated_by = :actor,
                       version = version + 1
                 where id = :id and result is null and deleted_at is null
                """).param("id", attemptId).param("now", Timestamp.from(now)).param("actor", actor).update();
        return true;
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

    // ---- Push checks before the send (slice C, T-C4, design 5.4 step 2)

    /** AC-10.3: of these Deliveries, the HELD pushes whose Inbox item was read meanwhile. */
    public java.util.Set<UUID> heldPushesAlreadyRead(java.util.Collection<UUID> deliveryIds) {
        if (deliveryIds.isEmpty()) {
            return java.util.Set.of();
        }
        return new java.util.HashSet<>(jdbc.sql("""
                select d.id from delivery d join inbox_item i on i.notification_id = d.notification_id
                 where d.id in (:ids) and d.channel = 'PUSH' and d.status = 'HELD' and i.read_at is not null
                """).param("ids", deliveryIds).query(UUID.class).list());
    }

    /** AC-10.4: Normal pushes Sent to each of these members since the time (index ix_delivery_push_hour); members without any are absent. */
    public java.util.Map<UUID, Integer> normalPushesSentSince(java.util.Collection<UUID> members, Instant since) {
        java.util.Map<UUID, Integer> out = new java.util.HashMap<>();
        if (members.isEmpty()) {
            return out;
        }
        jdbc.sql("""
                select recipient_member_id, count(*) as n from delivery
                 where recipient_member_id in (:members) and channel = 'PUSH' and status = 'SENT' and priority = 'NORMAL' and sent_at > :since
                 group by recipient_member_id
                """).param("members", members).param("since", Timestamp.from(since))
                .query((rs, i) -> out.put(rs.getObject("recipient_member_id", UUID.class), rs.getInt("n"))).list();
        return out;
    }
}
