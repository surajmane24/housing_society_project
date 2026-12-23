package com.hsp.expense.dto;

import jakarta.validation.constraints.NotNull;

/** Switches the approval by a second person (AC-5.2). {@code version} is the one the person saw, absent when the setting was never saved. */
public record ExpenseSettingsUpdate(
        @NotNull(message = "{validation.required}") Boolean approvalRequired,
        Long version) {}
