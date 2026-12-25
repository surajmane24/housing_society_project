package com.hsp.people.dto;

import com.hsp.common.contact.ValidMobile;
import com.hsp.common.security.Role;
import com.hsp.common.text.SafeText;
import com.hsp.common.validation.NoNullElements;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import java.util.Set;

/**
 * Invite a committee person (AC-5.1, F-003 AC-10.6): the roles are Society Admin, Treasurer or Committee member. Residents are invited from the
 * flat screens, where the flat and the relation are chosen; a resident role here is a 400 (checked in the service).
 */
public record InviteRequest(
        @NotBlank(message = "{validation.required}") @Size(min = 2, max = 100, message = "{validation.size}") @SafeText(startsWithLetterOrDigit = true) String name,
        @NotBlank(message = "{validation.required}") @ValidMobile String mobile,
        @NotEmpty(message = "{validation.required}") @Size(max = 6, message = "{validation.size}") @NoNullElements Set<Role> roles) {}
