package com.hsp.notification.entity;

import com.hsp.common.entity.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import org.hibernate.annotations.SQLRestriction;

/** Glossary "Society notification settings": at most one live row per society; no row = the defaults (AC-11.1). */
@Entity
@Table(name = "society_notification_settings")
@SQLRestriction("deleted_at IS NULL")
public class SocietyNotificationSettings extends BaseEntity {

    public static final short DEFAULT_DUE_SOON_DAYS = 3;
    public static final short DEFAULT_OVERDUE_REPEAT_DAYS = 7;

    @Column(name = "auto_dues_reminders", nullable = false)
    private boolean autoDuesReminders;

    @Column(name = "due_soon_days", nullable = false)
    private short dueSoonDays = DEFAULT_DUE_SOON_DAYS;

    @Column(name = "overdue_repeat_days", nullable = false)
    private short overdueRepeatDays = DEFAULT_OVERDUE_REPEAT_DAYS;

    @Column(name = "tenants_included", nullable = false)
    private boolean tenantsIncluded = true;

    @Column(name = "resident_bill_payment", nullable = false)
    private boolean residentBillPayment = true;

    public SocietyNotificationSettings() {}

    public boolean isAutoDuesReminders() {
        return autoDuesReminders;
    }

    public void setAutoDuesReminders(boolean autoDuesReminders) {
        this.autoDuesReminders = autoDuesReminders;
    }

    public short getDueSoonDays() {
        return dueSoonDays;
    }

    public void setDueSoonDays(short dueSoonDays) {
        this.dueSoonDays = dueSoonDays;
    }

    public short getOverdueRepeatDays() {
        return overdueRepeatDays;
    }

    public void setOverdueRepeatDays(short overdueRepeatDays) {
        this.overdueRepeatDays = overdueRepeatDays;
    }

    public boolean isTenantsIncluded() {
        return tenantsIncluded;
    }

    public void setTenantsIncluded(boolean tenantsIncluded) {
        this.tenantsIncluded = tenantsIncluded;
    }

    public boolean isResidentBillPayment() {
        return residentBillPayment;
    }

    public void setResidentBillPayment(boolean residentBillPayment) {
        this.residentBillPayment = residentBillPayment;
    }
}
