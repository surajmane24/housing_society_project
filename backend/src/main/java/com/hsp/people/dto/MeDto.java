package com.hsp.people.dto;

import java.util.List;
import java.util.UUID;

/**
 * The logged-in person's own profile (AC-7.1). {@code permissions} are the rights of the roles as they are right now
 * (an invited person has only {@code PROFILE_OWN} and {@code SESSION_OWN} until the welcome step). {@code version} is
 * the version of the membership, to be sent back with a change.
 */
public record MeDto(
        UUID memberId,
        UUID personId,
        String name,
        String mobile,
        String email,
        String language,
        SocietyRef society,
        String flatLabel,
        List<String> roles,
        List<String> permissions,
        String status,
        String webAppUrl,
        long version) {

    public record SocietyRef(UUID id, String name) {}
}
