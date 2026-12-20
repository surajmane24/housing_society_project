package com.hsp.flat.service;

import java.util.UUID;

/**
 * Port (F-005 AC-7.9): another feature says whether a flat has history that forbids deleting it (billing: a bill, a payment or an
 * opening balance, also cancelled, reversed or cleared). Same pattern as {@code ResidenceLookup}: the flat feature does not know
 * the feature behind it. An implementation may take the billing lock, so that no payment slips in while the flat is checked.
 */
public interface FlatHistoryLookup {

    boolean hasHistory(UUID flatId);
}
