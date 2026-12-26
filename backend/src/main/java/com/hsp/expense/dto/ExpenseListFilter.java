package com.hsp.expense.dto;

import com.hsp.expense.entity.ExpenseCategory;
import com.hsp.expense.entity.ExpenseStatus;
import java.time.YearMonth;
import java.util.Collection;
import java.util.EnumSet;
import java.util.Objects;
import java.util.Set;

/**
 * What the committee looks for in the expenses list.
 *
 * @param month         of the expense date; null = all months. Not together with {@code financialYear}
 * @param financialYear of the expense date, for example {@code 2026-27} (F-012 AC-10.3); null = all
 * @param statuses      null or empty = all
 * @param search        2 to 100 characters in vendor, description or bill number, in any case; blank = absent
 */
public record ExpenseListFilter(YearMonth month, String financialYear, ExpenseCategory category, Collection<ExpenseStatus> statuses, String search) {

    /** Empty: all. In the order of the enum. */
    public Set<ExpenseStatus> chosenStatuses() {
        Set<ExpenseStatus> chosen = EnumSet.noneOf(ExpenseStatus.class);
        if (statuses != null) {
            statuses.stream().filter(Objects::nonNull).forEach(chosen::add);
        }
        return chosen;
    }

    /** What somebody typed into the search box may be a name. */
    @Override
    public String toString() {
        return "ExpenseListFilter";
    }
}
