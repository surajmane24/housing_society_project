package com.hsp.flat.repository;

import com.hsp.common.entity.HspRepository;
import com.hsp.flat.entity.Flat;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;

/** Flats of the society of the request. */
public interface FlatRepository extends HspRepository<Flat, UUID> {

    /** How many flats (not deleted) a wing has: a wing with flats cannot be deleted (AC-3.4). */
    long countByWing_Id(UUID wingId);

    /**
     * The flat list (F-003 design 3.3, 5.6). Empty text stands for "no filter" and {@code wingId} equals {@code noWing} for "any
     * wing" (no null parameters, so PostgreSQL always knows the type). {@code pattern} is {@code %text%} in lower case with the
     * characters of LIKE escaped; it matches the label with and without the dash.
     */
    @Query("""
            select f from Flat f join f.wing w
            where (:wingId = :noWing or w.id = :wingId)
              and (:type = '' or cast(f.type as String) = :type)
              and (:use = '' or cast(f.use as String) = :use)
              and (:text = '' or lower(concat(w.code, '-', f.number)) like :pattern escape '\\'
                   or lower(concat(w.code, f.number)) like :pattern escape '\\')
            """)
    Page<Flat> search(UUID wingId, UUID noWing, String type, String use, String text, String pattern, Pageable pageable);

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
    @Query("select f.wing.id, count(f) from Flat f where f.wing.id in :wingIds group by f.wing.id")
    List<Object[]> countPerWing(Collection<UUID> wingIds);
}
