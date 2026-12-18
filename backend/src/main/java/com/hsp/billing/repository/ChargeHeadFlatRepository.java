package com.hsp.billing.repository;

import com.hsp.billing.entity.ChargeHeadFlat;
import com.hsp.common.entity.HspRepository;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.Query;
import org.springframework.transaction.annotation.Transactional;

@Transactional(readOnly = true)
public interface ChargeHeadFlatRepository extends HspRepository<ChargeHeadFlat, UUID> {

    List<ChargeHeadFlat> findByChargeHeadId(UUID chargeHeadId);

    List<ChargeHeadFlat> findByChargeHeadIdIn(Collection<UUID> chargeHeadIds);

    /** The service subtracts the flats that were deleted since (through {@code FlatBillingFacts.refs}). */
    @Query("select f.chargeHeadId, count(f) from ChargeHeadFlat f group by f.chargeHeadId")
    List<Object[]> countPerHead();
}
