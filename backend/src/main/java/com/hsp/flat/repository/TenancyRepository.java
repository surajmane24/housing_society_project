package com.hsp.flat.repository;

import org.springframework.transaction.annotation.Transactional;
import com.hsp.common.entity.HspRepository;
import com.hsp.flat.entity.Tenancy;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.Query;

/**
 * Tenancies of the society of the request. The write methods ({@code save*}, {@code delete*}, {@code forceIncrementVersion}) are
 * called only by {@code LinkCommandService} (build rule G-F3-3).
 */
@Transactional(readOnly = true)
public interface TenancyRepository extends HspRepository<Tenancy, UUID> {

    /** The current tenancy of a flat, if any (BR-4: at most one). */
    Optional<Tenancy> findByFlat_IdAndMovedOutOnIsNull(UUID flatId);

    /** The current tenancies of a page of flats. */
    @Query("select t from Tenancy t where t.flat.id in :flatIds and t.movedOutOn is null")
    List<Tenancy> findCurrentOf(Collection<UUID> flatIds);

    boolean existsByFlat_Id(UUID flatId);

    /** F-010 BUG-7: the move-in dates of these live tenancies, as plain rows (one table, by id). */
    @Query("select t.id as id, t.movedInOn as movedInOn from Tenancy t where t.id in :ids")
    List<TenancyDateRow> findMoveInDates(Collection<UUID> ids);

    /** F-012.1 AC-8.4: the last day a tenancy began or ended in each flat. */
    @Query("select t.flat.id as flatId, max(t.movedInOn) as lastIn, max(t.movedOutOn) as lastOut from Tenancy t where t.flat.id in :flatIds group by t.flat.id")
    List<LastTenancyRow> findLastChanges(Collection<UUID> flatIds);

    interface LastTenancyRow {
        UUID getFlatId();

        java.time.LocalDate getLastIn();

        java.time.LocalDate getLastOut();
    }

    interface TenancyDateRow {
        UUID getId();

        java.time.LocalDate getMovedInOn();
    }
}
