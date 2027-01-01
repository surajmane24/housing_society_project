package com.hsp.statement.repository;

import com.hsp.common.entity.HspRepository;
import com.hsp.statement.entity.StatementLine;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

/** The money-in lines of the society. Only {@code com.hsp.statement} uses it (guard rail {@code STATEMENT_STAYS_ALONE}). */
@Transactional(readOnly = true)
public interface StatementLineRepository extends HspRepository<StatementLine, UUID> {}
