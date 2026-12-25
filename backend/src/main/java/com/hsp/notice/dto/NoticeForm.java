package com.hsp.notice.dto;

import com.hsp.common.validation.NoNullElements;
import com.hsp.notice.entity.NoticeCategory;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * The form of a new notice (F-008 design 3.2). Only the number of files is checked here, before anything else and without looking at the
 * elements (AC-13.5, B-051). Every other rule is in {@code NoticeRules}, so the person sees all field errors at once (AC-2.3); that is also why
 * the category arrives as text.
 *
 * @param fileIds the wanted files of the notice, uploaded before, at most {@link #MAX_FILES}
 * @param publish true = save and publish in one step (AC-4.2); absent or false = save a draft
 * @param urgent  read only with {@code publish}
 * @param pinned  read only with {@code publish}: a draft does not remember it (R-8)
 */
public record NoticeForm(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, minLength = 3, maxLength = 120) String title,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, implementation = NoticeCategory.class) String category,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, minLength = 3, maxLength = 5000) String text,
        @Schema(description = "The last day the notice is shown, in India") LocalDate showUntil,
        @Size(max = NoticeForm.MAX_FILES, message = "{validation.fileCount}") @NoNullElements List<UUID> fileIds,
        @Schema(description = "Publish at once; absent = save a draft") Boolean publish,
        @Schema(description = "Only with publish") Boolean urgent,
        @Schema(description = "Only with publish") Boolean pinned) {

    /** BR-9. */
    public static final int MAX_FILES = 5;

    public boolean wantsPublish() {
        return Boolean.TRUE.equals(publish);
    }

    public boolean wantsUrgent() {
        return wantsPublish() && Boolean.TRUE.equals(urgent);
    }

    public boolean wantsPin() {
        return wantsPublish() && Boolean.TRUE.equals(pinned);
    }

    /** No title or text: this may end up in a log (design 5.4). */
    @Override
    public String toString() {
        return "NoticeForm";
    }
}
