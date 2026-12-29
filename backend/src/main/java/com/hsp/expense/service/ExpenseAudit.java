package com.hsp.expense.service;

import com.hsp.common.audit.AuditAction;
import com.hsp.common.audit.AuditLog;
import com.hsp.common.storage.AttachResult;
import com.hsp.expense.entity.Expense;
import com.hsp.expense.entity.ExpenseCategory;
import com.hsp.expense.entity.ExpensePaymentMode;
import com.hsp.expense.entity.ExpenseSettings;
import com.hsp.expense.entity.ExpenseStatus;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * The audit rows of expenses (BR-13, design 7.3). A row never holds the vendor, the description, the bill number, the payment reference or
 * anything about a file but the count: a change of such a field is only named.
 */
@Component
public class ExpenseAudit {

    /** The values of an expense before a change. */
    record Before(LocalDate expenseDate, ExpenseCategory category, String vendor, BigDecimal amount, String description, String billNumber, ExpensePaymentMode paymentMode,
            String paymentReference, ExpenseStatus status) {

        static Before of(Expense e) {
            return new Before(e.getExpenseDate(), e.getCategory(), e.getVendor(), e.getAmount(), e.getDescription(), e.getBillNumber(), e.getPaymentMode(), e.getPaymentReference(),
                    e.getStatus());
        }

        @Override
        public String toString() {
            return "Before";
        }
    }

    private static final String TARGET = "EXPENSE";
    private final AuditLog audit;

    public ExpenseAudit(AuditLog audit) {
        this.audit = audit;
    }

    void entered(Expense e, int files) {
        Map<String, Object> d = new LinkedHashMap<>();
        d.put("category", e.getCategory().name());
        d.put("amount", e.getAmount().toPlainString());
        d.put("expenseDate", e.getExpenseDate().toString());
        d.put("status", e.getStatus().name());
        d.put("files", files);
        write(AuditAction.EXPENSE_ENTERED, e, d);
    }

    void changed(Before b, Expense e, AttachResult files) {
        List<String> fields = new ArrayList<>();
        Map<String, Object> from = new LinkedHashMap<>();
        Map<String, Object> to = new LinkedHashMap<>();
        if (!b.expenseDate().equals(e.getExpenseDate())) {
            open(fields, from, to, "expenseDate", b.expenseDate().toString(), e.getExpenseDate().toString());
        }
        if (b.category() != e.getCategory()) {
            open(fields, from, to, "category", b.category().name(), e.getCategory().name());
        }
        if (b.amount().compareTo(e.getAmount()) != 0) {
            open(fields, from, to, "amount", b.amount().toPlainString(), e.getAmount().toPlainString());
        }
        if (b.status() != e.getStatus()) {
            open(fields, from, to, "status", b.status().name(), e.getStatus().name());
        }
        nameOnly(fields, "vendor", b.vendor(), e.getVendor());
        nameOnly(fields, "description", b.description(), e.getDescription());
        nameOnly(fields, "billNumber", b.billNumber(), e.getBillNumber());
        nameOnly(fields, "paymentMode", b.paymentMode(), e.getPaymentMode());
        nameOnly(fields, "paymentReference", b.paymentReference(), e.getPaymentReference());
        Map<String, Object> d = new LinkedHashMap<>();
        d.put("fields", fields);
        if (!from.isEmpty()) {
            d.put("from", from);
            d.put("to", to);
        }
        d.put("filesAdded", files.added());
        d.put("filesRemoved", files.removed());
        write(AuditAction.EXPENSE_CHANGED, e, d);
    }

    void approved(Expense e) {
        write(AuditAction.EXPENSE_APPROVED, e, Map.of());
    }

    void rejected(Expense e) {
        write(AuditAction.EXPENSE_REJECTED, e, Map.of("reason", e.getRejectReason()));
    }

    void cancelled(Expense e) {
        write(AuditAction.EXPENSE_CANCELLED, e, Map.of("reason", e.getCancelReason()));
    }

    /** @return the id of the row, which names this one change (B-060) */
    UUID settingsChanged(ExpenseSettings s, boolean before) {
        return audit.record(AuditAction.EXPENSE_SETTINGS_CHANGED, s.getSocietyId(), new AuditLog.Target("EXPENSE_SETTINGS", s.getId()),
                Map.of("from", Map.of("approvalRequired", before), "to", Map.of("approvalRequired", s.isApprovalRequired())));
    }

    private static void open(List<String> fields, Map<String, Object> from, Map<String, Object> to, String field, String before, String after) {
        fields.add(field);
        from.put(field, before);
        to.put(field, after);
    }

    private static void nameOnly(List<String> fields, String field, Object before, Object after) {
        if (!Objects.equals(before, after)) {
            fields.add(field);
        }
    }

    private void write(AuditAction action, Expense e, Map<String, Object> detail) {
        audit.record(action, e.getSocietyId(), new AuditLog.Target(TARGET, e.getId()), detail);
    }
}
