package com.hsp.goodexamples;

import com.hsp.people.entity.Member;
import java.util.List;
import org.springframework.data.jpa.repository.Query;

/**
 * SEC-24 (S24-1): ordinary queries of the people list and its reports, one for each standard Hibernate function that
 * {@code GuardRails.QUERY_WORDS_BEFORE_BRACKET} now allows, and the people list with search and role filter. Every rule on
 * query texts must let them through ({@code GuardRailGoodExamplesTest}). Never created. A function that a real slice-B
 * query needs and is not here costs one line in the list and in the design (never a silent exception).
 */
public interface GoodSliceBQueries {

    /** The people list: search over name, mobile and flat label, filter on one role, filter on status. */
    @Query("select m from Member m join m.person p where m.status = :status and array_contains(m.roles, :role) "
            + "and (lower(p.name) like lower(concat('%', :text, '%')) or p.mobile like concat('%', :text, '%') "
            + "or lower(coalesce(m.flatLabel, '')) like lower(concat('%', :text, '%')))")
    List<Member> list(String text, String role, String status);

    /** F-003 (T-24): the people list as the real MemberRepository has it: filter on linked / not linked, legacy label only for the not linked. */
    @Query("select m from Member m join m.person p where (:linked = 0 or (:linked = 1 and m.rolesFollowLinks = true) "
            + "or (:linked = 2 and m.rolesFollowLinks = false and (array_contains(m.roles, 'OWNER') or array_contains(m.roles, 'TENANT')))) "
            + "and (:text = '' or lower(p.name) like :pattern escape '\\\\' "
            + "or (m.rolesFollowLinks = false and lower(coalesce(m.flatLabel, '')) like :pattern escape '\\\\'))")
    List<Member> listLinked(int linked, String text, String pattern);

    @Query("select m from Member m where year(m.invitedAt) = :year and month(m.invitedAt) = :month and day(m.invitedAt) = :day")
    List<Member> invitedOn(int year, int month, int day);

    @Query("select m from Member m join m.person p where left(p.mobile, 2) = :prefix or position('-' in m.flatLabel) > 0")
    List<Member> byPrefix(String prefix);

    @Query("select m from Member m where truncate(extract(epoch from m.invitedAt), 0) > :since and greatest(m.invitedAt, m.activatedAt) > :limit")
    List<Member> recent(long since, java.time.Instant limit);

    @Query("select count(m) from Member m where array_length(m.roles) > 1 and id(m) is not null")
    long withManyRoles();

    @Query("select m.id, right(m.flatLabel, 3), least(m.invitedAt, m.activatedAt), trunc(m.invitedAt) from Member m "
            + "order by m.invitedAt desc, m.id")
    List<Object[]> report();

    @Query("select m from Member m where array_position(m.roles, :role) > 0 and local_date > m.inviteExpiresAt")
    List<Member> positions(String role);

    /** B-098: is the stored text a usable address? The pattern comes from {@code EmailAddress}. */
    @Query("select count(m) from Member m join m.person p where not regexp_like(trim(p.email), :format)")
    long countUnusable(String format);
}
