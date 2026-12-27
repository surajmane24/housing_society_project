package com.hsp.flat.dto;

import com.hsp.common.contact.ValidEmail;
import com.hsp.common.contact.ValidMobile;
import com.hsp.common.text.SafeText;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;
import java.util.UUID;

/**
 * Who is meant: an existing person of the society ({@code memberId}) or a new one ({@code name}, {@code mobile} and
 * {@code email}, invited as in F-002; the address is where his login codes go, F-025). The address of an existing person is never changed here. {@code reactivate} confirms that a deactivated person gets access back (BR-11). The service checks that exactly one of the
 * two ways is used.
 */
public record PersonChoice(UUID memberId,
        @Size(min = 2, max = 100, message = "{validation.size}") @SafeText(startsWithLetterOrDigit = true) String name,
        @ValidMobile String mobile, @ValidEmail @Schema(format = "email") String email, Boolean reactivate) {

    public boolean reactivates() {
        return Boolean.TRUE.equals(reactivate);
    }
}
