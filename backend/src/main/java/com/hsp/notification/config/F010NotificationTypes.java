package com.hsp.notification.config;

import com.hsp.common.security.Role;
import com.hsp.notification.api.Categories;
import com.hsp.notification.api.Channel;
import com.hsp.notification.api.NotificationCategory;
import com.hsp.notification.api.NotificationTypeDefinition;
import java.util.EnumSet;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * The Categories and types of F-010 itself (requirements section 7, design 5.1): "Account" (mandatory, everyone), "Committee
 * alerts" (Society Admin, Treasurer, AC-9.6), the e-mail code (e-mail only, secret Value) and the test message.
 */
@Configuration
public class F010NotificationTypes {

    public static final String EMAIL_CONFIRMATION_CODE = "EMAIL_CONFIRMATION_CODE";
    public static final String TEST_NOTIFICATION = "TEST_NOTIFICATION";

    @Bean
    public NotificationCategory accountCategory() {
        return NotificationCategory.of(Categories.ACCOUNT, true, true, EnumSet.allOf(Role.class));
    }

    @Bean
    public NotificationCategory committeeAlertsCategory() {
        return NotificationCategory.of(Categories.COMMITTEE_ALERTS, false, true, EnumSet.of(Role.SOCIETY_ADMIN, Role.TREASURER));
    }

    @Bean
    public NotificationTypeDefinition emailConfirmationCode() {
        return NotificationTypeDefinition.of(EMAIL_CONFIRMATION_CODE, Categories.ACCOUNT)
                .channels(Channel.EMAIL).placeholders("code").transientValues().unconfirmedEmailAllowed().accountMail().build();
    }

    @Bean
    public NotificationTypeDefinition testNotification() {
        return NotificationTypeDefinition.of(TEST_NOTIFICATION, Categories.ACCOUNT)
                .channels(Channel.IN_APP, Channel.PUSH, Channel.EMAIL).accountMail().build();
    }
}
