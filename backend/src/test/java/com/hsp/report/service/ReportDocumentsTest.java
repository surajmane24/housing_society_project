package com.hsp.report.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.hsp.billing.dto.DuesOverview;
import com.hsp.billing.dto.DuesOverview.BandRow;
import com.hsp.billing.dto.DuesOverview.FlatsAndAmount;
import com.hsp.billing.dto.OverdueBand;
import com.hsp.common.export.PoisonedDocument;
import com.hsp.common.export.ReportDocument;
import com.hsp.common.export.ReportDocument.Column;
import com.hsp.common.export.ReportDocument.Table;
import com.hsp.common.spreadsheet.HarmlessCellsCheck;
import com.hsp.common.time.ReportPeriod;
import com.hsp.complaint.dto.ComplaintPeriodFigures.CategoryCount;
import com.hsp.complaint.dto.ComplaintPeriodFigures.Closed;
import com.hsp.complaint.dto.ComplaintPeriodFigures.Ratings;
import com.hsp.complaint.dto.HandlerComplaintFigures;
import com.hsp.complaint.entity.ComplaintCategory;
import com.hsp.expense.dto.ExpenseSummary.CategoryRow;
import com.hsp.expense.entity.ExpenseCategory;
import com.hsp.report.dto.CollectionsReport;
import com.hsp.report.dto.CollectionsReport.Amounts;
import com.hsp.report.dto.CollectionsReport.MonthRow;
import com.hsp.report.dto.ComplaintStatistics;
import com.hsp.report.dto.ComplaintStatistics.RaisedTotal;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;

/** F-012 T-19: what the files of the two reports hold, column by column (AC-5.8, 7.6, 8.1, 8.5, 11.1). */
class ReportDocumentsTest {

    private static final Instant AT = Instant.parse("2026-12-26T06:10:00Z");

    private static BigDecimal inr(String amount) {
        return amount == null ? null : new BigDecimal(amount);
    }

    private static CollectionsReport year(boolean bills, boolean expenses) {
        FlatsAndAmount some = new FlatsAndAmount(3, inr("300.00"));
        return new CollectionsReport("2026-27", AT,
                List.of(new MonthRow(YearMonth.of(2026, 4), bills ? inr("10.00") : null, inr("5.00"), expenses ? inr("7.00") : null, expenses ? inr("-2.00") : null)),
                new Amounts(bills ? inr("10.00") : null, inr("5.00"), expenses ? inr("7.00") : null, expenses ? inr("-2.00") : null),
                expenses ? List.of(new CategoryRow(ExpenseCategory.LIFT, 1, inr("7.00"))) : null, expenses ? inr("7.00") : null,
                new DuesOverview(some, some, Arrays.stream(OverdueBand.values()).map(b -> new BandRow(b, 1, inr("75.00"))).toList(), some));
    }

    private static ComplaintStatistics statistics(ReportPeriod period, Ratings ratings) {
        return new ComplaintStatistics(period, AT, new HandlerComplaintFigures(7, 12, 4, 3, 2, 4.2, 38), Arrays.stream(ComplaintCategory.values()).map(c -> new CategoryCount(c, 2, 1)).toList(),
                new RaisedTotal(22, 11), new Closed(26, 15, 9, 2), ratings);
    }

    private static ReportPeriod december() {
        return new ReportPeriod(ReportPeriod.Kind.MONTH, "2026-12", LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 31));
    }

    private static List<List<String>> headings(ReportDocument d) {
        return d.sections().stream().filter(s -> s instanceof Table<?>).map(s -> ((Table<?>) s).columns().stream().map(Column::heading).toList()).toList();
    }

    @Test
    void theYearHasThreeTablesAndTheLinesOfTheScreen() {
        ReportDocument d = ReportFiles.document(year(true, true));
        assertThat(d.reportName()).isEqualTo("Collections and expenses");
        assertThat(d.period()).isEqualTo("Financial year 2026-27");
        assertThat(headings(d)).containsExactly(List.of("Month", "Billed", "Received", "Spent", "Received minus spent"), List.of("Category", "Number", "Amount"), List.of("Dues", "Flats", "Amount"));
        byte[] xlsx = PoisonedDocument.xlsx(d, "Shanti");
        assertThat(HarmlessCellsCheck.row(xlsx, "Apr 2026")).containsExactly(inr("10.0"), inr("5.0"), inr("7.0"), inr("-2.0"));
        assertThat(HarmlessCellsCheck.row(xlsx, "Lift")).containsExactly(inr("1.0"), inr("7.0"));
        assertThat(HarmlessCellsCheck.row(xlsx, "Overdue 1 to 30 days")).containsExactly(inr("1.0"), inr("75.0"));
        assertThat(HarmlessCellsCheck.text(xlsx)).contains("Total dues is what all flats owe today, from every month and from before HSP. It is not Billed minus Received of one month.")
                .contains("Income that is not recorded in HSP (for example bank interest) is not included.").contains("Dues as on 26-Dec-2026 11:40 IST");
    }

    /** AC-5.8: a figure the person may not see has no column and no total, in the file as on the screen. */
    @Test
    void whatThePersonMayNotSeeIsNotInTheFile() {
        assertThat(headings(ReportFiles.document(year(false, false)))).containsExactly(List.of("Month", "Received"), List.of("Dues", "Flats", "Amount"));
        assertThat(headings(ReportFiles.document(year(true, false))).getFirst()).containsExactly("Month", "Billed", "Received");
        assertThat(headings(ReportFiles.document(year(false, true))).getFirst()).containsExactly("Month", "Received", "Spent", "Received minus spent");
        assertThat(HarmlessCellsCheck.text(PoisonedDocument.xlsx(ReportFiles.document(year(false, false)), "S"))).doesNotContain("Billed\n").doesNotContain("Spent");
    }

    /** AC-8.5, AC-7.6: these labels and numbers and nothing else; compared as a whole, so a name could not be added unseen. */
    @Test
    void theStatisticsHoldCountsAndCategoriesOnly() {
        byte[] xlsx = PoisonedDocument.xlsx(ReportFiles.document(statistics(december(), new Ratings(4.25, 1))), "Shanti");
        assertThat(HarmlessCellsCheck.rows(xlsx).stream().filter(r -> !r.isEmpty()).map(r -> r.stream().map(v -> v instanceof BigDecimal b ? b.stripTrailingZeros().toPlainString() : v)
                .map(String::valueOf).collect(java.util.stream.Collectors.joining(" | "))).toList()).containsExactly(
                "Shanti", "Complaint statistics", "Dec 2026", "Made on 26-Dec-2026 11:40 IST by Shanti",
                "Category | Raised in the period | Of these not closed today", "Water supply and plumbing | 2 | 1", "Electricity | 2 | 1", "Lift | 2 | 1", "Security and safety | 2 | 1",
                "Cleaning and garbage | 2 | 1", "Parking | 2 | 1", "Garden, clubhouse and common amenities | 2 | 1", "Noise and nuisance | 2 | 1", "Pest control | 2 | 1",
                "Building repairs and leakage | 2 | 1", "Other | 2 | 1", "Total | 22 | 11",
                "In the period", "Closed in the period | 26", "Confirmed by the resident | 15", "Closed automatically | 9", "Withdrawn by the resident | 2", "Ratings given in the period | 4.3 (1 rating)",
                "Complaints as on 26-Dec-2026 11:40 IST", "Open | 7", "In progress | 12", "Resolved and waiting for the resident | 4", "Past target | 3", "Unassigned | 2",
                "Average rating of the last 90 days | 4.2 (38 ratings)");
    }

    @Test
    void aYearAndNoRating() {
        ReportDocument d = ReportFiles.document(statistics(new ReportPeriod(ReportPeriod.Kind.FINANCIAL_YEAR, "2026-27", LocalDate.of(2026, 4, 1), LocalDate.of(2027, 3, 31)), new Ratings(null, 0)));
        assertThat(d.period()).isEqualTo("Financial year 2026-27");
        assertThat(HarmlessCellsCheck.row(PoisonedDocument.xlsx(d, "S"), "Ratings given in the period")).containsExactly("No ratings in this period");
    }

    @Test
    void everyTextOfTheExcelFilesIsHarmless() {
        for (ReportDocument d : List.of(ReportFiles.document(year(true, true)), ReportFiles.document(statistics(december(), new Ratings(null, 0))))) {
            for (String bad : HarmlessCellsCheck.DANGEROUS) {
                assertThat(HarmlessCellsCheck.dangerousTexts(PoisonedDocument.xlsx(PoisonedDocument.of(d, bad), bad))).hasSize(PoisonedDocument.expected(d) + 1).containsOnly(bad);
            }
        }
    }
}
