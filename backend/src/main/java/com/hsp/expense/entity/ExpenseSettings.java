package com.hsp.expense.entity;

import com.hsp.common.entity.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import org.hibernate.annotations.SQLRestriction;

/** The expense settings of the society: one row, made at the first change; no row = approval Off (AC-5.1). */
@Entity
@Table(name = "expense_settings")
@SQLRestriction("deleted_at IS NULL")
public class ExpenseSettings extends BaseEntity {

    /** "Expenses need approval by a second person" (BR-3). */
    @Column(name = "approval_required", nullable = false)
    private boolean approvalRequired;

    public ExpenseSettings() {}

    public boolean isApprovalRequired() {
        return approvalRequired;
    }

    public void setApprovalRequired(boolean approvalRequired) {
        this.approvalRequired = approvalRequired;
    }
}
