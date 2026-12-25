package com.hsp.notice.dto;

import jakarta.validation.constraints.NotNull;

/** Pin or unpin the notice in the version the person saw. */
public record NoticeVersionRequest(@NotNull(message = "{validation.required}") Long version) {}
