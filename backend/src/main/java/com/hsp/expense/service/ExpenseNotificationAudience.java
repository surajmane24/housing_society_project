package com.hsp.expense.service;

import com.hsp.expense.entity.Expense;
import com.hsp.expense.entity.ExpenseStatus;
import com.hsp.expense.repository.ExpenseRepository;
import com.hsp.notification.api.NotificationAudience;
import com.hsp.notification.api.Recipient;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * Who gets a message about an expense, decided when it is processed (design 8.1): "waits for approval" everybody but the Sender, and nobody any
 * more when it does not wait now; "approved / rejected" the Sender; "approval switched" (B-060) the ones named by the request. Always only a person who may still see expenses.
 */
@Component
class ExpenseNotificationAudience implements NotificationAudience {

    private final ExpenseRepository expenses;
    private final ExpenseViewers viewers;

    ExpenseNotificationAudience(ExpenseRepository expenses, ExpenseViewers viewers) {
        this.expenses = expenses;
        this.viewers = viewers;
    }

    @Override
    public Set<String> types() {
        return Set.of(ExpenseNotificationTypes.EXPENSE_APPROVAL_NEEDED, ExpenseNotificationTypes.EXPENSE_DECIDED, ExpenseNotificationTypes.EXPENSE_APPROVAL_SWITCHED);
    }

    @Override
    public List<Recipient> refine(AudienceRequest request, List<Recipient> candidates) {
        if (ExpenseNotificationTypes.EXPENSE_APPROVAL_SWITCHED.equals(request.type())) {
            Set<UUID> now = viewers.among(candidates.stream().map(Recipient::memberId).toList());
            return candidates.stream().filter(r -> now.contains(r.memberId())).toList();
        }
        Expense e = request.source() == null ? null : expenses.findById(request.source().id()).orElse(null);
        if (e == null) {
            return List.of();
        }
        boolean needed = ExpenseNotificationTypes.EXPENSE_APPROVAL_NEEDED.equals(request.type());
        if (needed && e.getStatus() != ExpenseStatus.WAITING_APPROVAL) {
            return List.of();
        }
        Set<UUID> allowed = viewers.among(candidates.stream().map(Recipient::memberId).toList());
        return candidates.stream().filter(r -> allowed.contains(r.memberId()) && !(needed && e.isSender(r.memberId()))).toList();
    }
}
