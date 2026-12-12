package com.hsp.auth.config;

import java.time.Duration;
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
        String codeDelivery) {

    @Override
    public String toString() {
        return "HspAuthProperties[secrets hidden]";
    }
}
