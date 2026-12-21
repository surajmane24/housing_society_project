package com.hsp.billing.repository;

import com.hsp.billing.entity.LateFeeWaiver;
import com.hsp.common.entity.HspRepository;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

@Transactional(readOnly = true)
public interface LateFeeWaiverRepository extends HspRepository<LateFeeWaiver, UUID> {

    Optional<LateFeeWaiver> findByBillId(UUID billId);

    List<LateFeeWaiver> findByBillIdIn(Collection<UUID> billIds);
}
