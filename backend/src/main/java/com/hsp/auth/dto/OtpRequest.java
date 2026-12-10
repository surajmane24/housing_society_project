package com.hsp.auth.dto;

import com.hsp.common.contact.ValidMobile;
import jakarta.validation.constraints.NotBlank;

public record OtpRequest(@NotBlank(message = "{validation.required}") @ValidMobile String mobile) {}
