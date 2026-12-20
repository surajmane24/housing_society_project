package com.hsp.billing.repository;

import com.hsp.billing.entity.OpeningBalanceSetup;
import com.hsp.common.entity.HspRepository;
import java.util.Optional;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

@Transactional(readOnly = true)
public interface OpeningBalanceSetupRepository extends HspRepository<OpeningBalanceSetup, UUID> {

    Optional<OpeningBalanceSetup> findFirstBy();
}
