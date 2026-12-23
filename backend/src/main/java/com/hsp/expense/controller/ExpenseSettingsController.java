package com.hsp.expense.controller;

import com.hsp.common.security.CurrentUser;
import com.hsp.expense.dto.ExpenseSettingsUpdate;
import com.hsp.expense.dto.ExpenseSettingsView;
import com.hsp.expense.service.ExpenseSettingsService;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** The approval setting (F-007 US-5; E9, E10): Admin and Treasurer see it, only a Society Admin changes it. */
@RestController
@RequestMapping("/api/v1/expense-settings")
public class ExpenseSettingsController {

    private final ExpenseSettingsService settings;

    public ExpenseSettingsController(ExpenseSettingsService settings) {
        this.settings = settings;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('EXPENSES_VIEW')")
    public ExpenseSettingsView get() {
        return settings.get();
    }

    @PutMapping
    @PreAuthorize("hasAuthority('EXPENSE_SETTINGS_MANAGE')")
    public ExpenseSettingsView save(@Valid @RequestBody ExpenseSettingsUpdate request) {
        return settings.save(CurrentUser.require(), request.approvalRequired(), request.version());
    }
}
