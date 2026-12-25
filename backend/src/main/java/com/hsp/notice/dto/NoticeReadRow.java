package com.hsp.notice.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * One reader in the read receipts of a notice (AC-11.2), for the committee only. No mobile number and no e-mail address.
 *
 * @param flats            the labels of the current flats, empty for a committee person without one
 * @param readAt           the first opening; absent = not read
 * @param beforeLastUpdate read, but not opened again since the last change
 */
public record NoticeReadRow(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) UUID memberId,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String name,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) List<String> flats,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) List<NoticeReaderRelation> relations,
        Instant readAt,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) boolean beforeLastUpdate) {

    /** Never the person: who read what is personal data (AC-11.10). */
    @Override
    public String toString() {
        return "NoticeReadRow[]";
    }
}
