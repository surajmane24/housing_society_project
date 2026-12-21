package com.hsp.notification.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * {@code hsp.notification.email.*} (design 8.4): whether e-mail is switched on, the no-reply From address and the daily limit for the
 * whole installation. The mail server itself is {@code spring.mail.*} (environment {@code MAIL_HOST} and so on, AC-19.1). No default
 * switches e-mail on outside local, dev and test.
 *
 * @param enabled e-mail is switched on on this server
 * @param fromAddress the address the e-mails come from (a no-reply address; no person's address is ever used, AC-5.2)
 * @param dailyLimit most e-mails handed to the mail server per day (AC-18.6)
 */
@ConfigurationProperties("hsp.notification.email")
public record NotificationEmailProperties(Boolean enabled, String fromAddress, Integer dailyLimit) {

    public NotificationEmailProperties {
        enabled = enabled != null && enabled;
        fromAddress = fromAddress == null ? "" : fromAddress.strip();
        dailyLimit = dailyLimit == null || dailyLimit < 1 ? 2000 : dailyLimit;
    }
}
