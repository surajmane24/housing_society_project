package com.hsp.common.spreadsheet;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;

/** F-012 T-16 (AC-8.2, 8.9, 13.4): typed cells hold the amount to the paisa and have their look; everything without a type is written as before. */
class SpreadsheetCellsTest {

    private static byte[] file(List<?>... rows) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        SpreadsheetWriter.write(out, List.of(new SpreadsheetWriter.Sheet("Report", List.of(), List.of(rows))));
        return out.toByteArray();
    }

    @Test
    void amountsAreNumbersWithTwoDecimalsAndLoseNoPaisa() throws Exception {
        List<String> amounts = List.of("0.10", "0.20", "1234.56", "1234.86", "9999999999.99", "9999999999999.99", "-61450.75", "0.00", "100");
        byte[] xlsx = file(amounts.stream().map(a -> Cells.money(new BigDecimal(a))).toList());
        for (int i = 0; i < amounts.size(); i++) {
            assertThat((BigDecimal) HarmlessCellsCheck.rows(xlsx).getFirst().get(i)).isEqualByComparingTo(amounts.get(i));
        }
        assertThat(HarmlessCellsCheck.formats(xlsx).getFirst()).containsOnly("#,##0.00");
    }

    @Test
    void anAmountThatACellCannotHoldIsRefused() {
        assertThatIllegalArgumentException().isThrownBy(() -> Cells.money(new BigDecimal("1.234")));
        assertThatIllegalArgumentException().isThrownBy(() -> Cells.money(new BigDecimal("10000000000000.00")));
        assertThatIllegalArgumentException().isThrownBy(() -> Cells.money(new BigDecimal("-10000000000000.00")));
        assertThatIllegalArgumentException().isThrownBy(() -> Cells.money(new BigDecimal("1e-3")));
        assertThat(Cells.money(null)).isNull();
        assertThat(Cells.date(null)).isNull();
        assertThat(Cells.bold(null)).isNull();
    }

    @Test
    void countsAndDaysHaveTheirLook() throws Exception {
        byte[] xlsx = file(List.of(Cells.count(2_000), Cells.date(LocalDate.of(2026, 12, 26)), Cells.bold(Cells.count(7)), Cells.bold(Cells.date(LocalDate.of(2027, 1, 1)))));
        assertThat(HarmlessCellsCheck.rows(xlsx).getFirst()).containsExactly(new BigDecimal("2000.0"), LocalDate.of(2026, 12, 26), new BigDecimal("7.0"), LocalDate.of(2027, 1, 1));
        assertThat(HarmlessCellsCheck.formats(xlsx).getFirst()).containsExactly("0", "dd-mmm-yyyy", "0", "dd-mmm-yyyy");
        assertThat(HarmlessCellsCheck.bold(xlsx).getFirst()).containsExactly(false, false, true, true);
    }

    /** The quote prefix depends on the text alone. */
    @Test
    void aBoldTextThatCouldRunIsQuotedToo() throws Exception {
        List<String> bad = HarmlessCellsCheck.DANGEROUS;
        byte[] xlsx = file(bad.stream().map(Cells::bold).toList(), bad, List.of(Cells.bold("Total"), Cells.bold(Cells.money(new BigDecimal("12.50")))));
        assertThat(HarmlessCellsCheck.dangerousTexts(xlsx)).containsExactlyElementsOf(java.util.stream.Stream.concat(bad.stream(), bad.stream()).toList());
        assertThat(HarmlessCellsCheck.bold(xlsx).getFirst()).containsOnly(true);
        assertThat(HarmlessCellsCheck.bold(xlsx).get(1)).containsOnly(false);
    }

    /** AC-2.4: the flat export and its import depend on this. */
    @Test
    void valuesWithoutATypeAreWrittenAsBefore() throws Exception {
        byte[] xlsx = file(Arrays.asList("A-101", new BigDecimal("850.50"), 12, LocalDate.of(2026, 12, 26), null, "=1+1"));
        assertThat(HarmlessCellsCheck.rows(xlsx).getFirst()).containsExactly("A-101", new BigDecimal("850.5"), new BigDecimal("12.0"), LocalDate.of(2026, 12, 26), null, "=1+1");
        assertThat(HarmlessCellsCheck.formats(xlsx).getFirst()).containsExactly("General", "General", "General", "dd-mm-yyyy", "General", "General");
        assertThat(HarmlessCellsCheck.bold(xlsx).getFirst()).containsOnly(false);
    }
}
