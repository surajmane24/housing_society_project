package com.hsp.billing.service;

import com.hsp.common.security.Role;
import com.hsp.notification.api.Categories;
import com.hsp.notification.api.Channel;
import com.hsp.notification.api.NotificationCategory;
import com.hsp.notification.api.NotificationTypeDefinition;
import com.hsp.notification.api.SocietySwitch;
import java.util.EnumSet;
import java.util.Set;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * The money Notification types of F-004 and F-005, contributed to F-010 (design 5.8, recipe 2.3): the relation-bound Category "Bills &
 * payments" (R-6a) and eight types. The seven resident types go to the Owners and Tenants of the flat who may see the item; their
 * Recipients and amounts come from {@link BillingNotificationAudience} at processing time (BR-5, BR-6, C-3). Templates are in
 * {@code notifications*.properties}.
 */
@Configuration
public class BillingNotificationTypes {

    public static final String DUES_REMINDER = "DUES_REMINDER";
    public static final String DUES_DUE_SOON = "DUES_DUE_SOON";
    public static final String DUES_OVERDUE = "DUES_OVERDUE";
    public static final String BILL_ISSUED = "BILL_ISSUED";
    /** F-006: a one-time bill. Exactly one of this and {@link #BILL_ISSUED} per bill. */
    public static final String CHARGE_ISSUED = "CHARGE_ISSUED";
    public static final String PAYMENT_RECORDED = "PAYMENT_RECORDED";
    public static final String PAYMENT_REVERSED = "PAYMENT_REVERSED";
    public static final String BILL_RUN_FAILED = "BILL_RUN_FAILED";

    /** The three Dues reminder kinds (BR-13: one of any kind per flat per 24 h; "Last reminder", AC-13.6). */
    public static final Set<String> DUES_TYPES = Set.of(DUES_REMINDER, DUES_DUE_SOON, DUES_OVERDUE);

    /** The resident money types refined by {@link BillingNotificationAudience}. */
    public static final Set<String> RESIDENT_TYPES = Set.of(DUES_REMINDER, DUES_DUE_SOON, DUES_OVERDUE, BILL_ISSUED, CHARGE_ISSUED, PAYMENT_RECORDED, PAYMENT_REVERSED);

    private static final Channel[] ALL = {Channel.IN_APP, Channel.PUSH, Channel.EMAIL};

    /** "Bills & payments": Owners, Tenants and the committee roles in their settings (AC-9.6); relation-bound (R-6a). */
    @Bean
    public NotificationCategory billsPaymentsCategory() {
        return NotificationCategory.of(Categories.BILLS_PAYMENTS, false, true,
                EnumSet.of(Role.OWNER, Role.TENANT, Role.SOCIETY_ADMIN, Role.TREASURER, Role.COMMITTEE_MEMBER)).asRelationBound();
    }

    @Bean
    public NotificationTypeDefinition duesReminderType() {
        return NotificationTypeDefinition.of(DUES_REMINDER, Categories.BILLS_PAYMENTS).channels(ALL).placeholders("society", "flat", "total", "overdue", "date")
                .switches(SocietySwitch.TENANTS).build();
    }

    @Bean
    public NotificationTypeDefinition duesOverdueType() {
        return NotificationTypeDefinition.of(DUES_OVERDUE, Categories.BILLS_PAYMENTS).channels(ALL).placeholders("society", "flat", "total", "overdue", "date")
                .switches(SocietySwitch.TENANTS).build();
    }

    @Bean
    public NotificationTypeDefinition duesDueSoonType() {
        return NotificationTypeDefinition.of(DUES_DUE_SOON, Categories.BILLS_PAYMENTS).channels(ALL).placeholders("amount", "flat", "dueDate")
                .switches(SocietySwitch.TENANTS).build();
    }

    @Bean
    public NotificationTypeDefinition billIssuedType() {
        return NotificationTypeDefinition.of(BILL_ISSUED, Categories.BILLS_PAYMENTS).channels(ALL).placeholders("flat", "month", "total", "dueDate")
                .switches(SocietySwitch.TENANTS, SocietySwitch.RESIDENT_BILL_PAYMENT).build();
    }

    @Bean
    public NotificationTypeDefinition chargeIssuedType() {
        return NotificationTypeDefinition.of(CHARGE_ISSUED, Categories.BILLS_PAYMENTS).channels(ALL).placeholders("flat", "title", "total", "dueDate")
                .switches(SocietySwitch.TENANTS, SocietySwitch.RESIDENT_BILL_PAYMENT).build();
    }

    @Bean
    public NotificationTypeDefinition paymentRecordedType() {
        return NotificationTypeDefinition.of(PAYMENT_RECORDED, Categories.BILLS_PAYMENTS).channels(ALL).placeholders("amount", "flat", "receiptNumber")
                .switches(SocietySwitch.TENANTS, SocietySwitch.RESIDENT_BILL_PAYMENT).build();
    }

    @Bean
    public NotificationTypeDefinition paymentReversedType() {
        return NotificationTypeDefinition.of(PAYMENT_REVERSED, Categories.BILLS_PAYMENTS).channels(ALL).placeholders("receiptNumber", "flat", "reversalKind")
                .switches(SocietySwitch.TENANTS, SocietySwitch.RESIDENT_BILL_PAYMENT).build();
    }

    /** Committee alert: every Society Admin and Treasurer, always (AC-17.4, AC-17.5); only for automatic runs (R-8). */
    @Bean
    public NotificationTypeDefinition billRunFailedType() {
        return NotificationTypeDefinition.of(BILL_RUN_FAILED, Categories.COMMITTEE_ALERTS).channels(ALL).placeholders("month").build();
    }
}
