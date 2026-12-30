package com.hsp.common.export;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.hsp.common.error.ValidationFailedException;
import java.time.LocalDate;
import java.util.Arrays;
import org.junit.jupiter.api.Test;

/** F-012 AC-11.2, AC-8.6. */
class ExportFormatTest {

    @Test
    void onlyTheOfferedWordsAreFormats() {
        assertThat(ExportFormat.parse("xlsx", ExportFormat.XLSX, ExportFormat.PDF)).isEqualTo(ExportFormat.XLSX);
        assertThat(ExportFormat.parse("pdf", ExportFormat.XLSX, ExportFormat.PDF)).isEqualTo(ExportFormat.PDF);
        for (String bad : Arrays.asList("csv", "xls", "", " xlsx", "XLSX", "Pdf", "../x", "xlsx,pdf", null)) {
            assertThatThrownBy(() -> ExportFormat.parse(bad, ExportFormat.XLSX, ExportFormat.PDF)).as("%s", bad).isInstanceOfSatisfying(ValidationFailedException.class, e -> {
                assertThat(e.violations()).singleElement().satisfies(v -> assertThat(v.field()).isEqualTo("format"));
                assertThat(e.violations().getFirst().messageKey()).isEqualTo("validation.exportFormat");
            });
        }
        assertThatThrownBy(() -> ExportFormat.parse("pdf", ExportFormat.XLSX)).isInstanceOf(ValidationFailedException.class);
    }

    @Test
    void theFileNamesOfTheRequirements() {
        LocalDate day = LocalDate.of(2026, 12, 26);
        assertThat(ExportFileName.of("overdue-dues", null, day, ExportFormat.XLSX)).isEqualTo("HSP-overdue-dues-2026-12-26.xlsx");
        assertThat(ExportFileName.of("collections-and-expenses", "2026-27", day, ExportFormat.XLSX)).isEqualTo("HSP-collections-and-expenses-2026-27-2026-12-26.xlsx");
        assertThat(ExportFileName.of("complaint-statistics", "2026-12", day, ExportFormat.PDF)).isEqualTo("HSP-complaint-statistics-2026-12-2026-12-26.pdf");
        assertThat(ExportFileName.of("../A \"b\"\r\n;ä", "x/y", day, ExportFormat.PDF)).isEqualTo("HSP-a-b-x-y-2026-12-26.pdf");
    }
}
