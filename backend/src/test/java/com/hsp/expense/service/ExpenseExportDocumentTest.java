package com.hsp.expense.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.hsp.common.export.PoisonedDocument;
import com.hsp.common.export.ReportDocument;
import com.hsp.common.export.ReportDocument.Line;
import com.hsp.common.export.ReportDocument.Table;
import com.hsp.common.spreadsheet.HarmlessCellsCheck;
import com.hsp.expense.dto.ExpenseListFilter;
import com.hsp.expense.entity.Expense;
import com.hsp.expense.entity.ExpenseCategory;
import com.hsp.expense.entity.ExpensePaymentMode;
import com.hsp.expense.entity.ExpenseStatus;
import com.hsp.expense.service.ExpenseExportService.Row;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** F-012 T-23: what the expenses file holds; and every text of it is harmless in Excel (AC-11.1). */
class ExpenseExportDocumentTest {

    private static final ExpenseListFilter DECEMBER = new ExpenseListFilter(YearMonth.of(2026, 12), null, null, null, null);
    private static final ExpenseListFilter FILTERED = new ExpenseListFilter(null, "2026-27", ExpenseCategory.LIFT, List.of(ExpenseStatus.APPROVED, ExpenseStatus.RECORDED), " pump ");

    private static Row row(ExpenseStatus status, String amount, String optional) {
        Expense e = new Expense(UUID.randomUUID(), Instant.EPOCH, UUID.randomUUID(), "0");
        e.setFields(LocalDate.of(2026, 12, 20), ExpenseCategory.LIFT, status.name().toLowerCase(), new BigDecimal(amount), optional, optional, optional == null ? null : ExpensePaymentMode.BANK_TRANSFER,
                optional);
        e.saved(status, false, UUID.randomUUID(), Instant.EPOCH);
        return new Row(e, 2);
    }

    private static List<Row> oneOfEach() {
        return Arrays.stream(ExpenseStatus.values()).map(s -> row(s, "100.10", "text")).toList();
    }

    /** AC-10.3, AC-10.4: exactly these; of the bills the number only. */
    @Test
    void theColumns() {
        assertThat(((Table<?>) ExpenseExportService.document(DECEMBER, List.of()).sections().getFirst()).columns().stream().map(ReportDocument.Column::heading).toList()).containsExactly(
                "Expense date", "Category", "Paid to", "Amount", "Description", "Bill number", "Payment mode", "Payment reference", "Status", "Number of files");
    }

    @Test
    void theTotalIsTheSumOfTheCountedExpenses() {
        byte[] file = PoisonedDocument.xlsx(ExpenseExportService.document(DECEMBER, oneOfEach()), "Shanti");
        List<List<Object>> rows = HarmlessCellsCheck.rows(file);
        assertThat(rows).contains(List.of(LocalDate.of(2026, 12, 20), "Lift", "waiting_approval", new BigDecimal("100.1"), "text", "text", "Bank transfer", "text", "Waiting for approval",
                new BigDecimal("2.0")));
        assertThat((BigDecimal) HarmlessCellsCheck.row(file, "Total of 2 expenses (only Recorded and Approved are counted)").get(2)).isEqualByComparingTo("200.20");
        byte[] one = PoisonedDocument.xlsx(ExpenseExportService.document(DECEMBER, List.of(row(ExpenseStatus.RECORDED, "0.10", null))), "Shanti");
        assertThat((BigDecimal) HarmlessCellsCheck.row(one, "Total of 1 expense (only Recorded and Approved are counted)").get(2)).isEqualByComparingTo("0.10");
    }

    /** AC-8.7, AC-8.8. */
    @Test
    void theFirstRowsNameThePeriodAndTheFilters() {
        ReportDocument month = ExpenseExportService.document(DECEMBER, List.of());
        assertThat(List.of(month.reportName(), month.period())).containsExactly("Expenses", "Dec 2026");
        assertThat(month.lines()).isEmpty();
        assertThat(HarmlessCellsCheck.text(PoisonedDocument.xlsx(month, "Shanti"))).contains("No rows match").doesNotContain("Total of");
        ReportDocument year = ExpenseExportService.document(FILTERED, List.of());
        assertThat(year.period()).isEqualTo("Financial year 2026-27");
        assertThat(year.lines()).containsExactly(new Line("Category", "Lift"), new Line("Status", "Recorded, Approved"), new Line("Search", " pump "));
    }

    @Test
    void everyTextOfTheExcelFileIsHarmless() {
        ReportDocument doc = ExpenseExportService.document(FILTERED, oneOfEach());
        assertThat(PoisonedDocument.expected(doc)).as("seven text columns in five rows, three lines with a value").isEqualTo(38);
        for (String bad : HarmlessCellsCheck.DANGEROUS) {
            assertThat(HarmlessCellsCheck.dangerousTexts(PoisonedDocument.xlsx(PoisonedDocument.of(doc, bad), bad))).hasSize(PoisonedDocument.expected(doc) + 1).containsOnly(bad);
        }
    }
}
