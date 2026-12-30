package com.hsp.expense.service;

import com.hsp.expense.dto.ExpenseSummary.CategoryRow;
import com.hsp.expense.dto.ExpenseSummary.CountAndAmount;
import com.hsp.expense.entity.ExpenseStatus;
import com.hsp.expense.repository.ExpenseRepository;
import com.hsp.expense.repository.ExpenseRepository.Sum;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.Comparator;
import java.util.List;
import java.util.SortedMap;
import java.util.TreeMap;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * What the society spent, by the expense date (F-007 C-2; BR-10, BR-11). The only place that adds up expenses: the summary uses it, and so
 * do the dashboard and the reports of F-012; every later screen must too, so all of them agree. Exact decimal sums made by the database, never stored (AC-7.8). The caller
 * decides who may see them.
 */
@Service
@Transactional(readOnly = true)
public class ExpenseFigures {

    private static final BigDecimal ZERO = new BigDecimal("0.00");

    private final ExpenseRepository expenses;

    public ExpenseFigures(ExpenseRepository expenses) {
        this.expenses = expenses;
    }

    /** The categories that have counted expenses in the month, in the order of the categories. */
    public List<CategoryRow> countedByCategory(YearMonth month) {
        return countedByCategory(month.atDay(1), month.atEndOfMonth());
    }

    /** The same for expense dates from the first to the last day, both included. */
    public List<CategoryRow> countedByCategory(LocalDate from, LocalDate to) {
        return expenses.sumByCategory(from, to, ExpenseStatus.COUNTED).stream().map(s -> new CategoryRow(s.category(), s.count(), s.amount()))
                .sorted(Comparator.comparing(CategoryRow::category)).toList();
    }

    /** All rows together. */
    public static CountAndAmount total(List<CategoryRow> rows) {
        return new CountAndAmount(rows.stream().mapToLong(CategoryRow::count).sum(), rows.stream().map(CategoryRow::amount).reduce(ZERO, BigDecimal::add));
    }

    /** Every month from the first to the last, both included; 0.00 for a month without counted expenses. */
    public SortedMap<YearMonth, BigDecimal> countedByMonth(YearMonth first, YearMonth last) {
        SortedMap<YearMonth, BigDecimal> months = new TreeMap<>();
        for (YearMonth m = first; !m.isAfter(last); m = m.plusMonths(1)) {
            months.put(m, ZERO);
        }
        expenses.sumByMonth(first.atDay(1), last.atEndOfMonth(), ExpenseStatus.COUNTED).forEach(s -> months.put(YearMonth.of(s.year(), s.month()), s.amount()));
        return months;
    }

    /** The expenses of the month that wait for approval: in no other figure (AC-7.2). */
    public CountAndAmount waiting(YearMonth month) {
        Sum s = expenses.sumOfStatus(month.atDay(1), month.atEndOfMonth(), ExpenseStatus.WAITING_APPROVAL);
        return new CountAndAmount(s.count(), s.amount() == null ? ZERO : s.amount());
    }
}
