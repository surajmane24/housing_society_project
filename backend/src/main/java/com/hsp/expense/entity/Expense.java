package com.hsp.expense.entity;

import com.hsp.common.entity.BaseEntity;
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
 * One amount the society paid to one vendor (F-007 requirements 5.1, V22). Never deleted, only cancelled (BR-5, BR-15). Its files are rows of
 * the file store with this id as owner. The methods below only write; whether they are allowed is decided before, under {@code ExpenseLock},
 * by {@code ExpenseStatusPolicy}. The database checks the shape of every status and that nobody decides on what he sent (BR-4).
 */
@Entity
@Table(name = "expense")
@SQLRestriction("deleted_at IS NULL")
public class Expense extends BaseEntity {

    @Column(name = "expense_date", nullable = false)
    private LocalDate expenseDate;

    @Enumerated(EnumType.STRING)
    @Column(name = "category", nullable = false, length = 30)
    private ExpenseCategory category;

    @Column(name = "vendor", nullable = false, length = 100)
    private String vendor;

    @Column(name = "amount", nullable = false, precision = 12, scale = 2)
    private BigDecimal amount;

    @Column(name = "description", length = 200)
    private String description;

    @Column(name = "bill_number", length = 30)
    private String billNumber;

    @Enumerated(EnumType.STRING)
    @Column(name = "payment_mode", length = 20)
    private ExpensePaymentMode paymentMode;

    @Column(name = "payment_reference", length = 35)
    private String paymentReference;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private ExpenseStatus status;

    @Column(name = "entered_by_member_id", nullable = false, updatable = false)
    private UUID enteredByMemberId;

    @Column(name = "entered_at", nullable = false, updatable = false)
    private Instant enteredAt;

    @Column(name = "changed_by_member_id")
    private UUID changedByMemberId;

    @Column(name = "changed_at")
    private Instant changedAt;

    /** The Sender (BR-4): whose save put the expense into {@code WAITING_APPROVAL} the last time. */
    @Column(name = "sender_member_id")
    private UUID senderMemberId;

    @Column(name = "sent_at")
    private Instant sentAt;

    /** How often it was sent for approval; part of the notification keys (design 8.1). */
    @Column(name = "submission_no", nullable = false)
    private int submissionNo;

    @Column(name = "approved_by_member_id")
    private UUID approvedByMemberId;

    @Column(name = "approved_at")
    private Instant approvedAt;

    /** The newest rejection; it stays when the Sender saves the expense again (AC-4.3). */
    @Column(name = "rejected_by_member_id")
    private UUID rejectedByMemberId;

    @Column(name = "rejected_at")
    private Instant rejectedAt;

    @Column(name = "reject_reason", length = 200)
    private String rejectReason;

    @Column(name = "cancelled_by_member_id")
    private UUID cancelledByMemberId;

    @Column(name = "cancelled_at")
    private Instant cancelledAt;

    @Column(name = "cancel_reason", length = 200)
    private String cancelReason;

    /** The {@code Idempotency-Key} of the form (AC-1.7); unique per society. */
    @Column(name = "request_key", nullable = false, updatable = false)
    private UUID requestKey;

    @Column(name = "request_hash", nullable = false, updatable = false, length = 64)
    private String requestHash;

    protected Expense() {}

    /** A new expense; call {@link #setFields} and {@link #saved} before it is stored. */
    public Expense(UUID enteredBy, Instant at, UUID requestKey, String requestHash) {
        this.enteredByMemberId = enteredBy;
        this.enteredAt = at;
        this.requestKey = requestKey;
        this.requestHash = requestHash;
    }

    /** The cleaned and checked values of the form. */
    public void setFields(LocalDate date, ExpenseCategory category, String vendor, BigDecimal amount, String description, String billNumber,
            ExpensePaymentMode paymentMode, String paymentReference) {
        this.expenseDate = date;
        this.category = category;
        this.vendor = vendor;
        this.amount = amount;
        this.description = description;
        this.billNumber = billNumber;
        this.paymentMode = paymentMode;
        this.paymentReference = paymentReference;
    }

    /**
     * The status after a save.
     *
     * @param sent this save sent the expense for approval: the member becomes the Sender and it counts as a new submission
     */
    public void saved(ExpenseStatus newStatus, boolean sent, UUID memberId, Instant at) {
        this.status = newStatus;
        if (sent) {
            this.senderMemberId = memberId;
            this.sentAt = at;
            this.submissionNo++;
        }
    }

    public void changed(UUID memberId, Instant at) {
        this.changedByMemberId = memberId;
        this.changedAt = at;
    }

    public void approve(UUID memberId, Instant at) {
        this.status = ExpenseStatus.APPROVED;
        this.approvedByMemberId = memberId;
        this.approvedAt = at;
    }

    /** Takes the place of an earlier rejection: the expense keeps the newest one (AC-4.3). */
    public void reject(String reason, UUID memberId, Instant at) {
        this.status = ExpenseStatus.REJECTED;
        this.rejectReason = reason;
        this.rejectedByMemberId = memberId;
        this.rejectedAt = at;
    }

    public void cancel(String reason, UUID memberId, Instant at) {
        this.status = ExpenseStatus.CANCELLED;
        this.cancelReason = reason;
        this.cancelledByMemberId = memberId;
        this.cancelledAt = at;
    }

    public boolean isSender(UUID memberId) {
        return senderMemberId != null && senderMemberId.equals(memberId);
    }

    public LocalDate getExpenseDate() { return expenseDate; }
    public ExpenseCategory getCategory() { return category; }
    public String getVendor() { return vendor; }
    public BigDecimal getAmount() { return amount; }
    public String getDescription() { return description; }
    public String getBillNumber() { return billNumber; }
    public ExpensePaymentMode getPaymentMode() { return paymentMode; }
    public String getPaymentReference() { return paymentReference; }
    public ExpenseStatus getStatus() { return status; }
    public UUID getEnteredByMemberId() { return enteredByMemberId; }
    public Instant getEnteredAt() { return enteredAt; }
    public UUID getChangedByMemberId() { return changedByMemberId; }
    public Instant getChangedAt() { return changedAt; }
    public UUID getSenderMemberId() { return senderMemberId; }
    public Instant getSentAt() { return sentAt; }
    public int getSubmissionNo() { return submissionNo; }
    public UUID getApprovedByMemberId() { return approvedByMemberId; }
    public Instant getApprovedAt() { return approvedAt; }
    public UUID getRejectedByMemberId() { return rejectedByMemberId; }
    public Instant getRejectedAt() { return rejectedAt; }
    public String getRejectReason() { return rejectReason; }
    public UUID getCancelledByMemberId() { return cancelledByMemberId; }
    public Instant getCancelledAt() { return cancelledAt; }
    public String getCancelReason() { return cancelReason; }
    public UUID getRequestKey() { return requestKey; }
    public String getRequestHash() { return requestHash; }

    /** No vendor, amount or text: this may end up in a log (design 7.3). */
    @Override
    public String toString() {
        return "Expense[" + getId() + ", " + status + "]";
    }
}
