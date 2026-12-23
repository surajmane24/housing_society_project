package com.hsp.billing.repository;

import com.hsp.billing.entity.OneTimeCharge;
import com.hsp.common.entity.HspRepository;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.transaction.annotation.Transactional;

@Transactional(readOnly = true)
public interface OneTimeChargeRepository extends HspRepository<OneTimeCharge, UUID>, JpaSpecificationExecutor<OneTimeCharge> {

    /** The charge this form key was used for (AC-2.4). */
    Optional<OneTimeCharge> findByRequestKey(UUID requestKey);
}
