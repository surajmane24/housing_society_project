package com.hsp.statement.entity;

import com.hsp.billing.entity.PaymentMode;
import com.hsp.common.entity.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Objects;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.SQLRestriction;
import org.hibernate.type.SqlTypes;

/** One line of money in (D-4). The texts of the bank are personal data of people who may not live here: never in a log, an exception text, an audit row or an address (D-14). */
@Entity
@Table(name = "statement_line")
@SQLRestriction("deleted_at IS NULL")
public class StatementLine extends BaseEntity {

    @Column(name = "statement_id", nullable = false, updatable = false)
    private UUID statementId;

    @Column(name = "bank_account_id", nullable = false, updatable = false)
    private UUID bankAccountId;

    @Column(name = "row_no", nullable = false, updatable = false)
    private int rowNo;

    @Column(name = "txn_date", nullable = false, updatable = false)
    private LocalDate txnDate;

    @Column(name = "amount", nullable = false, updatable = false, precision = 12, scale = 2)
    private BigDecimal amount;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "line_key", nullable = false, updatable = false, length = 64)
    private String lineKey;

    @JdbcTypeCode(SqlTypes.SMALLINT)
    @Column(name = "occurrence", nullable = false, updatable = false)
    private int occurrence;

    @Column(name = "reference", updatable = false, length = 35)
    private String reference;

    @Column(name = "reference_typed", length = 35)
    private String referenceTyped;

    /** Made by the database from the reference, the typed one first: how it is compared (V45, {@link com.hsp.billing.service.ReferenceKey}). */
    @Column(name = "reference_key", insertable = false, updatable = false)
    private String referenceKey;

    @Column(name = "bank_text", length = 500)
    private String bankText;

    @Column(name = "payer_name", length = 100)
    private String payerName;

    @Column(name = "upi_id", length = 100)
    private String upiId;

    @Column(name = "texts_removed_at")
    private Instant textsRemovedAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "kind", nullable = false, updatable = false, length = 10)
    private LineKind kind;

    @Enumerated(EnumType.STRING)
    @Column(name = "mode", nullable = false, updatable = false, length = 15)
    private PaymentMode mode;

    @Enumerated(EnumType.STRING)
    @Column(name = "state", nullable = false, length = 20)
    private LineState state;

    @Column(name = "flat_id")
    private UUID flatId;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "match", columnDefinition = "jsonb")
    private String match;

    /** The payment {@code match} points to, so that its reversal finds the line (A-4). */
    @Column(name = "known_payment_id")
    private UUID knownPaymentId;

    @Column(name = "chosen_by_member_id")
    private UUID chosenByMemberId;

    @Column(name = "chosen_at")
    private Instant chosenAt;

    @Column(name = "received_from", length = 100)
    private String receivedFrom;

    @Enumerated(EnumType.STRING)
    @Column(name = "received_from_source", length = 10)
    private ReceivedFromSource receivedFromSource;

    @Column(name = "hold", nullable = false)
    private boolean hold;

    @Column(name = "recorded_amount", nullable = false, precision = 12, scale = 2)
    private BigDecimal recordedAmount;

    @Enumerated(EnumType.STRING)
    @Column(name = "set_aside_reason", length = 30)
    private SetAsideReason setAsideReason;

    @Column(name = "set_aside_note", length = 200)
    private String setAsideNote;

    @Column(name = "set_aside_by_member_id")
    private UUID setAsideByMemberId;

    @Column(name = "set_aside_at")
    private Instant setAsideAt;

    @Column(name = "run_id")
    private UUID runId;

    @Enumerated(EnumType.STRING)
    @Column(name = "run_outcome", length = 15)
    private RunOutcome runOutcome;

    @Column(name = "last_failure", length = 40)
    private String lastFailure;

    protected StatementLine() {}

    /** A new line; its state is decided by the matching right after it was stored, so it starts as {@code NO_MATCH}. */
    public StatementLine(BankStatement statement, int rowNo, LocalDate txnDate, BigDecimal amount, String lineKey, int occurrence, Texts texts) {
        this.statementId = statement.getId();
        this.bankAccountId = statement.getBankAccountId();
        this.rowNo = rowNo;
        this.txnDate = txnDate;
        this.amount = amount;
        this.lineKey = lineKey;
        this.occurrence = occurrence;
        this.reference = texts.reference();
        this.bankText = texts.bankText();
        this.payerName = texts.payerName();
        this.upiId = texts.upiId();
        this.kind = texts.kind();
        this.mode = texts.mode();
        this.state = LineState.NO_MATCH;
        this.recordedAmount = BigDecimal.ZERO.setScale(2);
    }

    /** What was taken out of the bank text. It has no {@code toString} with the values, so none of them reaches a log by accident. */
    public record Texts(String bankText, String reference, String payerName, String upiId, LineKind kind, PaymentMode mode) {
        @Override
        public String toString() {
            return "Texts[" + kind + ", " + mode + "]";
        }
    }

    /**
     * What the matching found. A name that a person typed or took from the bank text stays; the owner follows the flat.
     *
     * @param onlyFlat null without a flat and for a split
     * @param owner null when a person has to type a name
     */
    public void matched(LineState found, UUID onlyFlat, String asJson, UUID payment, String owner) {
        if (state != found || !Objects.equals(flatId, onlyFlat)) {
            leaveRun();
        }
        this.state = found;
        this.flatId = onlyFlat;
        this.match = asJson;
        this.knownPaymentId = payment;
        if (receivedFromSource == null || receivedFromSource == ReceivedFromSource.OWNER) {
            this.receivedFrom = owner;
            this.receivedFromSource = owner == null ? null : ReceivedFromSource.OWNER;
        }
    }

    /** A line that still waits in a record run is not recorded by it: what a person confirmed is not what it is now. */
    public void leaveRun() {
        if (runId != null && runOutcome == null) {
            this.runOutcome = RunOutcome.FAILED;
        }
        this.lastFailure = null;
    }

    public void joinRun(UUID run) {
        this.runId = run;
        this.runOutcome = null;
        this.lastFailure = null;
    }

    public void recorded(BigDecimal paid) {
        this.recordedAmount = recordedAmount.add(paid);
        this.state = LineState.RECORDED;
        this.runOutcome = RunOutcome.RECORDED;
        this.lastFailure = null;
    }

    /** AC-9.1, AC-9.3: this much is open again, and only a person says for which flat. */
    public void partReversed(BigDecimal paid, String asJson, UUID payment) {
        this.recordedAmount = recordedAmount.subtract(paid);
        notChosen();
        openAgain(asJson, payment);
    }

    public void openAgain(String asJson, UUID payment) {
        this.state = LineState.CHECK;
        this.flatId = null;
        this.match = asJson;
        this.knownPaymentId = payment;
        if (receivedFromSource == ReceivedFromSource.OWNER) {
            receivedFrom(null, null);
        }
    }

    public void alreadyDone() {
        this.runOutcome = RunOutcome.ALREADY_DONE;
    }

    /** @param reason a code; the run goes on without the line */
    public void failed(String reason) {
        this.runOutcome = RunOutcome.FAILED;
        this.lastFailure = reason;
    }

    /** The flat of the line was deleted, so neither HSP's answer nor a choice is worth anything; the next matching looks again. */
    public void flatGone() {
        this.state = LineState.NO_MATCH;
        this.flatId = null;
        this.match = null;
        this.knownPaymentId = null;
        notChosen();
        if (receivedFromSource == ReceivedFromSource.OWNER) {
            receivedFrom(null, null);
        }
    }

    public void chosen(UUID byMember, Instant at) {
        this.chosenByMemberId = byMember;
        this.chosenAt = at;
    }

    public void notChosen() {
        chosen(null, null);
    }

    public void referenceTyped(String typed) {
        this.referenceTyped = typed;
    }

    /** Both null: the owner of the flat again, with the next matching. */
    public void receivedFrom(String name, ReceivedFromSource source) {
        this.receivedFrom = name;
        this.receivedFromSource = source;
    }

    public void hold(boolean notNow) {
        this.hold = notNow;
    }

    public void setAside(SetAsideReason reason, String note, UUID byMember, Instant at) {
        this.state = LineState.SET_ASIDE;
        this.setAsideReason = reason;
        this.setAsideNote = note;
        this.setAsideByMemberId = byMember;
        this.setAsideAt = at;
    }

    /** What it is then is decided by the matching, in the same transaction. */
    public void broughtBack() {
        this.state = LineState.NO_MATCH;
        this.setAsideReason = null;
        this.setAsideNote = null;
        this.setAsideByMemberId = null;
        this.setAsideAt = null;
    }

    /** Right before the soft delete (D-14): the key stays, the texts of the bank and a typed name go. */
    public void forgetTexts(Instant at) {
        this.bankText = null;
        this.payerName = null;
        this.upiId = null;
        this.textsRemovedAt = at;
        if (receivedFromSource != ReceivedFromSource.OWNER) {
            receivedFrom(null, null);
        }
    }

    /** What no payment stands for yet. */
    public BigDecimal openAmount() {
        return amount.subtract(recordedAmount);
    }

    /** The typed one first. */
    public String usedReference() {
        return referenceTyped != null ? referenceTyped : reference;
    }

    public UUID getKnownPaymentId() {
        return knownPaymentId;
    }

    public UUID getStatementId() {
        return statementId;
    }

    public UUID getBankAccountId() {
        return bankAccountId;
    }

    public int getRowNo() {
        return rowNo;
    }

    public LocalDate getTxnDate() {
        return txnDate;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public String getLineKey() {
        return lineKey;
    }

    public int getOccurrence() {
        return occurrence;
    }

    public String getReference() {
        return reference;
    }

    public String getReferenceTyped() {
        return referenceTyped;
    }

    public String getBankText() {
        return bankText;
    }

    public String getPayerName() {
        return payerName;
    }

    public String getUpiId() {
        return upiId;
    }

    public Instant getTextsRemovedAt() {
        return textsRemovedAt;
    }

    public LineKind getKind() {
        return kind;
    }

    public PaymentMode getMode() {
        return mode;
    }

    public LineState getState() {
        return state;
    }

    public UUID getFlatId() {
        return flatId;
    }

    public String getMatch() {
        return match;
    }

    public UUID getChosenByMemberId() {
        return chosenByMemberId;
    }

    public Instant getChosenAt() {
        return chosenAt;
    }

    public String getReceivedFrom() {
        return receivedFrom;
    }

    public ReceivedFromSource getReceivedFromSource() {
        return receivedFromSource;
    }

    public boolean isHold() {
        return hold;
    }

    public BigDecimal getRecordedAmount() {
        return recordedAmount;
    }

    public SetAsideReason getSetAsideReason() {
        return setAsideReason;
    }

    public String getSetAsideNote() {
        return setAsideNote;
    }

    public UUID getSetAsideByMemberId() {
        return setAsideByMemberId;
    }

    public Instant getSetAsideAt() {
        return setAsideAt;
    }

    public UUID getRunId() {
        return runId;
    }

    public RunOutcome getRunOutcome() {
        return runOutcome;
    }

    public String getLastFailure() {
        return lastFailure;
    }
}
