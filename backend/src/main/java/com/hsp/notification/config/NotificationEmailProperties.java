package com.hsp.notification.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * {@code hsp.notification.email.*} (F-010 design 8.4, F-025 design 5.3): whether e-mail is switched on, the no-reply From address and the
 * limits. The mail server itself is {@code spring.mail.*} (environment {@code MAIL_HOST} and so on, AC-19.1). No default switches e-mail
 * on outside local, dev and test.
 *
 * @param enabled e-mail is switched on on this server
 * @param fromAddress the address the e-mails come from (a no-reply address; no person's address is ever used, AC-5.2)
 * @param limits how many e-mails go out
 */
@ConfigurationProperties("hsp.notification.email")
public record NotificationEmailProperties(Boolean enabled, String fromAddress, Limits limits) {

    public NotificationEmailProperties {
        enabled = enabled != null && enabled;
        fromAddress = fromAddress == null ? "" : fromAddress.strip();
        limits = limits == null ? Limits.defaults() : limits;
    }

    /**
     * The mail limits (F-025 US-2). {@code StartupSettingsGuard} refuses values that are not positive, and in strict mode values above 100
     * times the default.
     *
     * @param loginPerDay login codes per day, whole installation
     * @param accountPerDay other account mails per day
     * @param otherPerDay all other mails per day (before F-025: {@code daily-limit}, {@code HSP_MAIL_DAILY_LIMIT}, still read)
     * @param societyFloor the smallest daily share of one society (AC-2.6)
     * @param loginCodesPerAddressHour login codes to one target address in 60 minutes (AC-2.5)
     * @param loginCodesKeptForKnown of these, how many only a known request may use (B-095); fewer than {@code loginCodesPerAddressHour}
     * @param proofCodesPerAddressHour codes that prove a mailbox, to one target address in 60 minutes (AC-2.5)
     */
    public record Limits(Integer loginPerDay, Integer accountPerDay, Integer otherPerDay, Integer societyFloor, Integer loginCodesPerAddressHour,
            Integer loginCodesKeptForKnown, Integer proofCodesPerAddressHour) {

        public Limits {
            loginPerDay = positive("login-per-day", loginPerDay, 1000);
            accountPerDay = positive("account-per-day", accountPerDay, 200);
            otherPerDay = positive("other-per-day", otherPerDay, 2000);
            societyFloor = positive("society-floor", societyFloor, 200);
            loginCodesPerAddressHour = positive("login-codes-per-address-hour", loginCodesPerAddressHour, 10);
            loginCodesKeptForKnown = positive("login-codes-kept-for-known", loginCodesKeptForKnown, 2);
            if (loginCodesKeptForKnown >= loginCodesPerAddressHour) {
                throw new IllegalArgumentException("hsp.notification.email.limits.login-codes-kept-for-known must be smaller than login-codes-per-address-hour");
            }
            proofCodesPerAddressHour = positive("proof-codes-per-address-hour", proofCodesPerAddressHour, 3);
        }

        public static Limits defaults() {
            return new Limits(null, null, null, null, null, null, null);
        }

        private static int positive(String key, Integer value, int byDefault) {
            if (value != null && value < 1) {
                throw new IllegalArgumentException("hsp.notification.email.limits." + key + " must be positive");
            }
            return value == null ? byDefault : value;
        }
    }
}
