package com.hsp.notice.dto;

import com.hsp.common.validation.NoNullElements;
import com.hsp.notice.entity.NoticeCategory;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * A change of a notice: the whole form as it shall be, and the version the person saw (AC-2.5). The rules are those of {@link NoticeForm}.
 * {@code fileIds} are all files the notice shall have: one that is missing is taken away, an absent list takes away all.
 * There is no Urgent mark, pin or status here: the mark is fixed at publishing (AC-4.7), the others have their own actions.
 */
public record NoticeChange(
        @NotNull(message = "{validation.required}") Long version,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, minLength = 3, maxLength = 120) String title,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, implementation = NoticeCategory.class) String category,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, minLength = 3, maxLength = 5000) String text,
        @Schema(description = "The last day the notice is shown, in India") LocalDate showUntil,
        @Size(max = NoticeForm.MAX_FILES, message = "{validation.fileCount}") @NoNullElements List<UUID> fileIds) {

    /** No title or text: this may end up in a log (design 5.4). */
    @Override
    public String toString() {
        return "NoticeChange[version " + version + "]";
    }
}
