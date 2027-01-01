package com.hsp.statement.dto;

import com.hsp.common.validation.NoNullElements;
import com.hsp.statement.reading.StatementLayout;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;

/** The sample rows of a preview again, with other columns (design 4.2 E6); the file is not sent for it. {@code headings} is accepted for the screen and not used. */
public record PreviewRowsRequest(@NotNull(message = "{validation.required}") @Valid StatementLayout layout,
        @Size(max = 40, message = "{validation.size}") List<@Size(max = 120, message = "{validation.size}") String> headings,
        @NotEmpty(message = "{validation.required}") @Size(max = 10, message = "{validation.size}") @NoNullElements List<@Valid Cells> rows) {

    /** One row; a list directly in a list has no limit of its own that the guard of the requests can check. */
    public record Cells(@NotNull(message = "{validation.required}") @Size(max = 40, message = "{validation.size}") List<@Size(max = 120, message = "{validation.size}") String> cells) {

        @Override
        public String toString() {
            return "Cells";
        }
    }

    @Override
    public String toString() {
        return "PreviewRowsRequest";
    }
}
