package com.hsp.billing.repository;

import com.hsp.billing.entity.OpeningBalance;
import com.hsp.common.entity.HspRepository;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

@Transactional(readOnly = true)
public interface OpeningBalanceRepository extends HspRepository<OpeningBalance, UUID> {
}
