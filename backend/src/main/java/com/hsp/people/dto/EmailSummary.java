package com.hsp.people.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/** F-025 AC-7.5: how many active or invited people (invite not expired) cannot log in, because they have no e-mail address for the code. */
public record EmailSummary(@Schema(requiredMode = Schema.RequiredMode.REQUIRED) long cannotLogIn) {}
