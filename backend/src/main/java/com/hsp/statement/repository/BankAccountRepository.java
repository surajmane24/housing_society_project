package com.hsp.statement.repository;

import com.hsp.common.entity.HspRepository;
import com.hsp.statement.entity.BankAccount;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

/** The bank accounts of the society (US-1). Only {@code com.hsp.statement} uses it (guard rail {@code STATEMENT_STAYS_ALONE}). */
@Transactional(readOnly = true)
public interface BankAccountRepository extends HspRepository<BankAccount, UUID> {}
