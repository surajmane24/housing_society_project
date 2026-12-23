package com.hsp.expense.dto;

import jakarta.validation.constraints.NotNull;

/** Approves the expense in the version the person saw: he approves exactly that (AC-6.4). */
public record ExpenseApproveRequest(@NotNull(message = "{validation.required}") Long version) {}
