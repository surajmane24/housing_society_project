package com.hsp.expense.service;

import com.hsp.common.security.Role;
import com.hsp.common.time.DateText;
import com.hsp.expense.entity.Expense;
import com.hsp.expense.entity.ExpenseStatus;
import com.hsp.notification.api.NotificationRequest;
import com.hsp.notification.api.NotificationService;
import com.hsp.notification.api.RecipientRule;
import com.hsp.notification.api.Source;
import com.hsp.notification.api.Value;
import com.hsp.people.service.NotificationContacts.ContactFacts;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * The requests of design 8.1, written in the transaction of the save or the decision: nothing is sent when that is rolled back. The number of the
 * submission is in the key, so there is one message per submission and one per decision, however often a request arrives (AC-8.4).
 */
@Component
class ExpenseNotifications {

    private final NotificationService notifications;

    ExpenseNotifications(NotificationService notifications) {
        this.notifications = notifications;
    }

    /** AC-8.1: to every other Admin and Treasurer; only for a save that sent the expense, not for a correction while it waits. */
    void approvalNeeded(Expense e) {
        notifications.request(NotificationRequest.of(ExpenseNotificationTypes.EXPENSE_APPROVAL_NEEDED).key("expense:" + e.getId() + ":sent:" + e.getSubmissionNo()).source(source(e))
                .recipients(RecipientRule.societyRoles(Role.SOCIETY_ADMIN, Role.TREASURER)).value("vendor", Value.text(e.getVendor())).value("amount", Value.money(e.getAmount()))
                .value("category", Value.label("notification.expenseCategory." + e.getCategory().name())).build());
    }

    /** AC-8.2: to the Sender. The reason of a rejection is never in the message, only that there is one. */
    void decided(Expense e) {
        boolean rejected = e.getStatus() == ExpenseStatus.REJECTED;
        notifications.request(NotificationRequest.of(ExpenseNotificationTypes.EXPENSE_DECIDED).key("expense:" + e.getId() + ":decided:" + e.getSubmissionNo()).source(source(e))
                .recipients(RecipientRule.persons(e.getSenderMemberId())).value("decision", Value.label("notification.expenseDecision." + e.getStatus().name()))
                .value("vendor", Value.text(e.getVendor())).value("amount", Value.money(e.getAmount()))
                .value("hint", rejected ? Value.label("notification.expenseDecision.hint") : Value.omit()).build());
    }

    /**
     * B-060 (default D-2): to every other Active Society Admin and Treasurer, one message for each real change: the key is the audit row of the change.
     *
     * @param approvers who can approve at this moment
     */
    void approvalSwitched(UUID auditId, boolean on, Instant at, UUID switchedBy, String who, List<ContactFacts> approvers) {
        UUID[] others = approvers.stream().map(ContactFacts::memberId).filter(id -> !id.equals(switchedBy)).toArray(UUID[]::new);
        if (others.length == 0) {
            return;
        }
        String state = on ? "on" : "off";
        notifications.request(NotificationRequest.of(ExpenseNotificationTypes.EXPENSE_APPROVAL_SWITCHED).key("expense-approval:" + auditId).recipients(RecipientRule.persons(others))
                .value("who", Value.text(who)).value("state", Value.label("notification.expenseApproval." + state)).value("when", Value.text(DateText.dateTime(at)))
                .value("effect", Value.label("notification.expenseApproval.effect." + state)).requestedBy(switchedBy).build());
    }

    private static Source source(Expense e) {
        return Source.of(ExpenseNotificationTypes.SOURCE_KIND, e.getId());
    }
}
