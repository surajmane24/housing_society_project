package com.hsp.statement.entity;

import com.hsp.common.entity.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.SQLRestriction;
import org.hibernate.type.SqlTypes;

/** One press of "Record": what the person confirmed. The results are counted from the lines (D-5). */
@Entity
@Table(name = "statement_record_run")
@SQLRestriction("deleted_at IS NULL")
public class StatementRecordRun extends BaseEntity {

    @Column(name = "statement_id", nullable = false, updatable = false)
    private UUID statementId;

    @Column(name = "started_by_member_id", nullable = false, updatable = false)
    private UUID startedByMemberId;

    @Column(name = "lines", nullable = false, updatable = false)
    private int lines;

    @Column(name = "payments", nullable = false, updatable = false)
    private int payments;

    @Column(name = "total", nullable = false, updatable = false, precision = 14, scale = 2)
    private BigDecimal total;

    @Column(name = "request_key", nullable = false, updatable = false)
    private UUID requestKey;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "request_hash", nullable = false, updatable = false, length = 64)
    private String requestHash;

    @Column(name = "finished_at")
    private Instant finishedAt;

    protected StatementRecordRun() {}

    public StatementRecordRun(UUID statementId, UUID startedByMemberId, Confirmed confirmed, UUID requestKey, String requestHash) {
        this.statementId = statementId;
        this.startedByMemberId = startedByMemberId;
        this.lines = confirmed.lines();
        this.payments = confirmed.payments();
        this.total = confirmed.total();
        this.requestKey = requestKey;
        this.requestHash = requestHash;
    }

    public record Confirmed(int lines, int payments, BigDecimal total) {}

    public void finish(Instant at) {
        this.finishedAt = at;
    }

    public UUID getStatementId() {
        return statementId;
    }

    public UUID getStartedByMemberId() {
        return startedByMemberId;
    }

    public int getLines() {
        return lines;
    }

    public int getPayments() {
        return payments;
    }

    public BigDecimal getTotal() {
        return total;
    }

    public UUID getRequestKey() {
        return requestKey;
    }

    public String getRequestHash() {
        return requestHash;
    }

    public Instant getFinishedAt() {
        return finishedAt;
    }
}
