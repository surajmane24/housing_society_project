package com.hsp.statement.repository;

import com.hsp.common.entity.HspRepository;
import com.hsp.statement.entity.StatementLinePart;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.Query;
import org.springframework.transaction.annotation.Transactional;

/** The parts of the lines and their payments. Only {@code com.hsp.statement} uses it (guard rail {@code STATEMENT_STAYS_ALONE}). */
@Transactional(readOnly = true)
public interface StatementLinePartRepository extends HspRepository<StatementLinePart, UUID> {

    /** Every part of these lines, in order; at most {@link com.hsp.common.entity.ValuesPerCall#MOST} lines. */
    @Query("select p from StatementLinePart p where p.lineId in :lines order by p.lineId, p.partNo")
    List<StatementLinePart> findOfLines(Collection<UUID> lines);

    Optional<StatementLinePart> findByPaymentId(UUID paymentId);

    /** The line a payment was recorded from, and its statement. */
    record Origin(UUID paymentId, UUID lineId, UUID statementId) {}

    /** At most {@link com.hsp.common.entity.ValuesPerCall#MOST} payments; one that a person typed is absent. */
    @Query("select new com.hsp.statement.repository.StatementLinePartRepository$Origin(p.paymentId, p.lineId, l.statementId) from StatementLinePart p, StatementLine l"
            + " where l.id = p.lineId and p.paymentId in :payments")
    List<Origin> findOrigins(Collection<UUID> payments);
}
