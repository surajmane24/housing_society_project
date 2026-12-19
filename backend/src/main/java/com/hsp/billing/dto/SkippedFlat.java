package com.hsp.billing.dto;

import java.util.UUID;

/** A flat left out of a run or preview; {@code reason} is {@code NOTHING_TO_CHARGE}. */
public record SkippedFlat(UUID flatId, String label, String reason) {}
