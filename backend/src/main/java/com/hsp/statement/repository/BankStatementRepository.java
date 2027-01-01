package com.hsp.statement.repository;

import com.hsp.common.entity.HspRepository;
import com.hsp.statement.entity.BankStatement;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.transaction.annotation.Transactional;

/** The uploaded statements of the society (US-6). Only {@code com.hsp.statement} uses it (guard rail {@code STATEMENT_STAYS_ALONE}). */
@Transactional(readOnly = true)
public interface BankStatementRepository extends HspRepository<BankStatement, UUID> {

    record PerAccount(UUID bankAccountId, long statements) {}

    Optional<BankStatement> findByRequestKey(UUID requestKey);

    Page<BankStatement> findByBankAccountId(UUID bankAccountId, Pageable page);

    /** The dated ones, for the gaps between them. */
    @Query("select new com.hsp.statement.repository.BankStatementRepository$Covered(s.bankAccountId, s.periodFrom, s.periodTo) from BankStatement s where s.periodFrom is not null")
    List<Covered> findPeriods();

    record Covered(UUID bankAccountId, LocalDate from, LocalDate to) {}

    long countByBankAccountId(UUID bankAccountId);

    @Query("select new com.hsp.statement.repository.BankStatementRepository$PerAccount(s.bankAccountId, count(s)) from BankStatement s group by s.bankAccountId")
    List<PerAccount> countPerAccount();
}
