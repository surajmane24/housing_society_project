package com.hsp.billing.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** The opening balances page (F-005 E8): one "As on" date and one row for every live flat, no paging. {@code version} of a row is null when the flat has no entry. */
public record OpeningBalances(LocalDate asOn, Long setupVersion, List<OpeningBalanceRow> rows) {

    public record OpeningBalanceRow(UUID flatId, UUID wingId, String flatLabel, String primaryOwnerName, BigDecimal owes, BigDecimal advance, Long version) {}
}
