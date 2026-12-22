package com.hsp.flat.repository;

import org.springframework.transaction.annotation.Transactional;
import com.hsp.common.entity.HspRepository;
import com.hsp.flat.entity.FlatLink;
import com.hsp.flat.entity.LinkRelation;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;

/**
 * Links of the society of the request. The write methods ({@code save*}, {@code delete*}, {@code forceIncrementVersion}) are
 * called only by {@code LinkCommandService}, so the role sync and the audit row of a link always run (build rule G-F3-3).
 */
@Transactional(readOnly = true)
public interface FlatLinkRepository extends HspRepository<FlatLink, UUID> {

    /** The relations of the current links of one person, to compute his resident roles (BR-8). */
    @Query("select l.relation from FlatLink l where l.member.id = :memberId and l.movedOutOn is null")
    List<LinkRelation> currentRelationsOf(UUID memberId);

    /** Member id, wing code and flat number of the current links of some people: the labels of their flats. */
    @Query("select l.member.id, w.code, f.number from FlatLink l join l.flat f join f.wing w where l.member.id in :memberIds and l.movedOutOn is null")
    List<Object[]> currentLabelsOf(Collection<UUID> memberIds);

    /** Current links of a flat. */
    @Query("select l from FlatLink l where l.flat.id = :flatId and l.movedOutOn is null")
    List<FlatLink> findCurrentOfFlat(UUID flatId);

    /** Current links of a page of flats. */
    @Query("select l from FlatLink l where l.flat.id in :flatIds and l.movedOutOn is null")
    List<FlatLink> findCurrentOfFlats(Collection<UUID> flatIds);

    /** Current links of one person (My flat). */
    @Query("select l from FlatLink l where l.member.id = :memberId and l.movedOutOn is null")
    List<FlatLink> findCurrentOfMember(UUID memberId);

    /**
     * F-010 BUG-7 (AC-1.6): the current links of these flats from the link table alone (no join, so no plan depends on statistics of
     * a freshly loaded flat table); the caller keeps only links of live flats ({@code FlatRepository.findLiveIds}).
     */
    @Query("select l from FlatLink l where l.flatId in :flatIds and l.movedOutOn is null")
    List<FlatLink> findCurrentOfFlatIds(Collection<UUID> flatIds);

    /**
     * F-010 BUG-7 (AC-1.6): the current links of these relations of many members from the link table alone, as plain rows with the
     * flat and tenancy ids; the caller adds the labels of live flats and the tenancy dates with one query each.
     */
    @Query("select l.memberId as memberId, l.flatId as flatId, l.relation as relation, l.movedInOn as movedInOn, l.tenancyId as tenancyId "
            + "from FlatLink l where l.memberId in :memberIds and l.movedOutOn is null and l.relation in :relations")
    List<MemberLinkRow> findCurrentLinkRowsOfMembers(Collection<UUID> memberIds, Collection<com.hsp.flat.entity.LinkRelation> relations);

    interface MemberLinkRow {
        UUID getMemberId();

        UUID getFlatId();

        com.hsp.flat.entity.LinkRelation getRelation();

        java.time.LocalDate getMovedInOn();

        UUID getTenancyId();
    }

    /**
     * F-010 SEC-7 (T-END): the current links between some flats and some members, as plain rows, in one query per claimed batch of
     * Deliveries (the caller matches each Delivery by its own flat and member, so rows of other pairs are never used).
     */
    @Query("select l.flat.id as flatId, l.memberId as memberId, l.relation as relation from FlatLink l "
            + "where l.flat.id in :flatIds and l.memberId in :memberIds and l.movedOutOn is null")
    List<CurrentLinkRow> findCurrentLinksBetween(java.util.Collection<UUID> flatIds, java.util.Collection<UUID> memberIds);

    interface CurrentLinkRow {
        UUID getFlatId();

        UUID getMemberId();

        com.hsp.flat.entity.LinkRelation getRelation();
    }

    /** Ended links of a flat, newest move-out first (AC-8.1). */
    @Query("select l from FlatLink l where l.flat.id = :flatId and l.movedOutOn is not null")
    Page<FlatLink> findEndedOfFlat(UUID flatId, Pageable pageable);

    /** All links of a flat that belong to one tenancy, current ones first is decided by the caller. */
    List<FlatLink> findByTenancy_Id(UUID tenancyId);

    /** True when a link exists for the flat, current or ended (a link removed by mistake is soft-deleted and does not count). */
    boolean existsByFlat_Id(UUID flatId);

    /** Current and ended links of one person (person details, AC-8.4). */
    @Query("select l from FlatLink l where l.member.id = :memberId")
    List<FlatLink> findAllOfMember(UUID memberId);
}
