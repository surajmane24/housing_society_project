package com.hsp.flat.dto;

import com.hsp.common.validation.NoNullElements;
import com.hsp.flat.entity.FamilyRelation;
import com.hsp.flat.entity.Household;
import com.hsp.flat.entity.LinkRelation;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;

/** Confirm proposals, one or many (US-10): all or nothing, 1 to 200 items. */
public record ConfirmLinksRequest(
        @NotEmpty(message = "{validation.required}") @Size(max = 200, message = "{validation.size}") @NoNullElements List<@Valid Item> items) {

    /** {@code familyRelation} is needed for a family link and ignored otherwise (default: other relative). */
    public record Item(@NotNull(message = "{validation.required}") UUID memberId, @NotNull(message = "{validation.required}") Long memberVersion,
            @NotNull(message = "{validation.required}") UUID flatId, @NotNull(message = "{validation.required}") LinkRelation relation,
            @NotNull(message = "{validation.required}") Household household, FamilyRelation familyRelation) {}
}
