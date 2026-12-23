package com.hsp.billing.dto;

import java.time.Instant;

/** "Cancel whole charge": why, when and by whom. Null on a charge whose bills were only cancelled one by one. */
public record ChargeCancellation(String reason, Instant cancelledAt, String cancelledByName) {}
