package com.hsp.report.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import com.hsp.billing.dto.BilledFigures;
import com.hsp.billing.dto.DuesOverview;
import com.hsp.billing.dto.DuesOverview.FlatsAndAmount;
import com.hsp.billing.dto.PaymentTotals;
import com.hsp.billing.service.BillingFigures;
import com.hsp.common.security.CurrentUser;
import com.hsp.common.security.Permission;
import com.hsp.complaint.service.ComplaintFigures;
import com.hsp.complaint.service.ComplaintQueryService;
import com.hsp.expense.dto.ExpenseSummary.CategoryRow;
import com.hsp.expense.dto.ExpenseSummary.CountAndAmount;
import com.hsp.expense.entity.ExpenseCategory;
import com.hsp.expense.service.ExpenseFigures;
import com.hsp.report.dto.CollectionsReport;
import com.hsp.report.dto.DashboardCollections;
import com.hsp.report.dto.DashboardIncomeExpenses;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * F-012 AC-5.8, design 7.2: with the roles of today everybody who may see dues may see bills and expenses too; after B-006 not. A figure the person may not see is left
 * out, and it is not even worked out.
 */
class DashboardServiceTest {

    private final BillingFigures billing = mock(BillingFigures.class);
    private final ExpenseFigures expenses = mock(ExpenseFigures.class);
    private final Clock clock = Clock.fixed(Instant.parse("2026-12-23T06:30:00Z"), ZoneOffset.UTC);
    private final DashboardService dashboard = new DashboardService(billing, expenses, mock(ComplaintFigures.class), mock(ComplaintQueryService.class), clock);
    private final CollectionsReportService report = new CollectionsReportService(billing, expenses, clock);

    private static CurrentUser may(Permission... permissions) {
        return new CurrentUser(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), Set.of(permissions));
    }

    private static BigDecimal rupees(String amount) {
        return new BigDecimal(amount);
    }

    @BeforeEach
    void figures() {
        FlatsAndAmount nobody = new FlatsAndAmount(0, rupees("0.00"));
        List<CategoryRow> spent = List.of(new CategoryRow(ExpenseCategory.WATER, 1, rupees("70.25")));
        TreeMap<YearMonth, BigDecimal> byMonth = new TreeMap<>();
        for (int m = 4; m <= 12; m++) {
            byMonth.put(YearMonth.of(2026, m), rupees(m == 12 ? "70.25" : "0.00"));
        }
        lenient().when(billing.billed(any(), any())).thenReturn(new BilledFigures(rupees("100.00"), rupees("60.00"), rupees("40.00"), rupees("5.00")));
        lenient().when(billing.received(any(), any())).thenReturn(new PaymentTotals(1, rupees("50.10")));
        lenient().when(billing.dues()).thenReturn(new DuesOverview(nobody, nobody, List.of(), nobody));
        lenient().when(expenses.countedByCategory(any(YearMonth.class))).thenReturn(spent);
        lenient().when(expenses.countedByCategory(any(LocalDate.class), any(LocalDate.class))).thenReturn(spent);
        lenient().when(expenses.countedByMonth(any(), any())).thenReturn(byMonth);
        lenient().when(expenses.waiting(any())).thenReturn(new CountAndAmount(0, rupees("0.00")));
    }

    @Test
    void duesWithoutBills() {
        DashboardCollections c = dashboard.collections(may(Permission.DUES_VIEW), null);
        assertThat(c.billed()).isNull();
        assertThat(c.received().amount()).isEqualTo("50.10");
        CollectionsReport r = report.report(may(Permission.DUES_VIEW, Permission.EXPENSES_VIEW), null);
        assertThat(r.months()).hasSize(9).allSatisfy(m -> assertThat(m.billed()).isNull()).allSatisfy(m -> assertThat(m.spent()).isNotNull());
        assertThat(r.total().billed()).isNull();
        verify(billing, never()).billed(any(), any());
        assertThat(dashboard.collections(may(Permission.DUES_VIEW, Permission.BILLS_VIEW), null).billed().total()).isEqualTo("100.00");
    }

    @Test
    void expensesWithoutDues() {
        DashboardIncomeExpenses e = dashboard.incomeExpenses(may(Permission.EXPENSES_VIEW), null);
        assertThat(e.spent().amount()).isEqualTo("70.25");
        assertThat(e.received()).isNull();
        assertThat(e.receivedMinusSpent()).as("needs both").isNull();
        verifyNoInteractions(billing);
        DashboardIncomeExpenses both = dashboard.incomeExpenses(may(Permission.EXPENSES_VIEW, Permission.DUES_VIEW), null);
        assertThat(both.received()).isEqualTo("50.10");
        assertThat(both.receivedMinusSpent()).isEqualTo("-20.15");
    }

    @Test
    void duesWithoutExpenses() {
        CollectionsReport r = report.report(may(Permission.DUES_VIEW, Permission.BILLS_VIEW), null);
        assertThat(r.months()).allSatisfy(m -> {
            assertThat(m.spent()).isNull();
            assertThat(m.receivedMinusSpent()).isNull();
            assertThat(m.billed()).isEqualTo("100.00");
        });
        assertThat(r.total().spent()).isNull();
        assertThat(r.total().receivedMinusSpent()).isNull();
        assertThat(r.total().received()).isEqualTo("450.90");
        assertThat(r.spentByCategory()).isNull();
        assertThat(r.spentTotal()).isNull();
        verifyNoInteractions(expenses);
    }
}
