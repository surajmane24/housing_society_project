package com.hsp.notification.dto;

import com.hsp.notification.device.DeviceRegistration.Platform;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

/**
 * N11 body (design 3.1, 3.3): the phone's platform, its push token (FCM token or hex APNs token: 16 to 512 characters of
 * {@code [A-Za-z0-9:_\-.]}) and the app language. The token is write-only: no answer ever contains it.
 */
public record DeviceRegistrationRequest(
        @NotNull(message = "{validation.required}") Platform platform,
        @Schema(accessMode = Schema.AccessMode.WRITE_ONLY, minLength = 16, maxLength = 512, pattern = "^[A-Za-z0-9:_\\-.]{16,512}$")
        @NotBlank(message = "{validation.required}") @Pattern(regexp = "[A-Za-z0-9:_\\-.]{16,512}", message = "{validation.invalid}")
        String pushToken,
        @Schema(allowableValues = {"en", "hi", "mr"})
        @NotBlank(message = "{validation.required}") @Pattern(regexp = "en|hi|mr", message = "{validation.invalid}") String appLanguage) {

    /** Never the token. */
    @Override
    public String toString() {
        return "DeviceRegistrationRequest[" + platform + " " + appLanguage + "]";
    }
}
