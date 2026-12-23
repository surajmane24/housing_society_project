package com.hsp.expense.service;

import com.hsp.expense.entity.ExpenseSettings;
import com.hsp.expense.repository.ExpenseSettingsRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** "Expenses need approval by a second person" (F-007 US-5). */
@Service
public class ExpenseSettingsService {

    private final ExpenseSettingsRepository settings;

    public ExpenseSettingsService(ExpenseSettingsRepository settings) {
        this.settings = settings;
    }

    /** Off until somebody saved the setting (AC-5.1). A save of an expense asks this after {@link ExpenseLock} (trap 1). */
    @Transactional(readOnly = true)
    public boolean approvalRequired() {
        return settings.findFirstBy().map(ExpenseSettings::isApprovalRequired).orElse(false);
    }
}
