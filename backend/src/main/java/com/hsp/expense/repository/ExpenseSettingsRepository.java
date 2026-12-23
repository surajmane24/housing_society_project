package com.hsp.expense.repository;

import com.hsp.common.entity.HspRepository;
import com.hsp.expense.entity.ExpenseSettings;
import java.util.Optional;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

/** The expense settings of the society of the request: at most one row (the tenant filter scopes it). */
@Transactional(readOnly = true)
public interface ExpenseSettingsRepository extends HspRepository<ExpenseSettings, UUID> {

    Optional<ExpenseSettings> findFirstBy();
}
