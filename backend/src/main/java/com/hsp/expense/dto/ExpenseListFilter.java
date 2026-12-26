package com.hsp.expense.dto;

import com.hsp.expense.entity.ExpenseCategory;
import com.hsp.expense.entity.ExpenseStatus;
import java.time.YearMonth;
import java.util.Collection;

/**
 * What the committee looks for in the expenses list.
 *
 * @param month         of the expense date; null = all months. Not together with {@code financialYear}
 * @param financialYear of the expense date, for example {@code 2026-27} (F-012 AC-10.3); null = all
 * @param statuses      null or empty = all
 * @param search        2 to 100 characters in vendor, description or bill number, in any case; blank = absent
 */
public record ExpenseListFilter(YearMonth month, String financialYear, ExpenseCategory category, Collection<ExpenseStatus> statuses, String search) {

    /** What somebody typed into the search box may be a name. */
    @Override
    public String toString() {
        return "ExpenseListFilter";
    }
}
