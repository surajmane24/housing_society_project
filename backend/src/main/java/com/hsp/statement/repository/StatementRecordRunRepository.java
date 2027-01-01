package com.hsp.statement.repository;

import com.hsp.common.entity.HspRepository;
import com.hsp.statement.entity.StatementRecordRun;
import java.util.Optional;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

/** The record runs of the society (US-7). Only {@code com.hsp.statement} uses it (guard rail {@code STATEMENT_STAYS_ALONE}). */
@Transactional(readOnly = true)
public interface StatementRecordRunRepository extends HspRepository<StatementRecordRun, UUID> {

    Optional<StatementRecordRun> findByRequestKey(UUID requestKey);
}
