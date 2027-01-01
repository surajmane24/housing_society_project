package com.hsp.statement.dto;

import com.hsp.statement.reading.StatementFiles.FileType;
import com.hsp.statement.reading.StatementLayout;
import java.time.LocalDate;
import java.util.List;

/**
 * How HSP reads a file; nothing of it was stored (D-3).
 *
 * @param layout null when {@code CHOOSE_ROW}; then only {@code firstRows} is filled and a person chooses the heading row
 * @param sampleRows the first 10 rows below the headings as they stand, for {@code preview-rows}
 * @param sampleLines the same rows as HSP reads them
 */
public record StatementPreview(String fileHash, FileType fileType, StatementLayout layout, LayoutSource layoutSource, List<String> headings, List<RawRow> firstRows, List<RawRow> sampleRows,
        List<ReadLine> sampleLines, ReadCounts counts, LocalDate periodFrom, LocalDate periodTo, List<StatementWarning> warnings) {

    public enum LayoutSource { REMEMBERED, PROPOSED, GIVEN, CHOOSE_ROW }

    @Override
    public String toString() {
        return "StatementPreview[" + layoutSource + "]";
    }
}
