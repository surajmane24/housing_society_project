package com.hsp.flat.dto;

import jakarta.validation.constraints.NotNull;
import java.util.UUID;

/** POST /flats/{id}/end-preview: what would happen if a household or one link ended (S-15). {@code linkId} is needed for LINK and REMOVE_LINK. */
public record EndPreviewRequest(@NotNull(message = "{validation.required}") Scope scope, UUID linkId) {
    public enum Scope { OWNER_HOUSEHOLD, TENANT_HOUSEHOLD, LINK, REMOVE_LINK }
}
