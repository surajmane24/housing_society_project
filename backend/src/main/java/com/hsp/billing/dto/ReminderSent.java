package com.hsp.billing.dto;

import java.time.Instant;

/** F-010 E2: "Reminder sent to <n> people" (AC-14.3). */
public record ReminderSent(int recipients, Instant sentAt) {}
