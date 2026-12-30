package com.hsp.people.repository;

import org.springframework.transaction.annotation.Transactional;
import com.hsp.common.entity.HspRepository;
import com.hsp.common.contact.EmailAddress;
import com.hsp.people.entity.Member;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;

/**
 * Members of the current society (the society filter of {@code @TenantId} applies to every method). The person is
 * reached through the join {@code m.person}: no query here starts from the person table (build rule, ADR-007).
 */
@Transactional(readOnly = true)
public interface MemberRepository extends HspRepository<Member, UUID> {

    /** The person has an address a mail can go to: the rule of {@code EmailAddress.parse}, as {@code EmailState.of} applies it (B-098). */
    String USABLE_EMAIL = "(p.email is not null and length(trim(p.email)) <= " + EmailAddress.MAX_LENGTH + " and regexp_like(trim(p.email), :emailFormat))";

    /**
     * The people list (AC-6.1). Empty text stands for "no filter" (no null parameters, so PostgreSQL always knows the
     * type): {@code status} is the stored status or empty, {@code expired} is 0 (any), 1 (invite past its end) or 2
     * (not past its end), {@code role} a role name or empty. The caller builds the patterns (lower case, {@code %}
     * and {@code _} escaped with a backslash); {@code mobilePattern} is empty when the number must not be searched. {@code linked} is 0
     * (any), 1 (roles follow the flat links) or 2 (a resident role set by hand, not linked yet: "Not linked to a flat", F-003 AC-10.5).
     * {@code emailState} is empty or a name of {@link com.hsp.people.entity.EmailState} (F-025 AC-7.5).
     * The old free flat label is searched only for people who are not linked (F-003 D-2).
     */
    @Query("""
            select m from Member m join m.person p
            where (:status = '' or cast(m.status as String) = :status)
              and (:linked = 0 or (:linked = 1 and m.rolesFollowLinks = true)
                   or (:linked = 2 and m.rolesFollowLinks = false and (array_contains(m.roles, 'OWNER') or array_contains(m.roles, 'TENANT')
                       or array_contains(m.roles, 'FAMILY_MEMBER'))))
              and (:expired = 0 or (:expired = 1 and m.inviteExpiresAt <= :now)
                   or (:expired = 2 and (m.inviteExpiresAt is null or m.inviteExpiresAt > :now)))
              and (:role = '' or array_contains(m.roles, :role))
              and (:emailState = '' or (:emailState = 'MISSING' and not """ + USABLE_EMAIL + """
)
                   or (:emailState = 'NOT_CONFIRMED' and p.emailConfirmedAt is null and """ + USABLE_EMAIL + """
)
                   or (:emailState = 'CONFIRMED' and p.emailConfirmedAt is not null and """ + USABLE_EMAIL + """
))
              and (:text = '' or lower(p.name) like :namePattern escape '\\'
                   or (m.rolesFollowLinks = false and lower(coalesce(m.flatLabel, '')) like :namePattern escape '\\')
                   or (:mobilePattern <> '' and p.mobile like :mobilePattern))
            """)
    Page<Member> search(String status, int linked, int expired, Instant now, String role, String emailState, String emailFormat, String text, String namePattern,
            String mobilePattern, Pageable pageable);

    /** F-025 AC-7.5: active or invited people of the society (invite not expired) without an address, or with one that cannot be used. */
    @Query("""
            select count(m) from Member m join m.person p
            where not """ + USABLE_EMAIL + """
 and (m.status = com.hsp.people.entity.MemberStatus.ACTIVE
              or (m.status = com.hsp.people.entity.MemberStatus.INVITED and (m.inviteExpiresAt is null or m.inviteExpiresAt > :now)))
            """)
    long countWithoutAddress(Instant now, String emailFormat);

    /** F-025 (LoginAddresses): the invited (also expired) and active members with one of these addresses ({@code EmailAddress.normalised()}), with their person. */
    @Query("""
            select m from Member m join fetch m.person p
            where lower(trim(p.email)) in :emails
              and m.status in (com.hsp.people.entity.MemberStatus.INVITED, com.hsp.people.entity.MemberStatus.ACTIVE)
            """)
    java.util.List<Member> findLiveByEmailIn(java.util.Collection<String> emails);

    /** Active Society Admins, for the rule that one must remain (BR-11). */
    @Query("select count(m) from Member m where m.status = com.hsp.people.entity.MemberStatus.ACTIVE and array_contains(m.roles, :role) and m.id <> :except")
    long countActiveWithRoleExcept(String role, UUID except);

    /** The membership of a person in this society, if any (the society filter hides every other). */
    Optional<Member> findByPerson_Id(UUID personId);

    /** The member of this society with this number (F-025, operator command). */
    Optional<Member> findByPerson_Mobile(String mobile);

    /** The members of this society for these people (a person of another society is not found). */
    java.util.List<Member> findByPerson_IdIn(java.util.Collection<UUID> personIds);

    /** F-010 (NotificationContacts): these members with their person, in one query. */
    @Query("select m from Member m join fetch m.person where m.id in :ids")
    java.util.List<Member> findWithPersonByIdIn(java.util.Collection<UUID> ids);

    /** F-010 (NotificationContacts): the Active members with this role, with their person. */
    @Query("select m from Member m join fetch m.person where m.status = com.hsp.people.entity.MemberStatus.ACTIVE and array_contains(m.roles, :role)")
    java.util.List<Member> findActiveWithRole(String role);

    /**
     * F-010 (NotificationContacts): members whose name matches a LIKE pattern built by the caller (lower case, escaped with a backslash).
     * Not a join: the database expects one match, and for a name that 6,000 residents have it read all members 6,000 times (4 to 5.5 s). So each name is read by the key of its member.
     */
    @Query("select m.id from Member m where (select lower(p.name) from Member x join x.person p where x.id = m.id) like :pattern escape '\\'")
    java.util.List<UUID> findIdsByNamePattern(String pattern, org.springframework.data.domain.Pageable limit);
}
