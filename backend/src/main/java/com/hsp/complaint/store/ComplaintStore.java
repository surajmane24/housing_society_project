package com.hsp.complaint.store;

import com.hsp.common.audit.AuditLog;
import com.hsp.common.storage.FileKind;
import com.hsp.common.tenancy.SocietyContext;
import com.hsp.complaint.entity.ComplaintCategory;
import com.hsp.complaint.entity.EntryAudience;
import com.hsp.complaint.entity.ReminderKind;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * The direct SQL of the complaint module (ADR-007 list): the counter is no entity, because its row must be locked and raised in one statement; and the insert of a
 * photo, whose id is that of the stored file while an entity always gets a new one. And the work of the clock (design 8.1): rows are taken with
 * {@code FOR UPDATE SKIP LOCKED}, so two servers never wait for each other, and a reminder is one {@code INSERT ... ON CONFLICT DO NOTHING}.
 */
@Component
public class ComplaintStore {

    /** @param entry the comment or note, null for a photo of the complaint itself */
    public record PhotoRow(UUID fileId, UUID complaint, UUID entry, EntryAudience audience, int position, FileKind kind, UUID uploadedBy, Instant at) {}

    /** @param target the moment the reminder is about */
    public record Due(UUID complaint, long number, ComplaintCategory category, Instant target) {}

    private static final String NOT_REMINDED = " and not exists (select from complaint_reminder r where r.complaint_id = c.id and r.kind = '%s' and r.target_at = c.solve_by)";
    private static final RowMapper<Due> DUE = (rs, i) -> new Due(rs.getObject("id", UUID.class), rs.getLong("number"), ComplaintCategory.valueOf(rs.getString("category")),
            rs.getTimestamp("target").toInstant());

    private final JdbcClient jdbc;

    public ComplaintStore(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * The next complaint number of the society, from 1. Other complaints of the society wait here until this transaction ends, so take it as late as possible; a
     * rolled back transaction gives its number back.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public long nextNumber() {
        return jdbc.sql("""
                insert into complaint_counter (society_id, last_number) values (:society, 1)
                on conflict (society_id) do update set last_number = complaint_counter.last_number + 1
                returning last_number""").param("society", SocietyContext.require()).query(Long.class).single();
    }

    /** After the file was attached and the complaint, and the entry, were stored. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void addPhoto(PhotoRow p) {
        jdbc.sql("""
                insert into complaint_photo (id, society_id, created_at, created_by, updated_at, updated_by, version, complaint_id, entry_id, audience, position, kind, uploaded_by_member_id)
                values (:id, :society, :at, :actor, :at, :actor, 0, :complaint, :entry, :audience, :position, :kind, :uploadedBy)""")
                .param("id", p.fileId()).param("society", SocietyContext.require()).param("at", Timestamp.from(p.at())).param("actor", AuditLog.currentActor()).param("complaint", p.complaint())
                .param("entry", p.entry(), Types.OTHER).param("audience", p.audience().name()).param("position", p.position()).param("kind", p.kind().name()).param("uploadedBy", p.uploadedBy())
                .update();
    }

    // ---- the clock

    /** ADR-012 X-12: over all societies, ids only; for {@code ComplaintClockJob}. */
    @Transactional(readOnly = true)
    public List<UUID> societiesWithWork() {
        return jdbc.sql("select id from hsp_rls.societies_with_complaint_work() as t(id)").query(UUID.class).list();
    }

    /** Resolved at this moment or before, not taken by anybody else at this moment. */
    @Transactional(propagation = Propagation.MANDATORY)
    public List<UUID> lockResolvedUntil(Instant moment, UUID after, int limit) {
        return jdbc.sql("select id from complaint where status = 'RESOLVED' and resolved_at <= :moment and id > :after order by id limit :limit for update skip locked")
                .param("moment", Timestamp.from(moment)).param("after", after).param("limit", limit).query(UUID.class).list();
    }

    /** Closed before this moment, with photos that are still there. */
    @Transactional(propagation = Propagation.MANDATORY)
    public List<UUID> lockWithPhotosClosedBefore(Instant moment, UUID after, int limit) {
        return jdbc.sql("select id from complaint where status = 'CLOSED' and photo_count > 0 and closed_at < :moment and id > :after order by id limit :limit for update skip locked")
                .param("moment", Timestamp.from(moment)).param("after", after).param("limit", limit).query(UUID.class).list();
    }

    /** "Answer by" is over, nobody answered, and it was never said before: once per complaint, whatever its category was then (AC-13.8). */
    @Transactional(propagation = Propagation.MANDATORY)
    public List<Due> lockUnanswered(Instant now, UUID after, int limit) {
        return due("answer_by", "c.status = 'OPEN' and c.first_answer_at is null and c.answer_by < :now and not exists (select from complaint_reminder r where r.complaint_id = c.id and r.kind = 'ANSWER_DUE')",
                after, limit).param("now", Timestamp.from(now)).query(DUE).list();
    }

    /** @param before what is due before this moment is due tomorrow at the latest */
    @Transactional(propagation = Propagation.MANDATORY)
    public List<Due> lockDueTomorrow(Set<ComplaintCategory> categories, Instant now, Instant before, UUID after, int limit) {
        return due("solve_by", "c.status in ('OPEN', 'IN_PROGRESS') and c.category in (:categories) and c.solve_by > :now and c.solve_by < :before" + NOT_REMINDED.formatted("DUE_TOMORROW"), after, limit)
                .param("categories", categories.stream().map(Enum::name).toList()).param("now", Timestamp.from(now)).param("before", Timestamp.from(before)).query(DUE).list();
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public List<Due> lockPastTarget(Instant now, UUID after, int limit) {
        return due("solve_by", "c.status in ('OPEN', 'IN_PROGRESS') and c.solve_by < :now" + NOT_REMINDED.formatted("PAST_TARGET"), after, limit).param("now", Timestamp.from(now)).query(DUE).list();
    }

    /** @param target the column with the moment */
    private JdbcClient.StatementSpec due(String target, String when, UUID after, int limit) {
        return jdbc.sql("select c.id, c.number, c.category, c." + target + " as target from complaint c where " + when
                + " and c.id > :after order by c.id limit :limit for update skip locked").param("after", after).param("limit", limit);
    }

    /**
     * Marks them as reminded, for the target each has now; the caller holds their rows. Another server may have done it between the claim and now (it holds no row
     * any more, and its insert changed no complaint), so only those that come back may be told about.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public Set<UUID> addReminders(ReminderKind kind, List<UUID> complaints, Instant at) {
        String target = kind == ReminderKind.ANSWER_DUE ? "answer_by" : "solve_by";
        return new HashSet<>(jdbc.sql("insert into complaint_reminder (id, society_id, created_at, created_by, updated_at, updated_by, version, complaint_id, kind, target_at)"
                + " select gen_random_uuid(), c.society_id, :at, :actor, :at, :actor, 0, c.id, :kind, c." + target + " from complaint c where c.id in (:complaints)"
                + " and (:kind <> 'ANSWER_DUE' or not exists (select from complaint_reminder r where r.complaint_id = c.id and r.kind = 'ANSWER_DUE'))"
                + " on conflict do nothing returning complaint_id").param("at", Timestamp.from(at)).param("actor", AuditLog.currentActor()).param("kind", kind.name())
                .param("complaints", complaints).query(UUID.class).list());
    }
}
