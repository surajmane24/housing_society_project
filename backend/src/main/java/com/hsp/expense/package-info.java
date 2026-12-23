/**
 * What the society spends (F-007): expenses with their bill files, the monthly figures and the approval by a second person. An expense is the
 * society's, never a flat's (BR-1). This module never uses billing (guard rail {@code EXPENSE_DOES_NOT_USE_BILLING}); files are kept by
 * {@code com.hsp.common.storage}. Other features read figures through {@code ExpenseFigures} only.
 */
package com.hsp.expense;
