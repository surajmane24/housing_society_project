package com.hsp.billing.entity;

import com.hsp.common.entity.BaseEntity;
import com.hsp.common.error.ErrorCode;
import com.hsp.common.error.HspException;
import com.hsp.flat.entity.FlatUse;
import com.hsp.society.entity.AreaBasis;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.SQLRestriction;
import org.hibernate.type.SqlTypes;

/**
 * A bill of one flat (design 4.5, ADR-013). It copies what it was based on (flat label, use, area and basis, billed-to names, note)
 * and is never changed afterwards, only cancelled with a reason. Written only by {@code ChargeService.issue}.
 *
 * <p>F-006: a MONTHLY bill has a run and a billing month; a ONE_TIME bill has neither (both null) but a charge, a title and a category.
 */
@Entity
@Table(name = "bill")
@SQLRestriction("deleted_at IS NULL")
public class Bill extends BaseEntity {

    /** The run that made a monthly bill; null for a one-time bill. */
    @Column(name = "bill_run_id", updatable = false)
    private UUID billRunId;

    @Enumerated(EnumType.STRING)
    @Column(name = "kind", nullable = false, length = 20, updatable = false)
    private BillKind kind = BillKind.MONTHLY;

    @Column(name = "flat_id", nullable = false, updatable = false)
    private UUID flatId;

    @Column(name = "wing_id", nullable = false, updatable = false)
    private UUID wingId;

    @Column(name = "flat_label", nullable = false, length = 30, updatable = false)
    private String flatLabel;

    /** Made by the database from the label: its natural order (V42, B-043). */
    @Column(name = "flat_label_sort", insertable = false, updatable = false)
    private String flatLabelSort;

    @Enumerated(EnumType.STRING)
    @Column(name = "flat_use", nullable = false, length = 20, updatable = false)
    private FlatUse flatUse;

    @Column(name = "area", nullable = false, precision = 7, scale = 2, updatable = false)
    private BigDecimal area;

    @Enumerated(EnumType.STRING)
    @Column(name = "area_basis", nullable = false, length = 20, updatable = false)
    private AreaBasis areaBasis;

    /** Day 1 of the month of a monthly bill; null for a one-time bill, which has no billing month (AC-4.4). */
    @Column(name = "billing_month", updatable = false)
    private LocalDate billingMonth;

    /** The one-time charge the bill belongs to; null for a monthly bill. Committee only: never in a resident's answer. */
    @Column(name = "one_time_charge_id", updatable = false)
    private UUID oneTimeChargeId;

    /** Copies of the charge, so that the bill is readable by itself (AC-2.2); null for a monthly bill. */
    @Column(name = "title", length = 60, updatable = false)
    private String title;

    @Enumerated(EnumType.STRING)
    @Column(name = "charge_category", length = 20, updatable = false)
    private ChargeCategory chargeCategory;

    @Column(name = "description", length = 200, updatable = false)
    private String description;

    @Column(name = "financial_year", nullable = false, length = 7, updatable = false)
    private String financialYear;

    @Column(name = "number_in_year", nullable = false, updatable = false)
    private int numberInYear;

    @Column(name = "bill_number", nullable = false, length = 20, updatable = false)
    private String billNumber;

    @Column(name = "bill_date", nullable = false, updatable = false)
    private LocalDate billDate;

    @Column(name = "due_date", nullable = false, updatable = false)
    private LocalDate dueDate;

    /** Order matters (primary owner first); stored as a text array like {@code Member.roles}. */
    @JdbcTypeCode(SqlTypes.ARRAY)
    @Column(name = "billed_to", nullable = false, columnDefinition = "varchar(100)[]", updatable = false)
    private List<String> billedTo = new ArrayList<>();

    @Column(name = "total", nullable = false, precision = 12, scale = 2, updatable = false)
    private BigDecimal total;

    /** The late-fee rule in force when the bill was made (F-005 BR-12); null = no late fee (Off, or made before F-005). */
    @Enumerated(EnumType.STRING)
    @Column(name = "late_fee_method", length = 20, updatable = false)
    private LateFeeMethod lateFeeMethod;

    @Column(name = "late_fee_rate", precision = 4, scale = 2, updatable = false)
    private BigDecimal lateFeeRate;

    @Column(name = "late_fee_amount", precision = 12, scale = 2, updatable = false)
    private BigDecimal lateFeeAmount;

    @Column(name = "late_fee_grace_days", updatable = false)
    private Short lateFeeGraceDays;

    /** The late-fee part of {@code total}; 0 when the bill has no "Late fee" line. */
    @Column(name = "late_fee_total", nullable = false, precision = 12, scale = 2, updatable = false)
    private BigDecimal lateFeeTotal = BigDecimal.ZERO;

    @Column(name = "note", length = 500, updatable = false)
    private String note;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 10)
    private BillStatus status = BillStatus.ISSUED;

    @Column(name = "cancel_reason", length = 200)
    private String cancelReason;

    @Column(name = "cancelled_at")
    private Instant cancelledAt;

    @Column(name = "cancelled_by_member_id")
    private UUID cancelledByMemberId;

    @OneToMany(mappedBy = "bill", cascade = CascadeType.PERSIST)
    @OrderBy("lineNo")
    private List<BillLine> lines = new ArrayList<>();

    public Bill() {}

    /** Cancels the bill (BR-13). A bill that is not issued cannot be cancelled again. */
    public void cancel(String reason, Instant at, UUID memberId) {
        if (status != BillStatus.ISSUED) {
            throw new HspException(ErrorCode.BILL_ALREADY_CANCELLED, "Bill already cancelled");
        }
        this.status = BillStatus.CANCELLED;
        this.cancelReason = reason;
        this.cancelledAt = at;
        this.cancelledByMemberId = memberId;
    }

    public void addLine(BillLine line) {
        line.setBill(this);
        lines.add(line);
    }

    public UUID getBillRunId() { return billRunId; }
    public void setBillRunId(UUID v) { this.billRunId = v; }
    public BillKind getKind() { return kind; }
    public void setKind(BillKind v) { this.kind = v; }
    public UUID getFlatId() { return flatId; }
    public void setFlatId(UUID v) { this.flatId = v; }
    public UUID getWingId() { return wingId; }
    public void setWingId(UUID v) { this.wingId = v; }
    public String getFlatLabel() { return flatLabel; }
    public void setFlatLabel(String v) { this.flatLabel = v; }
    public FlatUse getFlatUse() { return flatUse; }
    public void setFlatUse(FlatUse v) { this.flatUse = v; }
    public BigDecimal getArea() { return area; }
    public void setArea(BigDecimal v) { this.area = v; }
    public AreaBasis getAreaBasis() { return areaBasis; }
    public void setAreaBasis(AreaBasis v) { this.areaBasis = v; }
    public LocalDate getBillingMonth() { return billingMonth; }
    public void setBillingMonth(LocalDate v) { this.billingMonth = v; }
    public UUID getOneTimeChargeId() { return oneTimeChargeId; }
    public void setOneTimeChargeId(UUID v) { this.oneTimeChargeId = v; }
    public String getTitle() { return title; }
    public void setTitle(String v) { this.title = v; }
    public ChargeCategory getChargeCategory() { return chargeCategory; }
    public void setChargeCategory(ChargeCategory v) { this.chargeCategory = v; }
    public String getDescription() { return description; }
    public void setDescription(String v) { this.description = v; }
    public String getFinancialYear() { return financialYear; }
    public void setFinancialYear(String v) { this.financialYear = v; }
    public int getNumberInYear() { return numberInYear; }
    public void setNumberInYear(int v) { this.numberInYear = v; }
    public String getBillNumber() { return billNumber; }
    public void setBillNumber(String v) { this.billNumber = v; }
    public LocalDate getBillDate() { return billDate; }
    public void setBillDate(LocalDate v) { this.billDate = v; }
    public LocalDate getDueDate() { return dueDate; }
    public void setDueDate(LocalDate v) { this.dueDate = v; }
    public List<String> getBilledTo() { return billedTo; }
    public void setBilledTo(List<String> v) { this.billedTo = new ArrayList<>(v); }
    public BigDecimal getTotal() { return total; }
    public void setTotal(BigDecimal v) { this.total = v; }
    public String getNote() { return note; }
    public LateFeeMethod getLateFeeMethod() { return lateFeeMethod; }
    public void setLateFeeMethod(LateFeeMethod v) { this.lateFeeMethod = v; }
    public BigDecimal getLateFeeRate() { return lateFeeRate; }
    public void setLateFeeRate(BigDecimal v) { this.lateFeeRate = v; }
    public BigDecimal getLateFeeAmount() { return lateFeeAmount; }
    public void setLateFeeAmount(BigDecimal v) { this.lateFeeAmount = v; }
    public Short getLateFeeGraceDays() { return lateFeeGraceDays; }
    public void setLateFeeGraceDays(Short v) { this.lateFeeGraceDays = v; }
    public BigDecimal getLateFeeTotal() { return lateFeeTotal; }
    public void setLateFeeTotal(BigDecimal v) { this.lateFeeTotal = v; }
    public void setNote(String v) { this.note = v; }
    public BillStatus getStatus() { return status; }
    public String getCancelReason() { return cancelReason; }
    public Instant getCancelledAt() { return cancelledAt; }
    public UUID getCancelledByMemberId() { return cancelledByMemberId; }
    public List<BillLine> getLines() { return lines; }
}
