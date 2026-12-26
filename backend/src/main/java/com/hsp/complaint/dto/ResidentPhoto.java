package com.hsp.complaint.dto;

import com.hsp.common.storage.FileKind;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.UUID;

/** A photo, or the place where one was. Id, kind and size only while it is there; the handler view uses the same type. */
public record ResidentPhoto(
        UUID id,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) int place,
        FileKind kind,
        Integer width,
        Integer height,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) State state,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) boolean mine) {

    public enum State {
        THERE,
        REMOVED,
        EXPIRED
    }

    /** No text, name or place: this may end up in a log (design 5.6). */
    @Override
    public String toString() {
        return "ResidentPhoto[" + id + "]";
    }
}
