package com.hsp.statement.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.UUID;

/**
 * A bank account of the society (design 4.1).
 *
 * @param hasLayout a person confirmed the columns of its statements once, so the next upload starts with them
 * @param statements how many statements it has; with one it can only be switched off (AC-1.3)
 */
public record BankAccountItem(@Schema(requiredMode = Schema.RequiredMode.REQUIRED) UUID id,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String name,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String last4,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) boolean active,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) boolean hasLayout,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) long statements,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) long version) {}
