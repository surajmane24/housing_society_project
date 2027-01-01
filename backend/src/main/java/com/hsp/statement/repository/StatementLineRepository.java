package com.hsp.statement.repository;

import com.hsp.common.entity.HspRepository;
import com.hsp.statement.entity.LineKind;
import com.hsp.statement.entity.LineState;
import com.hsp.statement.entity.RunOutcome;
import com.hsp.statement.entity.StatementLine;
import jakarta.persistence.LockModeType;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Stream;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.transaction.annotation.Transactional;

/** The money-in lines of the society. Only {@code com.hsp.statement} uses it (guard rail {@code STATEMENT_STAYS_ALONE}). */
@Transactional(readOnly = true)
public interface StatementLineRepository extends HspRepository<StatementLine, UUID>, JpaSpecificationExecutor<StatementLine> {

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

    List<StatementLine> findByStatementId(UUID statementId);

    List<StatementLine> findByStatementIdAndStateIn(UUID statementId, Collection<LineState> states);

    /** A line of a bank account with its reference, the typed one first. */
    record WithReference(UUID id, UUID statementId, LocalDate date, int rowNumber, String reference, LineState state) {}

    /**
     * At most {@link com.hsp.common.entity.ValuesPerCall#MOST} references. Two questions, one for each index: with both in one "or" the database compares every line of the account with
     * every reference (T-18).
     */
    default List<WithReference> findWithReference(UUID account, Collection<String> references) {
        return Stream.concat(findWithTypedReference(account, references).stream(), findWithReadReference(account, references).stream()).toList();
    }

    @Query("select new com.hsp.statement.repository.StatementLineRepository$WithReference(l.id, l.statementId, l.txnDate, l.rowNo, l.referenceTyped, l.state) from StatementLine l"
            + " where l.bankAccountId = :account and l.referenceTyped in :references")
    List<WithReference> findWithTypedReference(UUID account, Collection<String> references);

    @Query("select new com.hsp.statement.repository.StatementLineRepository$WithReference(l.id, l.statementId, l.txnDate, l.rowNo, l.reference, l.state) from StatementLine l"
            + " where l.bankAccountId = :account and l.referenceTyped is null and l.reference in :references")
    List<WithReference> findWithReadReference(UUID account, Collection<String> references);

    /** The same as {@link #findWithReference}, the lines themselves, only in these states. */
    default List<StatementLine> findOpenWithReference(UUID account, Collection<String> references, Collection<LineState> states) {
        return Stream.concat(findOpenWithTypedReference(account, references, states).stream(), findOpenWithReadReference(account, references, states).stream()).toList();
    }

    @Query("select l from StatementLine l where l.bankAccountId = :account and l.state in :states and l.referenceTyped in :references")
    List<StatementLine> findOpenWithTypedReference(UUID account, Collection<String> references, Collection<LineState> states);

    @Query("select l from StatementLine l where l.bankAccountId = :account and l.state in :states and l.referenceTyped is null and l.reference in :references")
    List<StatementLine> findOpenWithReadReference(UUID account, Collection<String> references, Collection<LineState> states);

    /** The row, held to the end of the transaction. Under the billing lock (design 5.5). */
    @Transactional
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select l from StatementLine l where l.id = :id")
    Optional<StatementLine> lockById(UUID id);

    /** The next lines of a run, the oldest first. */
    @Query("select l from StatementLine l where l.runId = :run and l.runOutcome is null order by l.txnDate, l.rowNo, l.id")
    List<StatementLine> findWaiting(UUID run, Limit most);

    /** {@code lastFailure} is null for a failed line that left its run because a person or the matching changed it (A-10). */
    record OutcomeCount(RunOutcome outcome, String lastFailure, long lines) {}

    @Query("select new com.hsp.statement.repository.StatementLineRepository$OutcomeCount(l.runOutcome, l.lastFailure, count(l)) from StatementLine l where l.runId = :run"
            + " group by l.runOutcome, l.lastFailure")
    List<OutcomeCount> outcomes(UUID run);

    record Version(UUID id, long version) {}

    /** At most {@link com.hsp.common.entity.ValuesPerCall#MOST} lines. */
    @Query("select new com.hsp.statement.repository.StatementLineRepository$Version(l.id, l.version) from StatementLine l where l.id in :ids")
    List<Version> versions(Collection<UUID> ids);

    /** The lines that a payment hides; they say "Already recorded". */
    @Query("select l from StatementLine l where l.state = com.hsp.statement.entity.LineState.ALREADY_RECORDED and l.knownPaymentId = :payment")
    List<StatementLine> findHiddenBy(UUID payment);

    /** Also those with its reference, where it was one of several payments. */
    @Query("select l from StatementLine l where l.state = com.hsp.statement.entity.LineState.ALREADY_RECORDED"
            + " and (l.knownPaymentId = :payment or l.referenceTyped = :reference or (l.referenceTyped is null and l.reference = :reference))")
    List<StatementLine> findHiddenBy(UUID payment, String reference);

    long countByStateIn(Collection<LineState> states);
}
