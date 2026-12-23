package com.hsp.billing.service;

import com.hsp.billing.entity.Payment;
import com.hsp.billing.entity.ReversalKind;
import com.hsp.billing.repository.BillRepository;
import com.hsp.common.security.Role;
import com.hsp.flat.entity.LinkRelation;
import com.hsp.notification.api.NotificationRequest;
import com.hsp.notification.api.NotificationService;
import com.hsp.notification.api.RecipientRule;
import com.hsp.notification.api.Source;
import com.hsp.notification.api.SourceKinds;
import com.hsp.notification.api.Value;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * F-010 design 8.1: the requests billing writes in its own transaction (one insert each, trap 1). Who gets them and with which figures
 * is decided later by {@link BillingNotificationAudience}; here only the facts of the event go in. Bill cancellation, late-fee waiver and
 * opening-balance changes send nothing (Q4, E-10).
 */
@Component
public class BillingNotifications {

    private final NotificationService notifications;
    private final BillRepository bills;

    public BillingNotifications(NotificationService notifications, BillRepository bills) {
        this.notifications = notifications;
        this.bills = bills;
    }

    private static RecipientRule ownersAndTenants(UUID flat) {
        return RecipientRule.flatResidents(flat, LinkRelation.OWNER, LinkRelation.TENANT);
    }

    /** One {@code BILL_ISSUED} per bill of the run, key {@code bill:<id>} (AC-17.1). */
    public void billsIssued(UUID runId, YearMonth month, LocalDate dueDate) {
        List<NotificationRequest> requests = bills.idsAndFlatsOfRun(runId).stream()
                .map(b -> NotificationRequest.of(BillingNotificationTypes.BILL_ISSUED).key("bill:" + b.getId()).source(Source.of(SourceKinds.BILL, b.getId()))
                        .flat(b.getFlatId()).recipients(ownersAndTenants(b.getFlatId())).value("month", Value.month(month))
                        .value("total", Value.money(b.getTotal())).value("dueDate", Value.date(dueDate)).build())
                .toList();
        if (!requests.isEmpty()) {
            notifications.requestAll(requests);
        }
    }

    /** One {@code CHARGE_ISSUED} per bill of a one-time charge, key {@code bill:<id>} (F-006 AC-7.1); the title goes in as typed. */
    public void chargeIssued(UUID chargeId, String title, LocalDate dueDate) {
        List<NotificationRequest> requests = bills.chargeBills(chargeId).stream()
                .map(b -> NotificationRequest.of(BillingNotificationTypes.CHARGE_ISSUED).key("bill:" + b.getId()).source(Source.of(SourceKinds.BILL, b.getId()))
                        .flat(b.getFlatId()).recipients(ownersAndTenants(b.getFlatId())).value("title", Value.text(title))
                        .value("total", Value.money(b.getTotal())).value("dueDate", Value.date(dueDate)).build())
                .toList();
        if (!requests.isEmpty()) {
            notifications.requestAll(requests);
        }
    }

    /** {@code BILL_RUN_FAILED} to every Society Admin and Treasurer, key {@code month:<m>:<today>} (AC-17.4, R-8: automatic runs only). */
    public void billRunFailed(UUID runId, YearMonth month, LocalDate today) {
        notifications.request(NotificationRequest.of(BillingNotificationTypes.BILL_RUN_FAILED).key("month:" + month + ":" + today)
                .source(Source.of(SourceKinds.BILL_RUN, runId)).recipients(RecipientRule.societyRoles(Role.SOCIETY_ADMIN, Role.TREASURER))
                .value("month", Value.month(month)).build());
    }

    /** {@code PAYMENT_RECORDED}, key {@code payment:<id>} (AC-17.2); only for a newly saved payment. */
    public void paymentRecorded(Payment p) {
        notifications.request(NotificationRequest.of(BillingNotificationTypes.PAYMENT_RECORDED).key("payment:" + p.getId())
                .source(Source.of(SourceKinds.PAYMENT, p.getId())).flat(p.getFlatId()).recipients(ownersAndTenants(p.getFlatId()))
                .value("amount", Value.money(p.getAmount())).value("receiptNumber", Value.text(p.getReceiptNumber())).build());
    }

    /** {@code PAYMENT_REVERSED}, key {@code payment:<id>} (AC-17.3): the kind as a label, never the typed reason. */
    public void paymentReversed(Payment p, ReversalKind kind) {
        notifications.request(NotificationRequest.of(BillingNotificationTypes.PAYMENT_REVERSED).key("payment:" + p.getId())
                .source(Source.of(SourceKinds.PAYMENT, p.getId())).flat(p.getFlatId()).recipients(ownersAndTenants(p.getFlatId()))
                .value("receiptNumber", Value.text(p.getReceiptNumber())).value("reversalKind", Value.label("notification.reversalKind." + kind.name())).build());
    }
}
