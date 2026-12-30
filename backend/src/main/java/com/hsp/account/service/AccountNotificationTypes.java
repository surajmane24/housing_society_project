package com.hsp.account.service;

import com.hsp.notification.api.AddressProofs.Purpose;
import com.hsp.notification.api.Categories;
import com.hsp.notification.api.Channel;
import com.hsp.notification.api.NotificationTypeDefinition;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * The codes and the messages of a changed login address (F-025 US-8, US-9, design 5.7). The mails go to the old and to the new address, which exist
 * only in memory, whatever the status of the person is, and count as account mails; the message to
 * the old address has places of its own and waits for the next day when none is left (B-091). No text of any type holds an address or a number. Templates:
 * {@code notifications-f025*.properties} (drafts in Hindi and Marathi until they are approved);
 * the variants for an address nobody confirmed, which name no person (B-097), in {@code notifications-p1*.properties}.
 */
@Configuration
public class AccountNotificationTypes {

    /** To the address the person had. Never names the new one. */
    public static final String LOGIN_EMAIL_CHANGED_OLD = "LOGIN_EMAIL_CHANGED_OLD";
    /** To the address the person has now. Never names the old one. */
    public static final String LOGIN_EMAIL_CHANGED_NEW = "LOGIN_EMAIL_CHANGED_NEW";
    /** Inbox item of the person himself (Active people only, N-2). */
    public static final String LOGIN_EMAIL_CHANGED = "LOGIN_EMAIL_CHANGED";
    /** To the other Active Society Admins when somebody else changed the address or the number of a person with a committee role (AC-9.6). */
    public static final String COMMITTEE_LOGIN_CHANGED = "COMMITTEE_LOGIN_CHANGED";

    /** The code of step 1, to the address the person has now. */
    @Bean
    public NotificationTypeDefinition emailChangeCodeCurrentType() {
        return code(Purpose.CHANGE_CURRENT);
    }

    /** The code of step 2, to the address he wants. */
    @Bean
    public NotificationTypeDefinition emailChangeCodeNewType() {
        return code(Purpose.CHANGE_NEW);
    }

    @Bean
    public NotificationTypeDefinition loginEmailChangedOldType() {
        return changed(LOGIN_EMAIL_CHANGED_OLD).formerAddressMail().build();
    }

    @Bean
    public NotificationTypeDefinition loginEmailChangedNewType() {
        return changed(LOGIN_EMAIL_CHANGED_NEW).accountMail().build();
    }

    @Bean
    public NotificationTypeDefinition loginEmailChangedType() {
        return NotificationTypeDefinition.of(LOGIN_EMAIL_CHANGED, Categories.ACCOUNT).channels(Channel.IN_APP).placeholders("when", "by").build();
    }

    @Bean
    public NotificationTypeDefinition committeeLoginChangedType() {
        return NotificationTypeDefinition.of(COMMITTEE_LOGIN_CHANGED, Categories.COMMITTEE_ALERTS).channels(Channel.IN_APP, Channel.PUSH)
                .placeholders("who", "what", "person").build();
    }

    private static NotificationTypeDefinition code(Purpose purpose) {
        return NotificationTypeDefinition.of(purpose.notificationType(), Categories.ACCOUNT).channels(Channel.EMAIL).placeholders("code", "name", "society")
                .transientValues().addressFromRequest().unconfirmedEmailAllowed().anyStatus().accountMail().placeTakenByRequest().build();
    }

    private static NotificationTypeDefinition.Builder changed(String code) {
        return NotificationTypeDefinition.of(code, Categories.ACCOUNT).channels(Channel.EMAIL).placeholders("name", "society", "when", "by")
                .addressFromRequest().unconfirmedEmailAllowed().anyStatus();
    }
}
