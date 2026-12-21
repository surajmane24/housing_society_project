package com.hsp.notification;

import com.hsp.common.security.Role;
import com.hsp.notification.api.Channel;
import com.hsp.notification.api.NotificationCategory;
import com.hsp.notification.api.NotificationTypeDefinition;
import com.hsp.notification.api.SocietySwitch;
import com.hsp.notification.api.NotificationAudience;
import com.hsp.notification.api.Recipient;
import com.hsp.notification.api.Value;
import java.math.BigDecimal;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

/**
 * TEST ONLY: types for the slice A tests of the service itself (the money types come with slice E). They are contributed exactly as a
 * later feature does it (recipe 2.3); their English Templates are in {@code notifications-test.properties} (test profile).
 */
@Configuration
@Profile("test") // their Templates are only loaded in the test profile; the prod-profile tests start without them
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

    /** Slice C (AC-10.2): Urgent push, in-app and push; quiet hours, Preference Off and the hourly limit do not stop its push. */
    public static final String URGENT = "TEST_URGENT";

    /** Refined by {@link #testAudience()}: drops "Dropped Person", gives each other Recipient his own amount. */
    public static final String AUDIENCE = "TEST_AUDIENCE";

    /** Slice E, T-E0 (R-6a): a relation-bound Category like "Bills & payments", and an inbox-only type in it. */
    public static final String MONEY_CATEGORY = "TEST_MONEY_BOUND";
    public static final String MONEY_ITEM = "TEST_MONEY_ITEM";

    @Bean
    NotificationCategory testMoneyBoundCategory() {
        return NotificationCategory.of(MONEY_CATEGORY, false, true, EnumSet.allOf(Role.class)).asRelationBound();
    }

    @Bean
    NotificationTypeDefinition testMoneyItem() {
        return NotificationTypeDefinition.of(MONEY_ITEM, MONEY_CATEGORY).channels(Channel.IN_APP).placeholders("flat").build();
    }

    @Bean
    NotificationTypeDefinition testAudienceType() {
        return NotificationTypeDefinition.of(AUDIENCE, CATEGORY).channels(Channel.IN_APP).placeholders("amount").build();
    }

    @Bean
    NotificationAudience testAudience() {
        return new NotificationAudience() {
            @Override
            public Set<String> types() {
                return Set.of(AUDIENCE);
            }

            @Override
            public List<Recipient> refine(AudienceRequest request, List<Recipient> candidates) {
                return candidates.stream().filter(r -> !r.name().equals("Dropped Person"))
                        .map(r -> r.withValues(Map.of("amount", Value.money(new BigDecimal(r.name().length() + ".00"))))).toList();
            }
        };
    }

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

    @Bean
    NotificationTypeDefinition testUrgent() {
        return NotificationTypeDefinition.of(URGENT, CATEGORY).channels(Channel.IN_APP, Channel.PUSH).placeholders("flat")
                .priority(com.hsp.notification.api.Priority.URGENT).build();
    }
}
