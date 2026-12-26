package com.hsp.common.export;

import static com.hsp.common.export.ExportSupport.item;
import static org.assertj.core.api.Assertions.assertThat;

import com.hsp.common.export.ReportDocument.Head;
import com.hsp.common.export.ReportDocument.Line;
import com.hsp.common.pdf.PdfSafety;
import com.hsp.common.pdf.PdfText;
import com.hsp.common.spreadsheet.HarmlessCellsCheck;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import org.junit.jupiter.api.Test;

/** F-012 T-18: one description gives two files with the same content; the Excel file is harmless whatever is typed. */
class ReportRenderersTest {

    private static final Head HEAD = new Head("Shanti Niketan", "Made on 26-Dec-2026 11:40 IST by Asha Patil");

    @Test
    void theExcelFileHasTheFirstRowsTheTableTheTotalAndTheFacts() {
        byte[] xlsx = XlsxReportRenderer.render(HEAD, ExportSupport.document(List.of(item("One", "0.10"), item("Two", "0.20"), item("Three", "1234.56"))));
        List<List<Object>> rows = HarmlessCellsCheck.rows(xlsx);
        assertThat(rows.subList(0, 6)).containsExactly(List.of("Shanti Niketan"), List.of("Test report"), List.of("December 2026"), List.of("Made on 26-Dec-2026 11:40 IST by Asha Patil"),
                List.of("Search", "=2+2"), List.of("A sentence."));
        assertThat(rows.get(7)).containsExactly("Things");
        assertThat(rows.get(8)).containsExactly("Name", "Amount", "Number", "Day");
        assertThat(rows.get(11)).containsExactly("Three", new BigDecimal("1234.56"), new BigDecimal("1.0"), LocalDate.of(2026, 12, 26));
        assertThat(rows.get(12).subList(0, 3)).containsExactly("Total", new BigDecimal("1234.86"), new BigDecimal("3.0"));
        assertThat(HarmlessCellsCheck.formats(xlsx).get(12).subList(0, 3)).containsExactly("General", "#,##0.00", "0");
        assertThat(HarmlessCellsCheck.bold(xlsx).get(12).subList(0, 3)).containsOnly(true);
        assertThat(HarmlessCellsCheck.bold(xlsx).get(11)).containsOnly(false);
        assertThat(HarmlessCellsCheck.row(xlsx, "Owed")).containsExactly(new BigDecimal("-12000.0"));
        assertThat(HarmlessCellsCheck.dangerousTexts(xlsx)).containsExactly("=2+2");
    }

    @Test
    void thePdfHasTheSameContent() {
        byte[] pdf = PdfReportRenderer.render(HEAD, ExportSupport.document(List.of(item("One", "0.10"), item("Two", "105000.50"))));
        assertThat(PdfText.of(pdf)).contains("Shanti Niketan").contains("Test report").contains("December 2026").contains("Made on 26-Dec-2026 11:40 IST by Asha Patil").contains("=2+2").contains("A sentence.")
                .contains("Two ₹1,05,000.50 1 26-Dec-2026").contains("Total ₹1,05,000.60 2").contains("Owed \u2212₹12,000.00").contains("How many 3").contains("Page 1 of 1").contains(PdfReportRenderer.FONT_NOTE);
        assertThat(PdfSafety.problems(pdf)).isEmpty();
    }

    @Test
    void withoutRowsTheFileSaysSo() {
        ReportDocument empty = ExportSupport.document(List.of());
        assertThat(HarmlessCellsCheck.text(XlsxReportRenderer.render(HEAD, empty))).contains("Name").contains("No rows match").doesNotContain("Total").contains("Owed");
        assertThat(PdfText.of(PdfReportRenderer.render(HEAD, empty))).contains("Name").contains("No rows match").doesNotContain("Total").contains("Owed");
    }

    /** AC-11.1: whatever stands in a text column, a line, a label or the first rows. */
    @Test
    void everyTextOfTheExcelFileIsHarmless() {
        for (String bad : HarmlessCellsCheck.DANGEROUS) {
            byte[] xlsx = XlsxReportRenderer.render(new Head(bad, "Made by " + bad), PoisonedDocument.of(ExportSupport.document(List.of(item("a", "1.00"), item("b", "2.00"))), bad));
            // the society name, the value of the line, two rows with one text column
            assertThat(HarmlessCellsCheck.dangerousTexts(xlsx)).hasSize(4).containsOnly(bad);
        }
    }

    /** The rows are asked for one by one while they are written: 50,000 payments must not lie in memory together. */
    @Test
    void theRowsAreReadWhileTheyAreWritten() {
        List<Integer> asked = new ArrayList<>();
        Iterable<ExportSupport.Item> source = () -> new Iterator<>() {
            private int n;

            @Override
            public boolean hasNext() {
                return n < 3;
            }

            @Override
            public ExportSupport.Item next() {
                asked.add(++n);
                return item("Row " + n, "1.00");
            }
        };
        List<Integer> whenTotalsWereAsked = new ArrayList<>();
        ReportDocument doc = new ReportDocument("R", "P", List.of(Line.note("x")), List.of(new ReportDocument.Table<>(null,
                List.of(new ReportDocument.Column<ExportSupport.Item>("Name", ReportDocument.Kind.TEXT, 1, i -> {
                    assertThat(asked).last().isEqualTo(Integer.valueOf(i.text().substring(4)));
                    return i.text();
                })), source, () -> {
                    whenTotalsWereAsked.addAll(asked);
                    return List.of("Total");
                }, "none")), false);
        XlsxReportRenderer.render(HEAD, doc);
        assertThat(asked).containsExactly(1, 2, 3);
        assertThat(whenTotalsWereAsked).containsExactly(1, 2, 3);
    }

    @Test
    void nothingPersonalIsInTheTextFormForALog() {
        ReportDocument doc = ExportSupport.document(List.of(item("Asha Patil", "4711.00")));
        String all = doc + " " + doc.lines() + doc.sections() + new Head("Shanti", "Made by Asha");
        assertThat(all).doesNotContain("Asha").doesNotContain("4711").doesNotContain("2+2").doesNotContain("Shanti").doesNotContain("12000");
    }
}
