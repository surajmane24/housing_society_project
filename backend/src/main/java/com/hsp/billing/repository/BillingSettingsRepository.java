package com.hsp.billing.repository;

import com.hsp.billing.entity.BillingSettings;
import com.hsp.common.entity.HspRepository;
import java.util.Optional;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

/** The billing settings of the society of the request: at most one row (the tenant filter scopes it). */
@Transactional(readOnly = true)
public interface BillingSettingsRepository extends HspRepository<BillingSettings, UUID> {

    Optional<BillingSettings> findFirstBy();
}
