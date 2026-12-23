package com.hsp.expense.repository;

import com.hsp.common.entity.HspRepository;
import com.hsp.expense.entity.Expense;
import java.util.Optional;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

/** The expenses of the society of the request. */
@Transactional(readOnly = true)
public interface ExpenseRepository extends HspRepository<Expense, UUID> {

    Optional<Expense> findByRequestKey(UUID requestKey);
}
