package com.hsp.expense.entity;

/** The fixed list of BR-6, in the order of every list and summary. A new one needs a migration ({@code ck_expense_category}). */
public enum ExpenseCategory {
    ELECTRICITY,
    WATER,
    SECURITY,
    HOUSEKEEPING,
    REPAIRS_MAINTENANCE,
    LIFT,
    STAFF_SALARIES,
    GARDEN_PEST_CONTROL,
    INSURANCE,
    TAXES_STATUTORY,
    AUDIT_LEGAL_PROFESSIONAL,
    EVENTS_FESTIVALS,
    OFFICE_BANK_CHARGES,
    OTHER
}
