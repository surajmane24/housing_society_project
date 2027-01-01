package com.hsp.statement.dto;

import com.hsp.statement.reading.StatementFiles.FileType;
import com.hsp.statement.reading.StatementLayout;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDate;
import java.util.List;

/**
 * How HSP reads a file; nothing of it was stored (D-3).
 *
 * @param layout null when {@code CHOOSE_ROW}; then only {@code firstRows} is filled and a person chooses the heading row
 * @param sampleRows the first 10 rows below the headings as they stand, for {@code preview-rows}
 * @param sampleLines the same rows as HSP reads them
 */
public record StatementPreview(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String fileHash,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) FileType fileType,
        StatementLayout layout,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) LayoutSource layoutSource,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) List<String> headings,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) List<RawRow> firstRows,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) List<RawRow> sampleRows,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) List<ReadLine> sampleLines,
        ReadCounts counts,
        LocalDate periodFrom,
        LocalDate periodTo,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) List<StatementWarning> warnings) {

    public enum LayoutSource { REMEMBERED, PROPOSED, GIVEN, CHOOSE_ROW }

    @Override
    public String toString() {
        return "StatementPreview[" + layoutSource + "]";
    }
}
