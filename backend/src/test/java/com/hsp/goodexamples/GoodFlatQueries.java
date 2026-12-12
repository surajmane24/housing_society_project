package com.hsp.goodexamples;

import com.hsp.flat.entity.Flat;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;

/**
 * F-003 (lesson of S24-1): the queries of the flat list and of the wing counts, as the real {@code FlatRepository} has them,
 * so that every rule on query texts (words before a bracket, direct SQL, soft delete) is proven to let them through
 * ({@code GuardRailGoodExamplesTest}). Never created. The search by the name and the number of a person with a current link, the occupancy filter and the
 * occupied-flat count of a wing (T-23) are here too.
 */
public interface GoodFlatQueries {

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

    @Query("""
            select f.wing.id, count(f) from Flat f
            where f.wing.id in :wingIds
              and (exists (select t.id from Tenancy t where t.flat = f and t.movedOutOn is null)
                   or (f.ownerLivesHere = true and exists (select l.id from FlatLink l where l.flat = f
                       and l.relation = com.hsp.flat.entity.LinkRelation.OWNER and l.movedOutOn is null)))
            group by f.wing.id
            """)
    List<Object[]> countOccupiedPerWing(Collection<UUID> wingIds);

    @Query("select f from Flat f join fetch f.wing")
    List<Flat> findAllWithWing();

    @Query("select f.wing.id, count(f) from Flat f where f.wing.id in :wingIds group by f.wing.id")
    List<Object[]> countPerWing(Collection<UUID> wingIds);
}
