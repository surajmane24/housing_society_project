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
 * ({@code GuardRailGoodExamplesTest}). Never created. A query that the households add later (search by the name of a person
 * with a current link) is added here in the same task.
 */
public interface GoodFlatQueries {

    @Query("""
            select f from Flat f join f.wing w
            where (:wingId = :noWing or w.id = :wingId)
              and (:type = '' or cast(f.type as String) = :type)
              and (:use = '' or cast(f.use as String) = :use)
              and (:text = '' or lower(concat(w.code, '-', f.number)) like :pattern escape '\\'
                   or lower(concat(w.code, f.number)) like :pattern escape '\\')
            """)
    Page<Flat> search(UUID wingId, UUID noWing, String type, String use, String text, String pattern, Pageable pageable);

    @Query("select f.wing.id, count(f) from Flat f where f.wing.id in :wingIds group by f.wing.id")
    List<Object[]> countPerWing(Collection<UUID> wingIds);
}
