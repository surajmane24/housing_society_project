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
        return inChunks(rows, INSERT_MANY, List.of(
                column("uuid", RequestRow::id),
                column("uuid", RequestRow::societyId),
                column("timestamptz", r -> moment(r.at())),
                column("text", RequestRow::actor),
                column("text", RequestRow::type),
                column("text", RequestRow::key),
                column("text", r -> r.priority().name()),
                column("text", RequestRow::sourceKind),
                column("uuid", RequestRow::sourceId),
                column("uuid", RequestRow::flatId),
                column("text", RequestRow::ruleJson),
                column("text", RequestRow::valuesJson),
                column("boolean", RequestRow::transientValues),
                column("timestamptz", r -> moment(r.notBefore())),
                column("uuid", RequestRow::requestedBy)));
    }

    /** One array parameter of an {@code unnest} insert: the SQL element type and how to read it from a row. */
    private record Column<T>(String sqlType, java.util.function.Function<T, Object> value) {}

    private static <T> Column<T> column(String sqlType, java.util.function.Function<T, Object> value) {
        return new Column<>(sqlType, value);
    }

    /**
     * A time as text with its zone ({@code 2026-12-26T18:30:00Z}); null stays null. The driver sends an array as text, and a {@code Timestamp}
     * has no zone there: the server then read it in the zone the connection was opened with, which is wrong when that is not the zone of the JVM
     * (B-080; never the case on a running server).
     */
    private static String moment(Instant at) {
        return at == null ? null : at.toString();
    }

    /**
     * Runs an {@code insert ... select from unnest(?, ?, ...)} once per {@value #CHUNK} rows, one array per column in the order of the
     * statement's parameters; the number of rows inserted. One round trip per chunk instead of one per row (D-16, BUG-6).
     */
    private <T> int inChunks(List<T> rows, String sql, List<Column<T>> columns) {
        int inserted = 0;
        for (int from = 0; from < rows.size(); from += CHUNK) {
            List<T> part = rows.subList(from, Math.min(rows.size(), from + CHUNK));
            inserted += named.getJdbcTemplate().execute((java.sql.Connection c) -> {
                try (java.sql.PreparedStatement ps = c.prepareStatement(sql)) {
                    for (int i = 0; i < columns.size(); i++) {
                        Column<T> col = columns.get(i);
                        ps.setArray(i + 1, c.createArrayOf(col.sqlType(), part.stream().map(col.value()).toArray()));
                    }
                    return ps.executeUpdate();
                }
            });
        }
        return inserted;
    }

    // ---- expansion (design 5.2 step 4.5): the rows of Notifications, Inbox items and Deliveries, written together (BUG-6)

    /** One Notification as the expansion makes it (the columns {@code Notification} maps; version 0, updated = created). */
    public record NotificationRow(UUID id, UUID societyId, Instant at, String actor, UUID requestId, String type, String category,
            Priority priority, UUID recipientMemberId, UUID flatId, String sourceKind, UUID sourceId, String language, String title,
            String body, String audienceRelations) {}

    /** One Inbox item: the copy of its Notification's texts, unread. */
    public record InboxRow(UUID id, UUID societyId, Instant at, String actor, UUID notificationId, UUID recipientMemberId, String type,
            String category, UUID flatId, String sourceKind, UUID sourceId, String title, String body, String audienceRelations) {}

    /** One Delivery at creation: waiting ({@code nextAttemptAt}) or skipped ({@code reason}, {@code finishedAt}); no attempt yet. */
    public record DeliveryRow(UUID id, UUID societyId, Instant at, String actor, UUID notificationId, UUID recipientMemberId,
            Channel channel, Priority priority, com.hsp.notification.api.DeliveryStatus status, DeliveryReason reason, String title,
            String body, Instant nextAttemptAt, Instant finishedAt) {}

    /** The rows of one or more expanded requests, collected in memory and written by {@link #insertExpansion} in one go. */
    public static final class ExpansionRows {
        private final List<NotificationRow> notifications = new ArrayList<>();
        private final List<InboxRow> inbox = new ArrayList<>();
        private final List<DeliveryRow> deliveries = new ArrayList<>();

        public void add(NotificationRow row) {
            notifications.add(row);
        }

        public void add(InboxRow row) {
            inbox.add(row);
        }

        public void add(DeliveryRow row) {
            deliveries.add(row);
        }
    }

    private static final String INSERT_NOTIFICATIONS = """
            insert into notification (id, society_id, created_at, created_by, updated_at, updated_by, version, request_id, type, category,
                priority, recipient_member_id, flat_id, source_kind, source_id, language, title, body, audience_relations)
            select r.id, r.society, r.at, r.actor, r.at, r.actor, 0, r.request, r.type, r.category, r.priority, r.member, r.flat,
                   r.source_kind, r.source_id, r.language, r.title, r.body, r.relations
              from unnest(?::uuid[], ?::uuid[], ?::timestamptz[], ?::text[], ?::uuid[], ?::text[], ?::text[], ?::text[], ?::uuid[], ?::uuid[],
                          ?::text[], ?::uuid[], ?::text[], ?::text[], ?::text[], ?::text[])
                   as r(id, society, at, actor, request, type, category, priority, member, flat, source_kind, source_id, language, title, body,
                        relations)
            """;

    private static final String INSERT_INBOX = """
            insert into inbox_item (id, society_id, created_at, created_by, updated_at, updated_by, version, notification_id,
                recipient_member_id, type, category, flat_id, source_kind, source_id, title, body, audience_relations)
            select r.id, r.society, r.at, r.actor, r.at, r.actor, 0, r.notification, r.member, r.type, r.category, r.flat, r.source_kind,
                   r.source_id, r.title, r.body, r.relations
              from unnest(?::uuid[], ?::uuid[], ?::timestamptz[], ?::text[], ?::uuid[], ?::uuid[], ?::text[], ?::text[], ?::uuid[], ?::text[],
                          ?::uuid[], ?::text[], ?::text[], ?::text[])
                   as r(id, society, at, actor, notification, member, type, category, flat, source_kind, source_id, title, body, relations)
            """;

    private static final String INSERT_DELIVERIES = """
            insert into delivery (id, society_id, created_at, created_by, updated_at, updated_by, version, notification_id,
                recipient_member_id, channel, priority, status, reason, title, body, next_attempt_at, attempt_count, finished_at)
            select r.id, r.society, r.at, r.actor, r.at, r.actor, 0, r.notification, r.member, r.channel, r.priority, r.status, r.reason,
                   r.title, r.body, r.next_attempt_at, 0, r.finished_at
              from unnest(?::uuid[], ?::uuid[], ?::timestamptz[], ?::text[], ?::uuid[], ?::uuid[], ?::text[], ?::text[], ?::text[], ?::text[],
                          ?::text[], ?::text[], ?::timestamptz[], ?::timestamptz[])
                   as r(id, society, at, actor, notification, member, channel, priority, status, reason, title, body, next_attempt_at,
                        finished_at)
            """;

    /**
     * BUG-6 (AC-1.6): writes the collected rows with one statement per table and {@value #CHUNK} rows, Notifications first (the Inbox
     * items and Deliveries point at them), in the caller's transaction and society (row-level security as for every insert here). The
     * columns are those the entities wrote before; nothing is read back.
     */
    public void insertExpansion(ExpansionRows rows) {
        inChunks(rows.notifications, INSERT_NOTIFICATIONS, List.of(
                column("uuid", NotificationRow::id),
                column("uuid", NotificationRow::societyId),
                column("timestamptz", r -> moment(r.at())),
                column("text", NotificationRow::actor),
                column("uuid", NotificationRow::requestId),
                column("text", NotificationRow::type),
                column("text", NotificationRow::category),
                column("text", r -> r.priority().name()),
                column("uuid", NotificationRow::recipientMemberId),
                column("uuid", NotificationRow::flatId),
                column("text", NotificationRow::sourceKind),
                column("uuid", NotificationRow::sourceId),
                column("text", NotificationRow::language),
                column("text", NotificationRow::title),
                column("text", NotificationRow::body),
                column("text", NotificationRow::audienceRelations)));
        inChunks(rows.inbox, INSERT_INBOX, List.of(
                column("uuid", InboxRow::id),
                column("uuid", InboxRow::societyId),
                column("timestamptz", r -> moment(r.at())),
                column("text", InboxRow::actor),
                column("uuid", InboxRow::notificationId),
                column("uuid", InboxRow::recipientMemberId),
                column("text", InboxRow::type),
                column("text", InboxRow::category),
                column("uuid", InboxRow::flatId),
                column("text", InboxRow::sourceKind),
                column("uuid", InboxRow::sourceId),
                column("text", InboxRow::title),
                column("text", InboxRow::body),
                column("text", InboxRow::audienceRelations)));
        inChunks(rows.deliveries, INSERT_DELIVERIES, List.of(
                column("uuid", DeliveryRow::id),
                column("uuid", DeliveryRow::societyId),
                column("timestamptz", r -> moment(r.at())),
                column("text", DeliveryRow::actor),
                column("uuid", DeliveryRow::notificationId),
                column("uuid", DeliveryRow::recipientMemberId),
                column("text", r -> r.channel().name()),
                column("text", r -> r.priority().name()),
                column("text", r -> r.status().name()),
                column("text", r -> r.reason() == null ? null : r.reason().name()),
                column("text", DeliveryRow::title),
                column("text", DeliveryRow::body),
                column("timestamptz", r -> moment(r.nextAttemptAt())),
                column("timestamptz", r -> moment(r.finishedAt()))));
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

    /** A message to a former mailbox ({@code held_mail}, B-091, B-112): the address it goes to, and when it was asked for. */
    public record HeldMail(String toAddress, Instant since) {

        /** Never the address (AC-18.3). */
        @Override
        public String toString() {
            return "HeldMail[since " + since + "]";
        }
    }

    /**
     * What the earlier tries of a Delivery that reached its Channel came to (B-114).
     *
     * @param sends how many there were. A try that ended before the Channel was asked is not one of them
     * @param reason why the last one of them did not send it; null without one
     */
    public record Earlier(int sends, DeliveryReason reason) {
        static final Earlier NONE = new Earlier(0, null);
    }

    /**
     * A claimed Delivery with what the sender needs (no token, and no address except that of a {@link HeldMail}), and its Notification's Category, flat and audience relations
     * (SEC-7: a Delivery of a relation-bound Category with a flat goes out only while its person still holds such a link to the flat), and
     * its Source (both null without one) and the key of its request for {@code SourceChecks}.
     */
    public record ClaimedDelivery(UUID id, UUID attemptId, UUID notificationId, UUID inboxItemId, UUID memberId, Channel channel,
            Priority priority, String type, String title, String body, int attemptCount, String category, UUID flatId, String audienceRelations,
            String sourceKind, UUID sourceId, String requestKey, HeldMail held, Earlier earlier) {

        /** Not held, and the first try. */
        public ClaimedDelivery(UUID id, UUID attemptId, UUID notificationId, UUID inboxItemId, UUID memberId, Channel channel, Priority priority,
                String type, String title, String body, int attemptCount, String category, UUID flatId, String audienceRelations, String sourceKind,
                UUID sourceId, String requestKey) {
            this(id, attemptId, notificationId, inboxItemId, memberId, channel, priority, type, title, body, attemptCount, category, flatId,
                    audienceRelations, sourceKind, sourceId, requestKey, null, Earlier.NONE);
        }

        /** Without the key of its request. */
        public ClaimedDelivery(UUID id, UUID attemptId, UUID notificationId, UUID inboxItemId, UUID memberId, Channel channel, Priority priority,
                String type, String title, String body, int attemptCount, String category, UUID flatId, String audienceRelations, String sourceKind,
                UUID sourceId) {
            this(id, attemptId, notificationId, inboxItemId, memberId, channel, priority, type, title, body, attemptCount, category, flatId,
                    audienceRelations, sourceKind, sourceId, null);
        }

        /** Of a Notification without a Source. */
        public ClaimedDelivery(UUID id, UUID attemptId, UUID notificationId, UUID inboxItemId, UUID memberId, Channel channel, Priority priority,
                String type, String title, String body, int attemptCount, String category, UUID flatId, String audienceRelations) {
            this(id, attemptId, notificationId, inboxItemId, memberId, channel, priority, type, title, body, attemptCount, category, flatId,
                    audienceRelations, null, null);
        }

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
        jdbc.sql("delete from held_mail where delivery_id in (:ids)").param("ids", ids).update();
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
        return claimOf(notificationId, false, now, leaseUntil, actor);
    }

    /** As {@link #claimDeliveriesOf}, but only what is due: one that another server put back to wait keeps waiting. */
    public List<ClaimedDelivery> claimDueDeliveriesOf(UUID notificationId, Instant now, Instant leaseUntil, String actor) {
        return claimOf(notificationId, true, now, leaseUntil, actor);
    }

    private List<ClaimedDelivery> claimOf(UUID notificationId, boolean dueOnly, Instant now, Instant leaseUntil, String actor) {
        List<UUID> ids = jdbc.sql("""
                select id from delivery
                 where notification_id = :notification and status in ('QUEUED', 'HELD') and claimed_until is null and deleted_at is null
                   and (not :dueOnly or next_attempt_at <= :now)
                 order by id
                 for update skip locked
                """).param("notification", notificationId).param("dueOnly", dueOnly).param("now", Timestamp.from(now)).query(UUID.class).list();
        return claim(ids, now, leaseUntil, actor);
    }

    private static final String INSERT_ATTEMPT = """
            insert into delivery_attempt (id, society_id, created_at, created_by, updated_at, updated_by, version, delivery_id, started_at)
            values (:id, :society, :now, :actor, :now, :actor, 0, :delivery, :now)
            """;

    private static MapSqlParameterSource attempt(UUID id, UUID society, UUID delivery, Instant now, String actor) {
        return new MapSqlParameterSource().addValue("id", id).addValue("society", society).addValue("delivery", delivery)
                .addValue("now", Timestamp.from(now)).addValue("actor", actor);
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
            attempts.add(attempt(attempt, society, id, now, actor));
        }
        named.batchUpdate(INSERT_ATTEMPT, attempts.toArray(SqlParameterSource[]::new));
        return jdbc.sql("""
                select d.id, d.notification_id, i.id as inbox_item_id, d.recipient_member_id, d.channel, d.priority, n.type, d.title, d.body,
                       d.attempt_count, n.category, n.flat_id, n.audience_relations, n.source_kind, n.source_id, r.request_key,
                       h.to_address, h.created_at as held_since,
                       (select count(*) from delivery_attempt a where a.delivery_id = d.id and a.result = 'TEMPORARY_FAILURE') as sends,
                       (select a.reason from delivery_attempt a where a.delivery_id = d.id and a.result = 'TEMPORARY_FAILURE'
                         order by a.started_at desc limit 1) as last_reason
                  from delivery d
                  join notification n on n.id = d.notification_id
                  join notification_request r on r.id = n.request_id
                  left join inbox_item i on i.notification_id = d.notification_id
                  left join held_mail h on h.delivery_id = d.id
                 where d.id in (:ids)
                 order by d.next_attempt_at, d.id
                """).param("ids", ids).query((rs, n) -> new ClaimedDelivery(rs.getObject("id", UUID.class),
                attemptOf.get(rs.getObject("id", UUID.class)), rs.getObject("notification_id", UUID.class),
                rs.getObject("inbox_item_id", UUID.class), rs.getObject("recipient_member_id", UUID.class),
                Channel.valueOf(rs.getString("channel")), Priority.valueOf(rs.getString("priority")), rs.getString("type"),
                rs.getString("title"), rs.getString("body"), rs.getInt("attempt_count"), rs.getString("category"),
                rs.getObject("flat_id", UUID.class), rs.getString("audience_relations"), rs.getString("source_kind"),
                rs.getObject("source_id", UUID.class), rs.getString("request_key"),
                rs.getString("to_address") == null ? null : new HeldMail(rs.getString("to_address"), rs.getTimestamp("held_since").toInstant()),
                new Earlier(rs.getInt("sends"), rs.getString("last_reason") == null ? null : DeliveryReason.valueOf(rs.getString("last_reason"))))).list();
    }

    // ---- messages to a former mailbox (B-091, B-112, V38)

    /**
     * B-112: keeps the address for the waiting Deliveries of one Notification, in the transaction that stored them, so that a server that stops loses
     * nothing. {@link #forgetHeldMail} removes it with the result. Returns how many wait; a Delivery that is over already gets no address.
     *
     * <p>B-113: with {@code sendAfter} later than {@code now} the place of the message is one of a later day. The Delivery waits for it, and the log says so with
     * an attempt "not sent" that does not count as a try.
     */
    public int keepAddress(UUID notificationId, String toAddress, Instant sendAfter, Instant now, String actor) {
        List<UUID> ids = jdbc.sql("select id from delivery where notification_id = :notification and status = 'QUEUED' and deleted_at is null")
                .param("notification", notificationId).query(UUID.class).list();
        UUID society = com.hsp.common.tenancy.SocietyContext.require();
        for (UUID id : ids) {
            jdbc.sql("insert into held_mail (id, society_id, delivery_id, to_address, send_after, created_at) values (:id, :society, :delivery, :to, :after, :now)")
                    .param("id", UUID.randomUUID()).param("society", society).param("delivery", id).param("to", toAddress)
                    .param("after", Timestamp.from(sendAfter)).param("now", Timestamp.from(now)).update();
            if (sendAfter.isAfter(now)) {
                jdbc.sql("update delivery set next_attempt_at = :after, updated_at = :now, updated_by = :actor, version = version + 1 where id = :id")
                        .param("id", id).param("after", Timestamp.from(sendAfter)).param("now", Timestamp.from(now)).param("actor", actor).update();
                UUID attempt = UUID.randomUUID();
                named.update(INSERT_ATTEMPT, attempt(attempt, society, id, now, actor));
                finishAttempt(attempt, "NOT_SENT", DeliveryReason.HELD_FOR_NEXT_DAY, now, actor);
            }
        }
        return ids.size();
    }

    /** The Delivery is over: its address is forgotten, in the transaction that records the result. */
    public void forgetHeldMail(UUID deliveryId) {
        jdbc.sql("delete from held_mail where delivery_id = :id").param("id", deliveryId).update();
    }

    /** Messages of all societies that could not go out for 3 days: Skipped, and the address is gone. Only caller: {@code NotificationCleanupJob}. */
    public int purgeHeldMail() {
        return jdbc.sql("select hsp_rls.purge_held_mail()").query(Integer.class).single();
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
        finishAttempt(attemptId, attemptResult, reason, now, actor);
        return true;
    }

    private void finishAttempt(UUID attemptId, String result, DeliveryReason reason, Instant now, String actor) {
        jdbc.sql("""
                update delivery_attempt set result = :result, reason = :reason, finished_at = :now,
                       updated_at = :now, updated_by = :actor, version = version + 1
                 where id = :id and result is null
                """).param("id", attemptId).param("result", result).param("reason", reason == null ? null : reason.name())
                .param("now", Timestamp.from(now)).param("actor", actor).update();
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
