package com.hsp.complaint.store;

import com.hsp.common.audit.AuditLog;
import com.hsp.common.storage.FileKind;
import com.hsp.common.tenancy.SocietyContext;
import com.hsp.complaint.entity.EntryAudience;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.Instant;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * The direct SQL of the complaint module (ADR-007 list): the counter is no entity, because its row must be locked and raised in one statement; and the insert of a
 * photo, whose id is that of the stored file while an entity always gets a new one.
 */
@Component
public class ComplaintStore {

    /** @param entry the comment or note, null for a photo of the complaint itself */
    public record PhotoRow(UUID fileId, UUID complaint, UUID entry, EntryAudience audience, int position, FileKind kind, UUID uploadedBy, Instant at) {}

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
}
