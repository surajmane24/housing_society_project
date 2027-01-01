package com.hsp.statement.repository;

import com.hsp.common.entity.HspRepository;
import com.hsp.statement.entity.LineKind;
import com.hsp.statement.entity.LineState;
import com.hsp.statement.entity.StatementLine;
import java.math.BigDecimal;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.Query;
import org.springframework.transaction.annotation.Transactional;

/** The money-in lines of the society. Only {@code com.hsp.statement} uses it (guard rail {@code STATEMENT_STAYS_ALONE}). */
@Transactional(readOnly = true)
public interface StatementLineRepository extends HspRepository<StatementLine, UUID> {

    record KeyOf(String lineKey, int occurrence) {}

    /** The lines of the bank account that are there already (AC-4.1). At most {@link com.hsp.common.entity.ValuesPerCall#MOST} keys. */
    @Query("select new com.hsp.statement.repository.StatementLineRepository$KeyOf(l.lineKey, l.occurrence) from StatementLine l where l.bankAccountId = :account and l.lineKey in :keys")
    List<KeyOf> findKnown(UUID account, Collection<String> keys);

    record StateSum(UUID statementId, LineState state, long lines, BigDecimal amount) {}

    @Query("select new com.hsp.statement.repository.StatementLineRepository$StateSum(l.statementId, l.state, count(l), sum(l.amount)) from StatementLine l where l.statementId in :statements"
            + " group by l.statementId, l.state")
    List<StateSum> sums(Collection<UUID> statements);

    /** A line that is "Matched", with what decides whether it is ticked. {@code open} is what no payment stands for yet. */
    record MatchedLine(UUID id, UUID statementId, UUID flatId, LineKind kind, String reference, String receivedFrom, BigDecimal open, boolean hold) {}

    @Query("select new com.hsp.statement.repository.StatementLineRepository$MatchedLine(l.id, l.statementId, l.flatId, l.kind, coalesce(l.referenceTyped, l.reference), l.receivedFrom,"
            + " l.amount - l.recordedAmount, l.hold) from StatementLine l where l.statementId in :statements and l.state = com.hsp.statement.entity.LineState.MATCHED order by l.txnDate, l.rowNo, l.id")
    List<MatchedLine> findMatched(Collection<UUID> statements);
}
