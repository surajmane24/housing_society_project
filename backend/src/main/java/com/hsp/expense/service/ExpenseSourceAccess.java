package com.hsp.expense.service;

import com.hsp.expense.repository.ExpenseRepository;
import com.hsp.notification.api.NotificationSourceAccess;
import com.hsp.notification.api.Source;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** AC-8.3: "Open" is offered while the person may see expenses; a cancelled expense still opens. */
@Component
class ExpenseSourceAccess implements NotificationSourceAccess {

    private final ExpenseRepository expenses;
    private final ExpenseViewers viewers;

    ExpenseSourceAccess(ExpenseRepository expenses, ExpenseViewers viewers) {
        this.expenses = expenses;
        this.viewers = viewers;
    }

    @Override
    public Set<String> sourceKinds() {
        return Set.of(ExpenseNotificationTypes.SOURCE_KIND);
    }

    @Override
    @Transactional(readOnly = true)
    public boolean available(UUID memberId, Source source) {
        return viewers.among(List.of(memberId)).contains(memberId) && expenses.existsById(source.id());
    }
}
