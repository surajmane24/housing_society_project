package com.hsp.people.repository;

import com.hsp.common.entity.HspRepository;
import com.hsp.people.entity.Member;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

/**
 * Members of the current society (the society filter of {@code @TenantId} applies to every method). The person is
 * reached through the join {@code m.person}: no query here starts from the person table (build rule, ADR-007).
 */
public interface MemberRepository extends HspRepository<Member, UUID> {

    /**
     * The people list (AC-6.1). Empty text stands for "no filter" (no null parameters, so PostgreSQL always knows the
     * type): {@code status} is the stored status or empty, {@code expired} is 0 (any), 1 (invite past its end) or 2
     * (not past its end), {@code role} a role name or empty. The caller builds the patterns (lower case, {@code %}
     * and {@code _} escaped with a backslash); {@code mobilePattern} is empty when the number must not be searched.
     */
    @Query("""
            select m from Member m join m.person p
            where (:status = '' or cast(m.status as String) = :status)
              and (:expired = 0 or (:expired = 1 and m.inviteExpiresAt <= :now)
                   or (:expired = 2 and (m.inviteExpiresAt is null or m.inviteExpiresAt > :now)))
              and (:role = '' or array_contains(m.roles, :role))
              and (:text = '' or lower(p.name) like :namePattern escape '\\'
                   or lower(coalesce(m.flatLabel, '')) like :namePattern escape '\\'
                   or (:mobilePattern <> '' and p.mobile like :mobilePattern))
            """)
    Page<Member> search(String status, int expired, Instant now, String role, String text, String namePattern,
            String mobilePattern, Pageable pageable);

    /** Active Society Admins, for the rule that one must remain (BR-11). */
    @Query("select count(m) from Member m where m.status = com.hsp.people.entity.MemberStatus.ACTIVE and array_contains(m.roles, :role) and m.id <> :except")
    long countActiveWithRoleExcept(String role, UUID except);

    /** Loads the member and raises its version now, so a change of the person alone (name, number) is a change of the member. */
    @Lock(LockModeType.PESSIMISTIC_FORCE_INCREMENT)
    Optional<Member> findForUpdateById(UUID id);
}
