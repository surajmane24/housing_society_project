package com.hsp.report.service;

import com.hsp.billing.dto.PaymentTotals;
import com.hsp.billing.service.BillingFigures;
import com.hsp.common.security.CurrentUser;
import com.hsp.common.security.Permission;
import com.hsp.common.time.ReportPeriod;
import com.hsp.complaint.service.ComplaintFigures;
import com.hsp.complaint.service.ComplaintQueryService;
import com.hsp.expense.dto.ExpenseSummary.CategoryRow;
import com.hsp.expense.dto.ExpenseSummary.CountAndAmount;
import com.hsp.expense.service.ExpenseFigures;
import com.hsp.report.dto.DashboardCollections;
import com.hsp.report.dto.DashboardCollections.MoneyReceived;
import com.hsp.report.dto.DashboardComplaints;
import com.hsp.report.dto.DashboardIncomeExpenses;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.YearMonth;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The three parts of the dashboard (F-012 US-3 to US-7). It puts the answers of the figure services together and adds up nothing itself (BR-3).
 *
 * <p>The figure services check no permission. The permission of the address decides who gets an answer; a second one is asked here only to leave a figure out, and
 * before the figure is worked out (design 7.2). A month of the future or more than 59 months back is refused.
 */
@Service
@Transactional(readOnly = true)
public class DashboardService {

    private final BillingFigures billing;
    private final ExpenseFigures expenses;
    private final ComplaintFigures complaints;
    private final ComplaintQueryService complaintQueries;
    private final Clock clock;

    public DashboardService(BillingFigures billing, ExpenseFigures expenses, ComplaintFigures complaints, ComplaintQueryService complaintQueries, Clock clock) {
        this.billing = billing;
        this.expenses = expenses;
        this.complaints = complaints;
        this.complaintQueries = complaintQueries;
        this.clock = clock;
    }

    /** For a person with {@code DUES_VIEW}; {@code billed} needs {@code BILLS_VIEW} too. */
    public DashboardCollections collections(CurrentUser caller, YearMonth month) {
        ReportPeriod p = ReportPeriod.month(month, clock);
        PaymentTotals received = billing.received(p.from(), p.to());
        return new DashboardCollections(YearMonth.from(p.from()), clock.instant(), caller.can(Permission.BILLS_VIEW) ? billing.billed(p.from(), p.to()) : null,
                new MoneyReceived(received.liveCount(), received.liveTotal()), billing.dues());
    }

    /** For a person with {@code EXPENSES_VIEW}; {@code received} and {@code receivedMinusSpent} need {@code DUES_VIEW} too. */
    public DashboardIncomeExpenses incomeExpenses(CurrentUser caller, YearMonth month) {
        ReportPeriod p = ReportPeriod.month(month, clock);
        YearMonth m = YearMonth.from(p.from());
        List<CategoryRow> byCategory = expenses.countedByCategory(m);
        CountAndAmount spent = ExpenseFigures.total(byCategory);
        BigDecimal received = caller.can(Permission.DUES_VIEW) ? billing.received(p.from(), p.to()).liveTotal() : null;
        return new DashboardIncomeExpenses(m, spent, expenses.waiting(m), byCategory, received, received == null ? null : received.subtract(spent.amount()));
    }

    /** For a person with {@code COMPLAINTS_MANAGE}. */
    public DashboardComplaints complaints(YearMonth month) {
        ReportPeriod p = ReportPeriod.month(month, clock);
        return new DashboardComplaints(YearMonth.from(p.from()), clock.instant(), complaintQueries.figures(), complaints.raised(p.from(), p.to()).total(), complaints.closed(p.from(), p.to()));
    }
}
