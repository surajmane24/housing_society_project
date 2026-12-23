package com.hsp.notification.dto;

import com.hsp.common.validation.NoNullElements;
import com.hsp.notification.api.Channel;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;

/** N7: the switches to change. A Category that is not shown to the caller, the inbox, or a locked switch is refused (nothing is saved). */
public record MyNotificationSettingsUpdate(
        @NotEmpty(message = "{validation.required}") @Size(max = 100, message = "{validation.size}") @NoNullElements List<@Valid PreferenceChange> preferences) {

    public record PreferenceChange(
            @NotNull(message = "{validation.required}") @Pattern(regexp = "^[A-Z][A-Z0-9_]{1,39}$", message = "{validation.invalid}") String category,
            @NotNull(message = "{validation.required}") Channel channel,
            @NotNull(message = "{validation.required}") Boolean enabled) {}
}
