package com.hsp.auth.config;

import java.time.Duration;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * {@code hsp.auth.*}: every number of BR-5, BR-6, BR-8 and BR-12 is a setting, so it can change without new code.
 * The defaults are in {@code application.yml}; {@code StartupSettingsGuard} checks them at start-up.
 */
@ConfigurationProperties("hsp.auth")
public record HspAuthProperties(
        Duration codeTtl,
        int codeMaxTries,
        Duration resendAfter,
        int codesPerNumberHour,
        int codesPerNumberDay,
        int codesPerAddressHour,
        // F-025 AC-12.2: of these a single network address may use so many for one number
        int codesPerNumberAddressHour,
        int codesPerNumberAddressDay,
        // F-025 AC-12.3: so many codes more in 24 hours for a number on a device it logged in on, and for how long a device is known
        int deviceReservePerDay,
        Duration deviceTtl,
        int wrongCodesPerAddressHour,
        int wrongCodesPerAddressDay,
        int wrongCodesWarnDay,
        Duration accessTtl,
        Duration reuseWindow,
        int reuseMaxUses,
        Duration idleWeb,
        Duration idleMobile,
        Duration sessionMax,
        Duration inviteTtl,
        String jwtSecret,
        String hashKey,
        boolean cookieSecure,
        String codeDelivery,
        // F-025 design 5.4: the two queues after the answer, when a mail is tried (counted from the first try) and how long one try may take
        int resolveQueue,
        int sendQueue,
        List<Duration> sendTries,
        Duration sendTryTimeout) {

    @Override
    public String toString() {
        return "HspAuthProperties[secrets hidden]";
    }
}
