package com.hsp.billing.repository;

import com.hsp.billing.entity.MoneyAllocation;
import com.hsp.common.entity.HspRepository;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

@Transactional(readOnly = true)
public interface MoneyAllocationRepository extends HspRepository<MoneyAllocation, UUID> {

    List<MoneyAllocation> findByDueIdInAndReleasedAtIsNull(Collection<UUID> dueIds);

    List<MoneyAllocation> findByCreditIdInAndReleasedAtIsNull(Collection<UUID> creditIds);
}
