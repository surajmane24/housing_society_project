package com.hsp.statement.entity;

import com.hsp.common.entity.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.SQLRestriction;
import org.hibernate.type.SqlTypes;

/** A bank account of the society: a short name and the last 4 digits, never the full number (AC-1.1). */
@Entity
@Table(name = "bank_account")
@SQLRestriction("deleted_at IS NULL")
public class BankAccount extends BaseEntity {

    @Column(name = "name", nullable = false, length = 40)
    private String name;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "last4", nullable = false, length = 4)
    private String last4;

    @Column(name = "active", nullable = false)
    private boolean active;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "layout", columnDefinition = "jsonb")
    private String layout;

    protected BankAccount() {}

    public BankAccount(String name, String last4) {
        change(name, last4, true);
    }

    public final void change(String newName, String newLast4, boolean nowActive) {
        this.name = newName;
        this.last4 = newLast4;
        this.active = nowActive;
    }

    /** The heading words and columns that a person confirmed, as JSON; the next upload starts with them (AC-2.5). */
    public void rememberLayout(String json) {
        this.layout = json;
    }

    public String getName() {
        return name;
    }

    public String getLast4() {
        return last4;
    }

    public boolean isActive() {
        return active;
    }

    public String getLayout() {
        return layout;
    }
}
