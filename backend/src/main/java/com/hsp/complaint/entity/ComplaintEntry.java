package com.hsp.complaint.entity;

import com.hsp.common.entity.BaseEntity;
import com.hsp.common.web.RequestKeys;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.SQLRestriction;

/**
 * One thing that happened to a complaint (requirements 5.2, 5.4, V25): a step, a comment or an internal note. An entry is never changed, except that its
 * text can be taken away. The audience comes from the kind.
 */
@Entity
@Table(name = "complaint_entry")
@SQLRestriction("deleted_at IS NULL")
public class ComplaintEntry extends BaseEntity {

    @Column(name = "complaint_id", nullable = false, updatable = false)
    private UUID complaintId;

    @Enumerated(EnumType.STRING)
    @Column(name = "kind", nullable = false, updatable = false, length = 24)
    private EntryKind kind;

    @Enumerated(EnumType.STRING)
    @Column(name = "audience", nullable = false, updatable = false, length = 8)
    private EntryAudience audience;

    @Column(name = "happened_at", nullable = false, updatable = false)
    private Instant happenedAt;

    /** Null when HSP did it. */
    @Column(name = "actor_member_id", updatable = false)
    private UUID actorMemberId;

    @Enumerated(EnumType.STRING)
    @Column(name = "actor_side", nullable = false, updatable = false, length = 8)
    private ActorSide actorSide;

    @Column(name = "text", length = 1000)
    private String text;

    @Column(name = "text_removed_at")
    private Instant textRemovedAt;

    @Column(name = "round", nullable = false, updatable = false)
    private short round;

    @Enumerated(EnumType.STRING)
    @Column(name = "old_category", updatable = false, length = 30)
    private ComplaintCategory oldCategory;

    @Enumerated(EnumType.STRING)
    @Column(name = "new_category", updatable = false, length = 30)
    private ComplaintCategory newCategory;

    @Column(name = "assignee_member_id", updatable = false)
    private UUID assigneeMemberId;

    @Column(name = "solve_by", updatable = false)
    private Instant solveBy;

    @Column(name = "target_met", updatable = false)
    private Boolean targetMet;

    @Enumerated(EnumType.STRING)
    @Column(name = "removed_kind", updatable = false, length = 20)
    private RemovedKind removedKind;

    /** The entry a text or photo was taken away from. */
    @Column(name = "ref_entry_id", updatable = false)
    private UUID refEntryId;

    /** Why something was taken away; handlers only. */
    @Column(name = "reason", updatable = false, length = 200)
    private String reason;

    @Column(name = "removed_count", updatable = false)
    private Short removedCount;

    @Column(name = "request_key", updatable = false)
    private UUID requestKey;

    /** Of everything the request said. A random value from the moment its text is taken away (B-075). */
    @Column(name = "request_hash", length = 64)
    private String requestHash;

    protected ComplaintEntry() {}

    private ComplaintEntry(Complaint complaint, EntryKind kind, Instant at, UUID actor, ActorSide side) {
        this.complaintId = complaint.getId();
        this.kind = kind;
        this.audience = kind.audience();
        this.happenedAt = at;
        this.actorMemberId = actor;
        this.actorSide = side;
        this.round = (short) complaint.getRound();
    }

    /** The first entry of every complaint; the key of the form is on the complaint itself. */
    public static ComplaintEntry raised(Complaint complaint) {
        return new ComplaintEntry(complaint, EntryKind.RAISED, complaint.getRaisedAt(), complaint.getRaisedByMemberId(), ActorSide.RAISER);
    }

    /** A step, a comment or a note of a person. What the kind needs besides is added with the methods below, before it is stored. */
    public static ComplaintEntry by(Complaint complaint, EntryKind kind, Instant at, UUID actor, ActorSide side) {
        return new ComplaintEntry(complaint, kind, at, actor, side);
    }

    public ComplaintEntry text(String value) {
        text = value;
        return this;
    }

    public ComplaintEntry assignee(UUID member) {
        assigneeMemberId = member;
        return this;
    }

    public ComplaintEntry category(ComplaintCategory from, ComplaintCategory to) {
        oldCategory = from;
        newCategory = to;
        return this;
    }

    /** @param met null: the target of a new round, nobody knows yet */
    public ComplaintEntry target(Instant by, Boolean met) {
        solveBy = by;
        targetMet = met;
        return this;
    }

    /** "The same request twice is one step" (AC-8.9, AC-10.9). */
    public ComplaintEntry request(UUID key, String hash) {
        requestKey = key;
        requestHash = hash;
        return this;
    }

    /** @param entry the entry the text was in, null when it was in the complaint itself */
    public ComplaintEntry removed(RemovedKind what, UUID entry, String why) {
        removedKind = what;
        refEntryId = entry;
        reason = why;
        return this;
    }

    /** AC-15.5: how many photos HSP deleted. */
    public ComplaintEntry removedPhotos(int count) {
        removedCount = (short) count;
        return this;
    }

    /** For good (D-11); who, and why, is an entry of its own. */
    public void removeText(Instant at) {
        text = null;
        textRemovedAt = at;
        forgetRequest();
    }

    /**
     * The text this request brought is gone, here or on the complaint, so nothing that was made from it may stay (B-075). The key stays: the same request sent again is
     * "something else" and brings nothing back.
     */
    public void forgetRequest() {
        if (requestHash != null) {
            requestHash = RequestKeys.randomHash();
        }
    }

    public UUID getComplaintId() { return complaintId; }
    public EntryKind getKind() { return kind; }
    public EntryAudience getAudience() { return audience; }
    public Instant getHappenedAt() { return happenedAt; }
    public UUID getActorMemberId() { return actorMemberId; }
    public ActorSide getActorSide() { return actorSide; }
    public String getText() { return text; }
    public Instant getTextRemovedAt() { return textRemovedAt; }
    public int getRound() { return round; }
    public ComplaintCategory getOldCategory() { return oldCategory; }
    public ComplaintCategory getNewCategory() { return newCategory; }
    public UUID getAssigneeMemberId() { return assigneeMemberId; }
    public Instant getSolveBy() { return solveBy; }
    public Boolean getTargetMet() { return targetMet; }
    public RemovedKind getRemovedKind() { return removedKind; }
    public UUID getRefEntryId() { return refEntryId; }
    public String getReason() { return reason; }
    public Integer getRemovedCount() { return removedCount == null ? null : removedCount.intValue(); }
    public UUID getRequestKey() { return requestKey; }
    public String getRequestHash() { return requestHash; }

    /** The id only: no text, name or place may end up in a log (design 5.6). */
    @Override
    public String toString() {
        return "ComplaintEntry[" + getId() + "]";
    }
}
