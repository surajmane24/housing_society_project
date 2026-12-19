package com.hsp.billing.repository;

import com.hsp.billing.entity.ChargeRate;
import com.hsp.common.entity.HspRepository;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

@Transactional(readOnly = true)
public interface ChargeRateRepository extends HspRepository<ChargeRate, UUID> {

    List<ChargeRate> findByChargeHeadIdOrderByEffectiveFromDesc(UUID chargeHeadId);

    List<ChargeRate> findByChargeHeadIdIn(Collection<UUID> chargeHeadIds);
}
