package com.hsp.statement.repository;

import com.hsp.common.entity.HspRepository;
import com.hsp.statement.entity.StatementLinePart;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

/** The parts of the lines and their payments. Only {@code com.hsp.statement} uses it (guard rail {@code STATEMENT_STAYS_ALONE}). */
@Transactional(readOnly = true)
public interface StatementLinePartRepository extends HspRepository<StatementLinePart, UUID> {}
