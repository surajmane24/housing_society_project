package com.hsp.common.export;

import static org.assertj.core.api.Assertions.assertThat;

import com.hsp.billing.dto.OverdueBand;
import com.hsp.complaint.entity.ComplaintCategory;
import com.hsp.expense.entity.ExpenseCategory;
import com.jayway.jsonpath.DocumentContext;
import com.jayway.jsonpath.JsonPath;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;

/** F-012 AC-8.9: a file uses the English words of its screen, for every category and band. */
class ReportTextsTest {

    private final DocumentContext en;

    ReportTextsTest() throws IOException {
        en = JsonPath.parse(Files.readString(Path.of("../packages/shared/i18n/locales/en.json"), StandardCharsets.UTF_8));
    }

    private String screen(String key) {
        return en.read("$." + key);
    }

    @Test
    void everyCategoryAndBandHasTheTextOfTheScreen() {
        for (OverdueBand b : OverdueBand.values()) {
            assertThat(ReportTexts.band(b)).isEqualTo(screen("dues.bands." + b));
        }
        for (ExpenseCategory c : ExpenseCategory.values()) {
            assertThat(ReportTexts.expenseCategory(c)).isEqualTo(screen("expenses.category." + c));
        }
        for (ComplaintCategory c : ComplaintCategory.values()) {
            assertThat(ReportTexts.complaintCategory(c)).isEqualTo(screen("complaintCategory." + c));
        }
    }

    @Test
    void theHeadingsAndTheExplainingLinesAreThoseOfTheScreens() {
        assertThat(ReportTexts.OVERDUE_DUES).isEqualTo(screen("dues.overdueTitle"));
        assertThat(ReportTexts.OVERDUE_NOTE).isEqualTo(screen("dues.overdueNote"));
        assertThat(ReportTexts.DUES_NOTE).isEqualTo(screen("dashboard.collections.note"));
        assertThat(ReportTexts.TOTAL_DUES).isEqualTo(screen("dashboard.collections.totalDues"));
        assertThat(ReportTexts.ADVANCES_HELD).isEqualTo(screen("dashboard.collections.advances"));
        assertThat(ReportTexts.BILLED).isEqualTo(screen("dashboard.collections.billed"));
        assertThat(ReportTexts.COLLECTIONS).isEqualTo(screen("reports.collections.title"));
        assertThat(ReportTexts.RECEIVED).isEqualTo(screen("reports.collections.received"));
        assertThat(ReportTexts.SPENT).isEqualTo(screen("dashboard.income.spent"));
        assertThat(ReportTexts.RECEIVED_MINUS_SPENT).isEqualTo(screen("dashboard.income.difference"));
        assertThat(ReportTexts.INCOME_NOTE).isEqualTo(screen("dashboard.income.note"));
        assertThat(ReportTexts.NONE_SPENT).isEqualTo(screen("dashboard.income.noneSpent"));
        assertThat(ReportTexts.STATISTICS).isEqualTo(screen("reports.statistics.title"));
        assertThat(ReportTexts.RAISED).isEqualTo(screen("reports.statistics.raised"));
        assertThat(ReportTexts.NOT_CLOSED).isEqualTo(screen("reports.statistics.notClosed"));
        assertThat(ReportTexts.CLOSED).isEqualTo(screen("reports.statistics.closed"));
        assertThat(ReportTexts.NO_RATINGS).isEqualTo(screen("reports.statistics.noRatings"));
        assertThat(ReportTexts.TOTAL).isEqualTo(screen("reports.total"));
    }
}
