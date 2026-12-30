package com.hsp.account.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;

/**
 * Where my change of the login address stands in this session (F-025 design 3.2). No address and no code. A time is null when that part is not open.
 */
public record EmailChangeState(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Step step,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) boolean hasAddress,
        Instant currentCodeValidUntil,
        Instant proofValidUntil,
        Instant newCodeValidUntil) {

    public enum Step {
        /** Nothing is open; a change is started with a code to the current address. */
        NONE,
        /** The code from the current address is asked for. */
        PROVE_CURRENT,
        /** The new address is asked for: the current one was proved, or there is none. */
        ENTER_NEW,
        /** The code from the new address is asked for. */
        PROVE_NEW
    }
}
