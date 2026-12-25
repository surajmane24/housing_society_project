package com.hsp.flat.repository;

import org.springframework.transaction.annotation.Transactional;
import com.hsp.common.entity.HspRepository;
import com.hsp.flat.entity.Flat;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;

/** Flats of the society of the request. */
@Transactional(readOnly = true)
public interface FlatRepository extends HspRepository<Flat, UUID> {

    /** How many flats (not deleted) a wing has: a wing with flats cannot be deleted (AC-3.4). */
    long countByWing_Id(UUID wingId);

    /**
     * The flat list (F-003 design 3.3, 5.6). Empty text stands for "no filter" and {@code wingId} equals {@code noWing} for "any
     * wing" (no null parameters, so PostgreSQL always knows the type). {@code pattern} is {@code %text%} in lower case with the
     * characters of LIKE escaped; it matches the label with and without the dash and the name of a person with a <b>current</b> link.
     * {@code mobilePattern} comes from {@code MobileSearch} (empty when the number must not be searched, SEC-26, E-17).
     * {@code occupancy} is empty or one of OWNER_OCCUPIED, RENTED, VACANT (BR-9).
     */
    @Query("""
            select f from Flat f join f.wing w
            where (:wingId = :noWing or w.id = :wingId)
              and (:type = '' or cast(f.type as String) = :type)
              and (:use = '' or cast(f.use as String) = :use)
              and (:occupancy = ''
                   or (:occupancy = 'RENTED' and exists (select t.id from Tenancy t where t.flat = f and t.movedOutOn is null))
                   or (:occupancy = 'OWNER_OCCUPIED' and f.ownerLivesHere = true
                       and not exists (select t.id from Tenancy t where t.flat = f and t.movedOutOn is null)
                       and exists (select l.id from FlatLink l where l.flat = f and l.relation = com.hsp.flat.entity.LinkRelation.OWNER and l.movedOutOn is null))
                   or (:occupancy = 'VACANT'
                       and not exists (select t.id from Tenancy t where t.flat = f and t.movedOutOn is null)
                       and not (f.ownerLivesHere = true and exists (select l.id from FlatLink l where l.flat = f
                                and l.relation = com.hsp.flat.entity.LinkRelation.OWNER and l.movedOutOn is null))))
              and (:text = '' or lower(concat(w.code, '-', f.number)) like :pattern escape '\\'
                   or lower(concat(w.code, f.number)) like :pattern escape '\\'
                   or exists (select l.id from FlatLink l join l.member m join m.person p where l.flat = f and l.movedOutOn is null
                       and (lower(p.name) like :pattern escape '\\' or (:mobilePattern <> '' and p.mobile like :mobilePattern))))
            """)
    Page<Flat> search(UUID wingId, UUID noWing, String type, String use, String occupancy, String text, String pattern, String mobilePattern,
            Pageable pageable);

    /**
     * Flats with people living in them, per wing (BR-9): a current tenancy, or an owner who lives there and a current owner link.
     */
    @Query("""
            select f.wing.id, count(f) from Flat f
            where f.wing.id in :wingIds
              and (exists (select t.id from Tenancy t where t.flat = f and t.movedOutOn is null)
                   or (f.ownerLivesHere = true and exists (select l.id from FlatLink l where l.flat = f
                       and l.relation = com.hsp.flat.entity.LinkRelation.OWNER and l.movedOutOn is null)))
            group by f.wing.id
            """)
    List<Object[]> countOccupiedPerWing(Collection<UUID> wingIds);

    /** Flat counts per wing for one page of wings: pairs of wing id and count. */
    /** Every flat of the society with its wing, for the matching of old flat labels (US-10). */
    @Query("select f from Flat f join fetch f.wing")
    List<Flat> findAllWithWing();

    @Query("select f.wing.id, count(f) from Flat f where f.wing.id in :wingIds group by f.wing.id")
    List<Object[]> countPerWing(Collection<UUID> wingIds);

    /** F-009: {@code pattern} in lower case, its LIKE characters escaped; the label with and without the dash, as in {@link #search}. */
    @Query("select f.id from Flat f join f.wing w where lower(concat(w.code, '-', f.number)) like :pattern escape '\\' or lower(concat(w.code, f.number)) like :pattern escape '\\'")
    List<UUID> findIdsByLabelPattern(String pattern);

    /** F-010 BUG-7: the live flats among these ids (one table, by id). */
    @Query("select f.id from Flat f where f.id in :ids")
    List<UUID> findLiveIds(Collection<UUID> ids);

    /** F-010 BUG-7: id, wing code and number of the live flats with a live wing among these ids (the flats are found by id; wings are few). */
    @Query("select f.id as id, w.code as wingCode, f.number as number from Flat f join f.wing w where f.id in :ids")
    List<FlatLabelRow> findLabelRows(Collection<UUID> ids);

    interface FlatLabelRow {
        UUID getId();

        String getWingCode();

        String getNumber();
    }
}
