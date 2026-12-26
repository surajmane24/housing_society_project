package com.hsp.billing.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.hsp.billing.dto.DuesExportRow;
import com.hsp.billing.dto.DuesFilter;
import com.hsp.billing.dto.DuesTotals;
import com.hsp.billing.dto.DuesView;
import com.hsp.billing.dto.OverdueBand;
import com.hsp.common.export.PoisonedDocument;
import com.hsp.common.export.ReportDocument;
import com.hsp.common.export.ReportDocument.Line;
import com.hsp.common.export.ReportDocument.Table;
import com.hsp.common.spreadsheet.HarmlessCellsCheck;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

/** F-012 T-20: what the dues file holds for each kind of filter; and every text of it is harmless in Excel (AC-11.1). */
class DuesExportDocumentTest {

    private static final BigDecimal ONE = new BigDecimal("1.00");
    private static final List<DuesExportRow> ROWS = List.of(new DuesExportRow("Wing A", "A-1", "Asha", ONE, ONE, ONE, ONE, LocalDate.of(2026, 12, 1), 25, ONE),
            new DuesExportRow("Wing B", "B-1", null, ONE, ONE, ONE, ONE, LocalDate.of(2026, 12, 26), 0, ONE));

    private static ReportDocument document(DuesFilter filter, String wing) {
        return DuesExportService.document(filter, wing, ROWS, new DuesTotals(2, ONE, ONE, ONE), LocalDate.of(2026, 12, 26));
    }

    private static List<String> headings(ReportDocument d) {
        return ((Table<?>) d.sections().getFirst()).columns().stream().map(ReportDocument.Column::heading).toList();
    }

    /** AC-8.3, AC-8.4: exactly these; nothing with a number or an address of a person. */
    @Test
    void theColumns() {
        assertThat(headings(document(DuesFilter.ALL_DUES, null))).containsExactly("Flat", "Wing", "Primary owner", "Opening dues", "Bills outstanding", "Total dues", "Overdue amount", "Oldest due date",
                "Days overdue");
        assertThat(headings(document(DuesFilter.ADVANCES, null))).containsExactly("Flat", "Wing", "Primary owner", "Advance");
    }

    @Test
    void theNameTheLineAndTheFilters() {
        ReportDocument all = document(DuesFilter.ALL_DUES, null);
        assertThat(all.reportName()).isEqualTo("Dues list");
        assertThat(all.lines()).isEmpty();
        ReportDocument defaulters = document(new DuesFilter(DuesView.DUES, null, true, OverdueBand.OVER_90, " asha "), "Wing A");
        assertThat(defaulters.reportName()).isEqualTo("Overdue dues (defaulters list)");
        assertThat(defaulters.lines()).containsExactly(
                Line.note("HSP lists flats with dues past the due date. Whether a member is a defaulter under your bye-laws is for the committee to decide."), new Line("Wing", "Wing A"),
                new Line("Overdue only", "Yes"), new Line("Days overdue", "Over 90 days"), new Line("Search", " asha "));
        assertThat(document(new DuesFilter(DuesView.DUES, null, false, OverdueBand.D1_30, null), null).reportName()).as("a band alone").isEqualTo("Overdue dues (defaulters list)");
        // the list ignores both in the view of the advances, so the file does not name them
        ReportDocument advances = document(new DuesFilter(DuesView.ADVANCE, null, true, OverdueBand.D1_30, "  "), null);
        assertThat(advances.reportName()).isEqualTo("Flats with an advance");
        assertThat(advances.lines()).isEmpty();
    }

    @Test
    void everyTextOfTheExcelFileIsHarmless() {
        ReportDocument doc = document(new DuesFilter(DuesView.DUES, null, true, OverdueBand.OVER_90, "x"), "Wing A");
        assertThat(PoisonedDocument.expected(doc)).as("three text columns in two rows, four lines with a value").isEqualTo(10);
        for (String bad : HarmlessCellsCheck.DANGEROUS) {
            assertThat(HarmlessCellsCheck.dangerousTexts(PoisonedDocument.xlsx(PoisonedDocument.of(doc, bad), bad))).hasSize(PoisonedDocument.expected(doc) + 1).containsOnly(bad);
        }
    }
}
