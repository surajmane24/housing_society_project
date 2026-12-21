package com.hsp.billing.dto;

import jakarta.validation.constraints.Size;
import java.util.UUID;

/** F-010 E3, E4: the filters of the dues list (S-27; the view is always DUES) and, for E4, the form key (AC-15.4). */
public record BulkReminderFilter(UUID wingId, Boolean overdueOnly, OverdueBand band, @Size(max = 30, message = "{validation.size}") String search, UUID requestKey) {

    public boolean overdue() {
        return Boolean.TRUE.equals(overdueOnly);
    }
}
