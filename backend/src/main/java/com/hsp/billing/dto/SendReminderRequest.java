package com.hsp.billing.dto;

import jakarta.validation.constraints.NotNull;
import java.util.UUID;

/** F-010 E2: the form key of the send dialog; the same key again gives the same answer and no second reminder (AC-15.4, E-12). */
public record SendReminderRequest(@NotNull(message = "{validation.required}") UUID requestKey) {}
