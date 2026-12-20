package com.hsp.billing.repository;

import com.hsp.billing.entity.OpeningBalance;
import com.hsp.common.entity.HspRepository;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.Query;
import org.springframework.transaction.annotation.Transactional;

@Transactional(readOnly = true)
public interface OpeningBalanceRepository extends HspRepository<OpeningBalance, UUID> {

    /**
     * How many opening-balance rows each flat has EVER had, cleared ones included: pairs of flat id and count. A change replaces the row
     * (ADR-015), so the row's own {@code version} would start again at 0; this count is the revision a client must send back (AC-8.8).
     * Native on purpose (the soft-delete filter would hide the cleared rows); row-level security still limits it to the society.
     */
    @Query(value = "select flat_id, count(*) from opening_balance group by flat_id", nativeQuery = true)
    List<Object[]> revisionCounts();
}
