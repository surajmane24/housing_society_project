package com.hsp.people.entity;

import com.hsp.common.entity.BaseEntity;
import com.hsp.common.security.Role;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.SQLRestriction;
import org.hibernate.type.SqlTypes;

/**
 * The membership of one person in one society, with roles (BR-4, Q4). Scoped by {@code society_id}.
 *
 * <p>{@code first_login_at} and {@code last_login_at} are written by direct SQL without a version change
 * (design 5.5) and are read-only here, so a login never breaks an open edit form and an edit never undoes a login time.
 */
@Entity
@Table(name = "society_member")
@SQLRestriction("deleted_at IS NULL")
public class Member extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "person_id", nullable = false, updatable = false)
    private Person person;

    /**
     * Stored as a text array. A set of text, not of the enum: with an enum element type PostgreSQL cannot compare
     * {@code varchar[]} with {@code smallint[]} (design section 4). {@link #getRoles()} gives the enum values.
     */
    @JdbcTypeCode(SqlTypes.ARRAY)
    @Column(name = "roles", nullable = false, columnDefinition = "varchar(32)[]")
    private Set<String> roles = new HashSet<>();

    /** ADR-009: false for every person of F-002 (roles by hand until the first link); the link code sets it to true. */
    @Column(name = "roles_follow_links", nullable = false)
    private boolean rolesFollowLinks;

    @Column(name = "flat_label", length = 30)
    private String flatLabel;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private MemberStatus status;

    @Column(name = "invited_by")
    private UUID invitedBy;

    @Column(name = "invited_at", nullable = false)
    private Instant invitedAt;

    @Column(name = "invite_expires_at")
    private Instant inviteExpiresAt;

    @Column(name = "activated_at")
    private Instant activatedAt;

    @Column(name = "first_login_at", insertable = false, updatable = false)
    private Instant firstLoginAt;

    @Column(name = "last_login_at", insertable = false, updatable = false)
    private Instant lastLoginAt;

    protected Member() {}

    public Member(Person person, Set<Role> roles, String flatLabel, MemberStatus status, UUID invitedBy,
            Instant invitedAt, Instant inviteExpiresAt) {
        this.person = person;
        setRoles(roles);
        this.flatLabel = flatLabel;
        this.status = status;
        this.invitedBy = invitedBy;
        this.invitedAt = invitedAt;
        this.inviteExpiresAt = inviteExpiresAt;
    }

    public Person getPerson() {
        return person;
    }

    public UUID getPersonId() {
        return person.getId();
    }

    public Set<Role> getRoles() {
        Set<Role> out = EnumSet.noneOf(Role.class);
        roles.forEach(r -> out.add(Role.valueOf(r)));
        return out;
    }

    public void setRoles(Set<Role> newRoles) {
        this.roles = newRoles.stream().map(Role::name).collect(Collectors.toCollection(HashSet::new));
    }

    public boolean hasRole(Role role) {
        return roles.contains(role.name());
    }

    public boolean isRolesFollowLinks() {
        return rolesFollowLinks;
    }

    public void setRolesFollowLinks(boolean rolesFollowLinks) {
        this.rolesFollowLinks = rolesFollowLinks;
    }

    public String getFlatLabel() {
        return flatLabel;
    }

    public void setFlatLabel(String flatLabel) {
        this.flatLabel = flatLabel;
    }

    public MemberStatus getStatus() {
        return status;
    }

    public void setStatus(MemberStatus status) {
        this.status = status;
    }

    public UUID getInvitedBy() {
        return invitedBy;
    }

    public Instant getInvitedAt() {
        return invitedAt;
    }

    public Instant getInviteExpiresAt() {
        return inviteExpiresAt;
    }

    public void setInviteExpiresAt(Instant inviteExpiresAt) {
        this.inviteExpiresAt = inviteExpiresAt;
    }

    public Instant getActivatedAt() {
        return activatedAt;
    }

    public void setActivatedAt(Instant activatedAt) {
        this.activatedAt = activatedAt;
    }

    public Instant getFirstLoginAt() {
        return firstLoginAt;
    }

    public Instant getLastLoginAt() {
        return lastLoginAt;
    }
}
