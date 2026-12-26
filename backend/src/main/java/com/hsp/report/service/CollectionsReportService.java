package com.hsp.report.service;

import com.hsp.billing.service.BillingFigures;
import com.hsp.common.security.CurrentUser;
import com.hsp.common.security.Permission;
import com.hsp.common.time.ReportPeriod;
import com.hsp.expense.dto.ExpenseSummary.CategoryRow;
import com.hsp.expense.service.ExpenseFigures;
import com.hsp.report.dto.CollectionsReport;
import com.hsp.report.dto.CollectionsReport.Amounts;
import com.hsp.report.dto.CollectionsReport.MonthRow;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The report "Collections and expenses" of a financial year (F-012 US-4, US-5; E4). Every cell comes from the same call as the dashboard figure of that month, so
 * the two cannot differ (AC-4.9). A second permission only leaves figures out, and is asked before they are worked out (design 7.2).
 */
@Service
@Transactional(readOnly = true)
public class CollectionsReportService {

    private static final BigDecimal ZERO = new BigDecimal("0.00");

    private final BillingFigures billing;
    private final ExpenseFigures expenses;
    private final Clock clock;

    public CollectionsReportService(BillingFigures billing, ExpenseFigures expenses, Clock clock) {
        this.billing = billing;
        this.expenses = expenses;
        this.clock = clock;
    }

    /**
     * For a person with {@code DUES_VIEW}; what was billed needs {@code BILLS_VIEW} too, what was spent {@code EXPENSES_VIEW}.
     *
     * @param financialYear null: the current one
     */
    public CollectionsReport report(CurrentUser caller, String financialYear) {
        ReportPeriod year = ReportPeriod.financialYear(financialYear, clock);
        List<YearMonth> months = year.months(clock);
        YearMonth last = months.getLast();
        boolean bills = caller.can(Permission.BILLS_VIEW);
        Map<YearMonth, BigDecimal> spentByMonth = caller.can(Permission.EXPENSES_VIEW) ? expenses.countedByMonth(months.getFirst(), last) : null;
        List<CategoryRow> byCategory = spentByMonth == null ? null : expenses.countedByCategory(year.from(), last.atEndOfMonth());
        List<MonthRow> rows = months.stream().map(m -> {
            BigDecimal received = billing.received(m.atDay(1), m.atEndOfMonth()).liveTotal();
            BigDecimal spent = spentByMonth == null ? null : spentByMonth.get(m);
            return new MonthRow(m, bills ? billing.billed(m.atDay(1), m.atEndOfMonth()).total() : null, received, spent, spent == null ? null : received.subtract(spent));
        }).toList();
        Amounts total = new Amounts(sum(rows, MonthRow::billed), sum(rows, MonthRow::received), sum(rows, MonthRow::spent), sum(rows, MonthRow::receivedMinusSpent));
        return new CollectionsReport(year.value(), clock.instant(), rows, total, byCategory, byCategory == null ? null : ExpenseFigures.total(byCategory).amount(), billing.dues());
    }

    /** Null when the column was left out. */
    private static BigDecimal sum(List<MonthRow> rows, Function<MonthRow, BigDecimal> column) {
        return column.apply(rows.getFirst()) == null ? null : rows.stream().map(column).reduce(ZERO, BigDecimal::add);
    }
}
