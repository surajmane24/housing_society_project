package com.hsp.people.dto;

import com.hsp.common.security.Role;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.Set;

/** Change name, roles and flat label of a person (AC-6.2). At least one role must remain. */
public record UpdatePersonRequest(
        @NotBlank(message = "{validation.required}") @Size(min = 2, max = 100, message = "{validation.size}") String name,
        @NotEmpty(message = "{validation.required}") Set<Role> roles,
        @Size(max = 30, message = "{validation.size}") String flatLabel,
        @NotNull(message = "{validation.required}") Long version) {}
