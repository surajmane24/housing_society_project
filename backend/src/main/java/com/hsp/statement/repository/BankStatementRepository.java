package com.hsp.statement.repository;

import com.hsp.common.entity.HspRepository;
import com.hsp.statement.entity.BankStatement;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.Query;
import org.springframework.transaction.annotation.Transactional;

/** The uploaded statements of the society (US-6). Only {@code com.hsp.statement} uses it (guard rail {@code STATEMENT_STAYS_ALONE}). */
@Transactional(readOnly = true)
public interface BankStatementRepository extends HspRepository<BankStatement, UUID> {

    record PerAccount(UUID bankAccountId, long statements) {}

    Optional<BankStatement> findByRequestKey(UUID requestKey);

    long countByBankAccountId(UUID bankAccountId);

    @Query("select new com.hsp.statement.repository.BankStatementRepository$PerAccount(s.bankAccountId, count(s)) from BankStatement s group by s.bankAccountId")
    List<PerAccount> countPerAccount();
}
