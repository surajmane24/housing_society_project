package com.hsp.people.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;
import java.util.UUID;

/**
 * The logged-in person's own profile (AC-7.1). {@code permissions} are the rights of the roles as they are right now
 * (an invited person has only {@code PROFILE_OWN} and {@code SESSION_OWN} until the welcome step). {@code version} is
 * the version of the membership, to be sent back with a change.
 */
public record MeDto(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) UUID memberId,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) UUID personId,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String name,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String mobile,
        String email,
        /** F-010 (US-6): the address was confirmed by a code; false when there is no address. */
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) boolean emailConfirmed,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String language,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) SocietyRef society,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) List<String> flatLabels,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) List<String> roles,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) List<String> permissions,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String status,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String webAppUrl,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) long version) {

    public record SocietyRef(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED) UUID id,
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String name) {}
}
