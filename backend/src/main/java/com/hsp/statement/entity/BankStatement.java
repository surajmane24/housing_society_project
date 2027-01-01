package com.hsp.statement.entity;

import com.hsp.common.entity.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import org.hibernate.annotations.SQLRestriction;

/** One upload of a bank statement: what was read, never the file (AC-11.2). Its lines are {@link StatementLine}. */
@Entity
@Table(name = "bank_statement")
@SQLRestriction("deleted_at IS NULL")
public class BankStatement extends BaseEntity {

    @Column(name = "bank_account_id", nullable = false, updatable = false)
    private UUID bankAccountId;

    @Column(name = "file_name", nullable = false, updatable = false, length = 80)
    private String fileName;

    @Column(name = "period_from", updatable = false)
    private LocalDate periodFrom;

    @Column(name = "period_to", updatable = false)
    private LocalDate periodTo;

    @Column(name = "rows_read", nullable = false, updatable = false)
    private int rowsRead;

    @Column(name = "rows_skipped", nullable = false, updatable = false)
    private int rowsSkipped;

    @Column(name = "known_lines", nullable = false, updatable = false)
    private int knownLines;

    @Column(name = "uploaded_by_member_id", nullable = false, updatable = false)
    private UUID uploadedByMemberId;

    @Column(name = "uploaded_at", nullable = false, updatable = false)
    private Instant uploadedAt;

    @Column(name = "request_key", nullable = false, updatable = false)
    private UUID requestKey;

    protected BankStatement() {}

    /** @param fileName already without runs of 5 or more digits; the database refuses others */
    public BankStatement(UUID bankAccountId, String fileName, Period period, Counts counts, UUID uploadedByMemberId, Instant uploadedAt, UUID requestKey) {
        this.bankAccountId = bankAccountId;
        this.fileName = fileName;
        this.periodFrom = period.from();
        this.periodTo = period.to();
        this.rowsRead = counts.rowsRead();
        this.rowsSkipped = counts.rowsSkipped();
        this.knownLines = counts.knownLines();
        this.uploadedByMemberId = uploadedByMemberId;
        this.uploadedAt = uploadedAt;
        this.requestKey = requestKey;
    }

    /** The first and the last dated row; both null when no row has a date. */
    public record Period(LocalDate from, LocalDate to) {}

    public record Counts(int rowsRead, int rowsSkipped, int knownLines) {}

    public UUID getBankAccountId() {
        return bankAccountId;
    }

    public String getFileName() {
        return fileName;
    }

    public LocalDate getPeriodFrom() {
        return periodFrom;
    }

    public LocalDate getPeriodTo() {
        return periodTo;
    }

    public int getRowsRead() {
        return rowsRead;
    }

    public int getRowsSkipped() {
        return rowsSkipped;
    }

    public int getKnownLines() {
        return knownLines;
    }

    public UUID getUploadedByMemberId() {
        return uploadedByMemberId;
    }

    public Instant getUploadedAt() {
        return uploadedAt;
    }

    public UUID getRequestKey() {
        return requestKey;
    }
}
