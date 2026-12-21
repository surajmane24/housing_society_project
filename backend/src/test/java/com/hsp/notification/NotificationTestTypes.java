package com.hsp.notification;

import com.hsp.common.security.Role;
import com.hsp.notification.api.Channel;
import com.hsp.notification.api.NotificationCategory;
import com.hsp.notification.api.NotificationTypeDefinition;
import com.hsp.notification.api.SocietySwitch;
import java.util.EnumSet;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * TEST ONLY: types for the slice A tests of the service itself (the money types come with slice E). They are contributed exactly as a
 * later feature does it (recipe 2.3); their English Templates are in {@code notifications-test.properties} (test profile).
 */
@Configuration
public class NotificationTestTypes {

    public static final String CATEGORY = "TEST_NOTICES";
    /** In-app, push and e-mail; Placeholders of every kind. */
    public static final String NOTICE = "TEST_NOTICE";
    /** Inbox only. */
    public static final String INBOX_ONLY = "TEST_INBOX_ONLY";
    /** Its Template uses {@code {who}}; a request without that Value is a template error (AC-1.4). */
    public static final String BROKEN = "TEST_BROKEN";
    /** Obeys the tenant switch (design 5.2 step 2). */
    public static final String TENANT_SWITCH = "TEST_TENANT_SWITCH";

    @Bean
    NotificationCategory testNoticesCategory() {
        return NotificationCategory.of(CATEGORY, false, true, EnumSet.allOf(Role.class));
    }

    @Bean
    NotificationTypeDefinition testNotice() {
        return NotificationTypeDefinition.of(NOTICE, CATEGORY).channels(Channel.IN_APP, Channel.PUSH, Channel.EMAIL)
                .placeholders("flat", "amount", "when", "month", "note", "kind").build();
    }

    @Bean
    NotificationTypeDefinition testInboxOnly() {
        return NotificationTypeDefinition.of(INBOX_ONLY, CATEGORY).channels(Channel.IN_APP).placeholders("flat").build();
    }

    @Bean
    NotificationTypeDefinition testBroken() {
        return NotificationTypeDefinition.of(BROKEN, CATEGORY).channels(Channel.IN_APP, Channel.PUSH).placeholders("who").build();
    }

    @Bean
    NotificationTypeDefinition testTenantSwitch() {
        return NotificationTypeDefinition.of(TENANT_SWITCH, CATEGORY).channels(Channel.IN_APP).placeholders("flat")
                .switches(SocietySwitch.TENANTS).build();
    }
}
