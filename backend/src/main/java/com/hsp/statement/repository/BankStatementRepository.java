package com.hsp.statement.repository;

import com.hsp.common.entity.HspRepository;
import com.hsp.statement.entity.BankStatement;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

/** The uploaded statements of the society (US-6). Only {@code com.hsp.statement} uses it (guard rail {@code STATEMENT_STAYS_ALONE}). */
@Transactional(readOnly = true)
public interface BankStatementRepository extends HspRepository<BankStatement, UUID> {}
