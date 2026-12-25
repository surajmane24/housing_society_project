package com.hsp.complaint.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** One thing that happened, as the raiser reads it: never who of the committee did it. The complete list of fields is pinned by {@code ResidentViewShapeTest}. */
public record ResidentEntry(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) UUID id,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Kind kind,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Instant at,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) By by,
        String text,
        Instant textRemovedAt,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) List<ResidentPhoto> photos) {

    /** The kinds a raiser may read; the others have no name here, so an entry for handlers cannot become one of these. */
    public enum Kind {
        RAISED,
        STARTED,
        RESOLVED,
        REOPENED_BY_RAISER,
        REOPENED_BY_HANDLER,
        CONFIRMED,
        WITHDRAWN,
        AUTO_CLOSED,
        RATED,
        COMMENT
    }

    public enum By {
        YOU,
        COMMITTEE,
        SYSTEM
    }

    /** No text, name or place: this may end up in a log (design 5.6). */
    @Override
    public String toString() {
        return "ResidentEntry[" + id + "]";
    }
}
