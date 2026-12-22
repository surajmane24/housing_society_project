package com.hsp.flat.entity;

import com.hsp.common.entity.BaseEntity;
import com.hsp.people.entity.Member;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.LocalDate;
import java.util.UUID;
import org.hibernate.annotations.SQLRestriction;

/**
 * One person in one flat, from a date to a date (BR-4, BR-5). Current while {@code movedOutOn} is empty. A link removed "by
 * mistake" is soft-deleted. Written only by {@code LinkCommandService}, which also keeps the roles of the person in line
 * (ADR-009, build rule G-F3-3). The member is reached for ids and for the join of the flat search only; never the person.
 */
@Entity
@Table(name = "flat_link")
@SQLRestriction("deleted_at IS NULL")
public class FlatLink extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "flat_id", nullable = false, updatable = false)
    private Flat flat;

    /** Read-only view of the member for joins (the flat search); the column is written through {@code memberId}. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "member_id", insertable = false, updatable = false)
    private Member member;

    @Column(name = "member_id", nullable = false, updatable = false)
    private UUID memberId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "tenancy_id", updatable = false)
    private Tenancy tenancy;

    /**
     * Read-only copies of the flat and tenancy columns for queries of plain rows that must not join those tables (F-010 BUG-7: a
     * join planned on stale statistics after a bulk load scanned the whole society once per flat). Written through {@code flat} and
     * {@code tenancy}; only read in queries.
     */
    @Column(name = "flat_id", insertable = false, updatable = false)
    private UUID flatId;

    @Column(name = "tenancy_id", insertable = false, updatable = false)
    private UUID tenancyId;

    @Enumerated(EnumType.STRING)
    @Column(name = "relation", nullable = false, length = 10, updatable = false)
    private LinkRelation relation;

    @Enumerated(EnumType.STRING)
    @Column(name = "household", nullable = false, length = 10, updatable = false)
    private Household household;

    @Enumerated(EnumType.STRING)
    @Column(name = "family_relation", length = 20, updatable = false)
    private FamilyRelation familyRelation;

    @Column(name = "is_primary", nullable = false)
    private boolean primary;

    /** Empty for the links made by the upgrade of F-002 people (US-10): the screens show "before <creation date>". */
    @Column(name = "moved_in_on")
    private LocalDate movedInOn;

    @Column(name = "moved_out_on")
    private LocalDate movedOutOn;

    @Enumerated(EnumType.STRING)
    @Column(name = "end_reason", length = 20)
    private EndReason endReason;

    @Column(name = "added_by_member_id", updatable = false)
    private UUID addedByMemberId;

    protected FlatLink() {}

    public FlatLink(Flat flat, UUID memberId, Tenancy tenancy, LinkRelation relation, Household household, FamilyRelation familyRelation,
            boolean primary, LocalDate movedInOn, UUID addedByMemberId) {
        this.flat = flat;
        this.memberId = memberId;
        this.tenancy = tenancy;
        this.relation = relation;
        this.household = household;
        this.familyRelation = familyRelation;
        this.primary = primary;
        this.movedInOn = movedInOn;
        this.addedByMemberId = addedByMemberId;
    }

    public Flat getFlat() {
        return flat;
    }

    public UUID getMemberId() {
        return memberId;
    }

    public Tenancy getTenancy() {
        return tenancy;
    }

    public LinkRelation getRelation() {
        return relation;
    }

    public Household getHousehold() {
        return household;
    }

    public FamilyRelation getFamilyRelation() {
        return familyRelation;
    }

    public boolean isPrimary() {
        return primary;
    }

    public void setPrimary(boolean primary) {
        this.primary = primary;
    }

    public LocalDate getMovedInOn() {
        return movedInOn;
    }

    public void setMovedInOn(LocalDate movedInOn) {
        this.movedInOn = movedInOn;
    }

    public LocalDate getMovedOutOn() {
        return movedOutOn;
    }

    public EndReason getEndReason() {
        return endReason;
    }

    public UUID getAddedByMemberId() {
        return addedByMemberId;
    }

    public boolean isCurrent() {
        return movedOutOn == null;
    }

    /** Ends the link on a date. The primary flag stays as history; the unique index covers current links only. */
    public void end(LocalDate date, EndReason reason) {
        this.movedOutOn = date;
        this.endReason = reason;
    }

    public void setMovedOutOn(LocalDate date) {
        this.movedOutOn = date;
    }
}
