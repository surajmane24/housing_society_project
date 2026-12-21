package com.hsp.notification;

import com.hsp.common.security.Role;
import com.hsp.notification.api.Channel;
import com.hsp.notification.api.NotificationCategory;
import com.hsp.notification.api.NotificationTypeDefinition;
import java.util.EnumSet;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

/**
 * TEST ONLY (slice D): two Categories that behave like the later real ones, so the settings screen can be checked for who sees what
 * (AC-9.6) and for a Category that is Off by default (BR-19), without waiting for the billing Category of slice E; and one
 * e-mail-only type (the log, AC-13.1).
 */
@Configuration
@Profile("test")
public class PreferenceTestCategories {

    /** Like "Bills and payments": owners, tenants and the committee roles, not family members. */
    public static final String MONEY_LIKE = "TEST_MONEY_LIKE";
    /** Like a promotional Category: switched Off until the person switches it On (BR-19). */
    public static final String PROMO = "TEST_PROMO";

    /** A type that is only an e-mail (no inbox item): the log shows its inbox as "no inbox" (design 3.2). */
    public static final String EMAIL_ONLY = "TEST_EMAIL_ONLY";

    @Bean
    NotificationTypeDefinition testEmailOnly() {
        return NotificationTypeDefinition.of(EMAIL_ONLY, NotificationTestTypes.CATEGORY).channels(Channel.EMAIL).build();
    }

    @Bean
    NotificationCategory testMoneyLikeCategory() {
        return NotificationCategory.of(MONEY_LIKE, false, true,
                EnumSet.of(Role.OWNER, Role.TENANT, Role.SOCIETY_ADMIN, Role.TREASURER, Role.COMMITTEE_MEMBER));
    }

    @Bean
    NotificationCategory testPromoCategory() {
        return NotificationCategory.of(PROMO, false, false, EnumSet.allOf(Role.class));
    }
}
