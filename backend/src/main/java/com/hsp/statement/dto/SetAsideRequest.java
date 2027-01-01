package com.hsp.statement.dto;

import com.hsp.statement.entity.SetAsideReason;
import jakarta.validation.constraints.NotNull;

/** AC-6.6. {@code note}: 5 to 200 characters, needed for {@code OTHER}; the service checks it together with the reason. */
public record SetAsideRequest(@NotNull(message = "{validation.required}") Long version, @NotNull(message = "{validation.required}") SetAsideReason reason, String note) {

    @Override
    public String toString() {
        return "SetAsideRequest[" + reason + "]";
    }
}
