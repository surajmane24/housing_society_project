package com.hsp.people.dto;

import com.hsp.common.security.Role;
import com.hsp.common.text.SafeText;
import com.hsp.common.validation.NoNullElements;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.Set;

/**
 * Change the name and the committee roles of a person (AC-6.2, F-003 AC-10.6). {@code roles} are committee roles only; the resident roles of the
 * person come from his flat links and are kept as they are. At least one role must remain in the end.
 */
public record UpdatePersonRequest(
        @NotBlank(message = "{validation.required}") @Size(min = 2, max = 100, message = "{validation.size}") @SafeText(startsWithLetterOrDigit = true) String name,
        @NotNull(message = "{validation.required}") @Size(max = 6, message = "{validation.size}") @NoNullElements Set<Role> roles,
        @NotNull(message = "{validation.required}") Long version) {}
