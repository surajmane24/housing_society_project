package com.hsp.billing.entity;

import com.hsp.common.entity.BaseEntity;
import com.hsp.common.error.ErrorCode;
import com.hsp.common.error.HspException;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import org.hibernate.annotations.SQLRestriction;

/**
 * A payment of one flat (F-005, BR-9). It is written once and never edited: only its status and the four reversal columns can change,
 * once. The society, flat and recorder texts are copies taken when it was recorded, so a receipt stays as it was (AC-13.2).
 */
@Entity
@Table(name = "payment")
@SQLRestriction("deleted_at IS NULL")
public class Payment extends BaseEntity {

    @Column(name = "flat_id", nullable = false, updatable = false)
    private UUID flatId;

    @Column(name = "wing_id", nullable = false, updatable = false)
    private UUID wingId;

    @Column(name = "flat_label", nullable = false, length = 30, updatable = false)
    private String flatLabel;

    /** Made by the database from the label: its natural order (V42, B-043). */
    @Column(name = "flat_label_sort", insertable = false, updatable = false)
    private String flatLabelSort;

    @Column(name = "amount", nullable = false, precision = 12, scale = 2, updatable = false)
    private BigDecimal amount;

    @Enumerated(EnumType.STRING)
    @Column(name = "mode", nullable = false, length = 15, updatable = false)
    private PaymentMode mode;

    @Column(name = "received_on", nullable = false, updatable = false)
    private LocalDate receivedOn;

    @Column(name = "receipt_date", nullable = false, updatable = false)
    private LocalDate receiptDate;

    @Column(name = "financial_year", nullable = false, length = 7, updatable = false)
    private String financialYear;

    @Column(name = "number_in_year", nullable = false, updatable = false)
    private int numberInYear;

    @Column(name = "receipt_number", nullable = false, length = 20, updatable = false)
    private String receiptNumber;

    @Column(name = "reference", length = 35, updatable = false)
    private String reference;

    /** Made by the database from the reference: how it is compared (V45, {@link com.hsp.billing.service.ReferenceKey}). */
    @Column(name = "reference_key", insertable = false, updatable = false)
    private String referenceKey;

    @Column(name = "cheque_number", length = 6, updatable = false)
    private String chequeNumber;

    @Column(name = "cheque_date", updatable = false)
    private LocalDate chequeDate;

    @Column(name = "bank_name", length = 60, updatable = false)
    private String bankName;

    @Column(name = "received_from", nullable = false, length = 100, updatable = false)
    private String receivedFrom;

    @Column(name = "remark", length = 200, updatable = false)
    private String remark;

    @Column(name = "recorded_by_member_id", nullable = false, updatable = false)
    private UUID recordedByMemberId;

    @Column(name = "recorded_by_name", nullable = false, length = 100, updatable = false)
    private String recordedByName;

    @Column(name = "society_name", nullable = false, length = 150, updatable = false)
    private String societyName;

    @Column(name = "society_registration_no", length = 50, updatable = false)
    private String societyRegistrationNo;

    @Column(name = "society_address", length = 700, updatable = false)
    private String societyAddress;

    @Column(name = "opening_as_on", updatable = false)
    private LocalDate openingAsOn;

    @Column(name = "request_key", nullable = false, updatable = false)
    private UUID requestKey;

    @Column(name = "request_hash", nullable = false, length = 64, updatable = false)
    private String requestHash;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 10)
    private PaymentStatus status = PaymentStatus.RECORDED;

    @Enumerated(EnumType.STRING)
    @Column(name = "reversal_kind", length = 20)
    private ReversalKind reversalKind;

    @Column(name = "reversal_reason", length = 200)
    private String reversalReason;

    @Column(name = "reversed_at")
    private Instant reversedAt;

    @Column(name = "reversed_by_member_id")
    private UUID reversedByMemberId;

    public Payment() {}

    /** The one change a payment ever gets (BR-9). */
    public void reverse(ReversalKind kind, String reason, Instant at, UUID byMemberId) {
        if (status == PaymentStatus.REVERSED) {
            throw new HspException(ErrorCode.PAYMENT_ALREADY_REVERSED, "Payment is already reversed").with("receiptNumber", receiptNumber);
        }
        this.status = PaymentStatus.REVERSED;
        this.reversalKind = kind;
        this.reversalReason = reason;
        this.reversedAt = at;
        this.reversedByMemberId = byMemberId;
    }

    /** Fills every column that is set once; used by {@code PaymentService.record}. */
    public Payment(Builder b) {
        this.flatId = b.flatId;
        this.wingId = b.wingId;
        this.flatLabel = b.flatLabel;
        this.amount = b.amount;
        this.mode = b.mode;
        this.receivedOn = b.receivedOn;
        this.receiptDate = b.receiptDate;
        this.financialYear = b.financialYear;
        this.numberInYear = b.numberInYear;
        this.receiptNumber = b.receiptNumber;
        this.reference = b.reference;
        this.chequeNumber = b.chequeNumber;
        this.chequeDate = b.chequeDate;
        this.bankName = b.bankName;
        this.receivedFrom = b.receivedFrom;
        this.remark = b.remark;
        this.recordedByMemberId = b.recordedByMemberId;
        this.recordedByName = b.recordedByName;
        this.societyName = b.societyName;
        this.societyRegistrationNo = b.societyRegistrationNo;
        this.societyAddress = b.societyAddress;
        this.openingAsOn = b.openingAsOn;
        this.requestKey = b.requestKey;
        this.requestHash = b.requestHash;
    }

    /** Plain holder of the values of a new payment (a payment has too many fields for one constructor). */
    public static final class Builder {
        public UUID flatId;
        public UUID wingId;
        public String flatLabel;
        public BigDecimal amount;
        public PaymentMode mode;
        public LocalDate receivedOn;
        public LocalDate receiptDate;
        public String financialYear;
        public int numberInYear;
        public String receiptNumber;
        public String reference;
        public String chequeNumber;
        public LocalDate chequeDate;
        public String bankName;
        public String receivedFrom;
        public String remark;
        public UUID recordedByMemberId;
        public String recordedByName;
        public String societyName;
        public String societyRegistrationNo;
        public String societyAddress;
        public LocalDate openingAsOn;
        public UUID requestKey;
        public String requestHash;

        public Payment build() {
            return new Payment(this);
        }
    }

    public UUID getFlatId() {
        return flatId;
    }

    public UUID getWingId() {
        return wingId;
    }

    public String getFlatLabel() {
        return flatLabel;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public PaymentMode getMode() {
        return mode;
    }

    public LocalDate getReceivedOn() {
        return receivedOn;
    }

    public LocalDate getReceiptDate() {
        return receiptDate;
    }

    public String getFinancialYear() {
        return financialYear;
    }

    public int getNumberInYear() {
        return numberInYear;
    }

    public String getReceiptNumber() {
        return receiptNumber;
    }

    public String getReference() {
        return reference;
    }

    public String getChequeNumber() {
        return chequeNumber;
    }

    public LocalDate getChequeDate() {
        return chequeDate;
    }

    public String getBankName() {
        return bankName;
    }

    public String getReceivedFrom() {
        return receivedFrom;
    }

    public String getRemark() {
        return remark;
    }

    public UUID getRecordedByMemberId() {
        return recordedByMemberId;
    }

    public String getRecordedByName() {
        return recordedByName;
    }

    public String getSocietyName() {
        return societyName;
    }

    public String getSocietyRegistrationNo() {
        return societyRegistrationNo;
    }

    public String getSocietyAddress() {
        return societyAddress;
    }

    public LocalDate getOpeningAsOn() {
        return openingAsOn;
    }

    public UUID getRequestKey() {
        return requestKey;
    }

    public String getRequestHash() {
        return requestHash;
    }

    public PaymentStatus getStatus() {
        return status;
    }

    public ReversalKind getReversalKind() {
        return reversalKind;
    }

    public String getReversalReason() {
        return reversalReason;
    }

    public Instant getReversedAt() {
        return reversedAt;
    }

    public UUID getReversedByMemberId() {
        return reversedByMemberId;
    }
}
