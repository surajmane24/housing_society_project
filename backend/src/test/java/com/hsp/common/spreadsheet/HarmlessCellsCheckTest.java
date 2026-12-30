package com.hsp.common.spreadsheet;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.hsp.common.spreadsheet.SpreadsheetException.Reason;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.apache.poi.openxml4j.util.ZipSecureFile;
import org.apache.poi.util.IOUtils;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * F-012 BUG-4: {@link SpreadsheetReader} sets the limits of Apache POI for the whole Java process. The helper must read a large file that HSP wrote also when an import
 * ran before it, and must leave the limits of the import as they are.
 */
class HarmlessCellsCheckTest {

    private static final int ROWS = 20_000;

    /** What an import test that ran earlier leaves behind, made here, so that the order of the classes does not matter. */
    @BeforeEach
    void anImportRanBefore() {
        assertThatThrownBy(() -> SpreadsheetReader.read(new byte[0], 1, "", List.of())).isInstanceOf(SpreadsheetException.class);
        limitsOfTheImportAreInForce();
    }

    private static void limitsOfTheImportAreInForce() {
        assertThat(ZipSecureFile.getMinInflateRatio()).isEqualTo(0.01);
        assertThat(ZipSecureFile.getMaxEntrySize()).isEqualTo(SpreadsheetReader.MAX_PART_BYTES);
        assertThat(ZipSecureFile.getMaxTextSize()).isEqualTo(10L * 1024 * 1024);
        assertThat(IOUtils.getByteArrayMaxOverride()).isEqualTo(SpreadsheetReader.MAX_PART_BYTES);
    }

    private static byte[] large() throws Exception {
        List<List<Object>> rows = new ArrayList<>();
        for (int i = 0; i < ROWS; i++) {
            rows.add(Arrays.asList("Row " + i, "Paid by person number " + i * 31, "UPI" + i * 7919L, "=1+" + i, Cells.money(new BigDecimal(i + ".01"))));
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        SpreadsheetWriter.write(out, List.of(new SpreadsheetWriter.Sheet("Report", List.of(), rows)));
        byte[] xlsx = out.toByteArray();
        // the control: a part of this file is above the limit, and the import refuses it
        assertThatThrownBy(() -> SpreadsheetReader.checkZipLimits(xlsx)).isInstanceOfSatisfying(SpreadsheetException.class, e -> assertThat(e.reason()).isEqualTo(Reason.UNPACKED_TOO_LARGE));
        return xlsx;
    }

    @Test
    void aSheetAboveTheLimitOfTheImportIsReadToItsLastRow() throws Exception {
        List<List<Object>> rows = HarmlessCellsCheck.rows(large());
        assertThat(rows).hasSize(ROWS);
        assertThat(rows.getLast()).containsExactly("Row 19999", "Paid by person number 619969", "UPI158372081", "=1+19999", new BigDecimal("19999.01"));
        limitsOfTheImportAreInForce();
    }

    @Test
    void everyDangerousTextOfSuchASheetIsFound() throws Exception {
        assertThat(HarmlessCellsCheck.dangerousTexts(large())).hasSize(ROWS).endsWith("=1+19999");
        limitsOfTheImportAreInForce();
    }

    @Test
    void theLimitsComeBackAfterAFileThatCannotBeRead() {
        assertThatThrownBy(() -> HarmlessCellsCheck.rows("no file".getBytes())).isInstanceOf(RuntimeException.class);
        assertThatThrownBy(() -> HarmlessCellsCheck.dangerousTexts("no file".getBytes())).isInstanceOf(RuntimeException.class);
        limitsOfTheImportAreInForce();
    }
}
