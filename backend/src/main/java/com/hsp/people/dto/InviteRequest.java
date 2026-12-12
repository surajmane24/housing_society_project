package com.hsp.people.dto;

import com.hsp.common.contact.ValidMobile;
import com.hsp.common.security.Role;
import com.hsp.common.text.SafeText;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import java.util.Set;

/** Invite a person (AC-5.1 to 5.3). A flat label is required when a resident role is chosen (checked in the service). */
public record InviteRequest(
        @NotBlank(message = "{validation.required}") @Size(min = 2, max = 100, message = "{validation.size}") @SafeText(startsWithLetterOrDigit = true) String name,
        @NotBlank(message = "{validation.required}") @ValidMobile String mobile,
        @NotEmpty(message = "{validation.required}") Set<Role> roles,
        @Size(max = 30, message = "{validation.size}") @SafeText(startsWithLetterOrDigit = true) String flatLabel) {}
