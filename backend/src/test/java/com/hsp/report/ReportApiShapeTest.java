package com.hsp.report;

import static org.assertj.core.api.Assertions.assertThat;

import com.hsp.billing.dto.BilledFigures;
import com.hsp.billing.dto.DuesOverview;
import com.hsp.billing.dto.DuesOverview.BandRow;
import com.hsp.billing.dto.DuesOverview.FlatsAndAmount;
import com.hsp.billing.dto.OverdueBand;
import com.hsp.common.testsupport.AnswerTypes;
import com.hsp.expense.dto.ExpenseSummary.CategoryRow;
import com.hsp.expense.dto.ExpenseSummary.CountAndAmount;
import com.hsp.expense.entity.ExpenseCategory;
import com.hsp.report.controller.DashboardController;
import com.hsp.report.controller.ReportController;
import com.hsp.report.dto.CollectionsReport;
import com.hsp.report.dto.CollectionsReport.Amounts;
import com.hsp.report.dto.CollectionsReport.MonthRow;
import com.hsp.report.dto.ComplaintStatistics;
import com.hsp.report.dto.DashboardCollections;
import com.hsp.report.dto.DashboardCollections.MoneyReceived;
import com.hsp.report.dto.DashboardComplaints;
import com.hsp.report.dto.DashboardIncomeExpenses;
import java.lang.reflect.Method;
import java.lang.reflect.RecordComponent;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.YearMonth;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.prepost.PreAuthorize;

/** F-012 AC-7.6, AC-11.11, AC-13.4: what an answer of the dashboard and the reports can hold at all. */
class ReportApiShapeTest {

    private static Set<String> fields(Class<?> answer) {
        return AnswerTypes.recordsBehind(Set.of(answer)).stream().flatMap(t -> Arrays.stream(t.getRecordComponents())).map(RecordComponent::getName).collect(Collectors.toSet());
    }

    /** The whole list, so that a new field is added here on purpose. */
    @Test
    void theComplaintAnswersHoldCountsAndCategoriesOnly() {
        Set<String> now = Set.of("open", "inProgress", "resolved", "pastTarget", "unassigned", "ratingAverage", "ratingCount");
        Set<String> dashboard = new LinkedHashSet<>(now);
        dashboard.addAll(Set.of("month", "asOf", "now", "raised", "closed", "total", "confirmed", "auto", "withdrawn"));
        assertThat(fields(DashboardComplaints.class)).isEqualTo(dashboard);
        Set<String> statistics = new LinkedHashSet<>(now);
        statistics.addAll(Set.of("period", "kind", "value", "from", "to", "madeAt", "now", "categories", "category", "raised", "notClosed", "total", "closed", "confirmed", "auto", "withdrawn", "ratings",
                "average", "count"));
        assertThat(fields(ComplaintStatistics.class)).isEqualTo(statistics);
    }

    @Test
    void theMoneyAnswersNameNobodyAndEveryAmountIsExact() {
        Set<Class<?>> types = AnswerTypes.recordsBehind(Set.of(DashboardCollections.class, DashboardIncomeExpenses.class, CollectionsReport.class));
        assertThat(types).hasSizeGreaterThanOrEqualTo(11);
        for (Class<?> type : types) {
            for (RecordComponent c : type.getRecordComponents()) {
                assertThat(c.getName().toLowerCase(Locale.ROOT)).as(type.getSimpleName()).doesNotContain("name", "vendor", "owner", "mobile", "mail", "label");
                assertThat(c.getType()).as("%s.%s", type.getSimpleName(), c.getName()).isNotIn(double.class, Double.class, float.class, Float.class);
            }
        }
    }

    /** One permission for each address, written at the address. */
    @Test
    void everyAddressHasAPermission() {
        List<Method> endpoints = new java.util.ArrayList<>(AnswerTypes.endpoints(DashboardController.class));
        endpoints.addAll(AnswerTypes.endpoints(ReportController.class));
        assertThat(endpoints).hasSize(7).allSatisfy(m -> assertThat(m.getAnnotation(PreAuthorize.class)).as(m.getName()).isNotNull());
    }

    /** AC-11.11: what a log line would show. */
    @Test
    void noAmountInAText() {
        BigDecimal secret = new BigDecimal("4711.99");
        FlatsAndAmount flats = new FlatsAndAmount(1, secret);
        BilledFigures billed = new BilledFigures(secret, secret, secret, secret);
        DuesOverview dues = new DuesOverview(flats, flats, List.of(new BandRow(OverdueBand.D1_30, 1, secret)), flats);
        CountAndAmount spent = new CountAndAmount(1, secret);
        List<CategoryRow> rows = List.of(new CategoryRow(ExpenseCategory.WATER, 1, secret));
        YearMonth month = YearMonth.of(2026, 12);
        MoneyReceived received = new MoneyReceived(1, secret);
        MonthRow row = new MonthRow(month, secret, secret, secret, secret);
        Amounts total = new Amounts(secret, secret, secret, secret);
        for (Object o : List.of(flats, billed, dues, dues.bands(), spent, rows, received, row, total, new DashboardCollections(month, Instant.EPOCH, billed, received, dues),
                new DashboardIncomeExpenses(month, spent, spent, rows, secret, secret), new CollectionsReport("2026-27", Instant.EPOCH, List.of(row), total, rows, secret, dues))) {
            assertThat(o.toString()).doesNotContain("4711");
        }
    }
}
