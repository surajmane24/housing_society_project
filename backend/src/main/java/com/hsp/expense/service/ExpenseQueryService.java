package com.hsp.expense.service;

import com.hsp.common.error.FieldViolation;
import com.hsp.common.error.NotFoundException;
import com.hsp.common.paging.PageQuery;
import com.hsp.common.text.SearchText;
import com.hsp.common.text.TextRules;
import com.hsp.common.time.BusinessTime;
import com.hsp.common.time.FinancialYear;
import com.hsp.common.time.ReportPeriod;
import com.hsp.expense.dto.ExpenseDetails;
import com.hsp.expense.dto.ExpenseListFilter;
import com.hsp.expense.dto.ExpenseListItem;
import com.hsp.expense.dto.ExpensePage;
import com.hsp.expense.dto.ExpenseSummary;
import com.hsp.expense.dto.ExpenseSummary.CategoryRow;
import com.hsp.expense.dto.ExpenseSummary.CountAndAmount;
import com.hsp.expense.dto.ExpenseSummary.MonthAmount;
import com.hsp.expense.dto.ExpenseSummary.Year;
import com.hsp.expense.entity.Expense;
import com.hsp.expense.entity.ExpenseCategory;
import com.hsp.expense.entity.ExpenseStatus;
import com.hsp.expense.repository.ExpenseRepository;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** The list, the details and the summary of expenses (F-007 US-3, US-7; E1, E2, E8). */
@Service
@Transactional(readOnly = true)
public class ExpenseQueryService {

    /** An expense date is at most 365 days old when it is saved, so these limits only stop nonsense. */
    private static final YearMonth FIRST_MONTH = YearMonth.of(2000, 1);
    private static final YearMonth LAST_MONTH = YearMonth.of(2099, 12);
    private static final int SEARCH_MIN = 2;
    private static final int SEARCH_MAX = 100;

    private final ExpenseRepository expenses;
    private final ExpenseFigures figures;
    private final ExpenseFiles files;
    private final ExpenseViews views;
    private final Clock clock;

    public ExpenseQueryService(ExpenseRepository expenses, ExpenseFigures figures, ExpenseFiles files, ExpenseViews views, Clock clock) {
        this.expenses = expenses;
        this.figures = figures;
        this.files = files;
        this.views = views;
        this.clock = clock;
    }

    /** What the queries of {@link ExpenseRepository#FILTER} need; the same for the list, its sum and its file. {@code search} is a pattern in lower case. */
    record Match(LocalDate from, LocalDate to, Set<ExpenseCategory> categories, Set<ExpenseStatus> statuses, String search) {

        @Override
        public String toString() {
            return "Match";
        }
    }

    /** @throws com.hsp.common.error.HspException for a wrong period or search text; names all wrong fields at once */
    Match match(ExpenseListFilter filter) {
        YearMonth month = filter.month();
        String search = filter.search();
        List<FieldViolation> problems = new ArrayList<>();
        checkMonth(problems, month);
        checkFinancialYear(problems, filter);
        checkSearch(problems, search);
        ExpenseRules.require(problems);
        ReportPeriod year = filter.financialYear() == null ? null : ReportPeriod.financialYear(filter.financialYear(), clock);
        LocalDate from = year != null ? year.from() : (month == null ? FIRST_MONTH : month).atDay(1);
        LocalDate to = year != null ? year.to() : (month == null ? LAST_MONTH : month).atEndOfMonth();
        Set<ExpenseCategory> categories = filter.category() == null ? EnumSet.allOf(ExpenseCategory.class) : EnumSet.of(filter.category());
        Set<ExpenseStatus> wanted = filter.chosenStatuses();
        if (wanted.isEmpty()) {
            wanted = EnumSet.allOf(ExpenseStatus.class);
        }
        return new Match(from, to, categories, wanted, search == null || search.isBlank() ? "%" : SearchText.contains(search));
    }

    /** The order of the list, also of its file. */
    static Pageable pageable(PageQuery page) {
        return page.toPageable(Map.of(), Sort.by(Sort.Direction.DESC, "expenseDate"), "id");
    }

    /** @param callerId for the number of expenses that wait for him */
    public ExpensePage list(ExpenseListFilter filter, PageQuery page, UUID callerId) {
        Match m = match(filter);
        Page<Expense> found = expenses.find(m.from(), m.to(), m.categories(), m.statuses(), m.search(), pageable(page));
        BigDecimal total = expenses.sumOf(m.from(), m.to(), m.categories(), m.statuses(), m.search(), ExpenseStatus.COUNTED);
        Map<UUID, Integer> bills = files.counts(found.map(Expense::getId).getContent());
        List<ExpenseListItem> items = found.map(e -> new ExpenseListItem(e.getId(), e.getExpenseDate(), e.getCategory(), e.getVendor(), e.getDescription(), e.getAmount(), e.getStatus(),
                bills.get(e.getId()))).getContent();
        return new ExpensePage(items, found.getNumber(), found.getSize(), found.getTotalElements(), total.setScale(2), expenses.countWaitingOfOthers(callerId));
    }

    public ExpenseDetails get(UUID id, UUID callerId) {
        return views.details(expenses.findById(id).orElseThrow(() -> new NotFoundException("Expense not found")), callerId);
    }

    /** @param month absent = the current month in India */
    public ExpenseSummary summary(YearMonth month) {
        List<FieldViolation> problems = new ArrayList<>();
        checkMonth(problems, month);
        ExpenseRules.require(problems);
        YearMonth m = month == null ? YearMonth.from(BusinessTime.today(clock)) : month;
        List<CategoryRow> rows = figures.countedByCategory(m);
        CountAndAmount total = ExpenseFigures.total(rows);
        YearMonth april = YearMonth.from(FinancialYear.firstDay(m.atDay(1)));
        List<MonthAmount> months = figures.countedByMonth(april, april.plusMonths(11)).entrySet().stream().map(e -> new MonthAmount(e.getKey(), e.getValue())).toList();
        return new ExpenseSummary(m, rows, total, figures.waiting(m), new Year(FinancialYear.of(m.atDay(1)), months, sum(months.stream().map(MonthAmount::amount).toList())));
    }

    private static BigDecimal sum(List<BigDecimal> amounts) {
        return amounts.stream().reduce(new BigDecimal("0.00"), BigDecimal::add);
    }

    private static void checkMonth(List<FieldViolation> problems, YearMonth month) {
        if (month != null && (month.isBefore(FIRST_MONTH) || month.isAfter(LAST_MONTH))) {
            problems.add(new FieldViolation("month", "validation.monthRange", Map.of("min", FIRST_MONTH.toString(), "max", LAST_MONTH.toString())));
        }
    }

    /** F-012 AC-10.3: one of the two at a time. */
    private void checkFinancialYear(List<FieldViolation> problems, ExpenseListFilter filter) {
        if (filter.month() != null && filter.financialYear() != null) {
            problems.add(ReportPeriod.onlyOne());
            return;
        }
        FieldViolation problem = ReportPeriod.problemOfFinancialYear(filter.financialYear(), clock);
        if (problem != null) {
            problems.add(problem);
        }
    }

    private static void checkSearch(List<FieldViolation> problems, String search) {
        if (search == null || search.isBlank()) {
            return;
        }
        String s = search.strip();
        int length = s.codePointCount(0, s.length());
        if (!TextRules.isSafe(s)) {
            problems.add(new FieldViolation("search", "validation.text")); // also NUL, which the database cannot take
        } else if (length < SEARCH_MIN || length > SEARCH_MAX) {
            problems.add(FieldViolation.size("search", SEARCH_MIN, SEARCH_MAX));
        }
    }
}
