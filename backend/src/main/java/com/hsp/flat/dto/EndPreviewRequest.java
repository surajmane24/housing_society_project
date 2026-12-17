package com.hsp.flat.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;

/**
 * POST /flats/{id}/end-preview: what would happen if a household or one link ended (S-15). {@code linkId} is needed for LINK and
 * REMOVE_LINK. {@code newOwnerIds} (optional, F-003/BUG-5, only for OWNER_HOUSEHOLD) are the existing people who become owners in the
 * same transfer: they keep access and are not listed as losing it.
 */
public record EndPreviewRequest(@NotNull(message = "{validation.required}") Scope scope, UUID linkId,
                                @Size(max = 20, message = "{validation.invalid}") List<UUID> newOwnerIds) {
    public enum Scope { OWNER_HOUSEHOLD, TENANT_HOUSEHOLD, LINK, REMOVE_LINK }
}
