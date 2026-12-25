package com.hsp.notice.service;

import com.hsp.common.security.Role;
import com.hsp.notification.api.Channel;
import com.hsp.notification.api.NotificationCategory;
import com.hsp.notification.api.NotificationTypeDefinition;
import com.hsp.notification.api.Priority;
import java.util.EnumSet;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * The Category "Notices" and its two Notification types (F-008 US-12, design 8), contributed to F-010: in the inbox and by push, never by e-mail
 * (Q15). The Priority of the type is all that F-008 says about Urgent; what it means for quiet hours, switches and limits is F-010's (C-3). The
 * Category is not relation-bound: a notice belongs to no flat. The Templates are in {@code notifications*.properties}.
 */
@Configuration
public class NoticeNotificationTypes {

    public static final String CATEGORY = "NOTICES";
    public static final String NOTICE_PUBLISHED = "NOTICE_PUBLISHED";
    public static final String NOTICE_URGENT = "NOTICE_URGENT";
    /** The Source kind: "Open" leads to the notice. */
    public static final String SOURCE_KIND = "NOTICE";

    /** Everybody finds the switch in the own settings (AC-12.3). */
    @Bean
    public NotificationCategory noticesCategory() {
        return NotificationCategory.of(CATEGORY, false, true, EnumSet.allOf(Role.class));
    }

    @Bean
    public NotificationTypeDefinition noticePublishedType() {
        return NotificationTypeDefinition.of(NOTICE_PUBLISHED, CATEGORY).channels(Channel.IN_APP, Channel.PUSH).placeholders("title").build();
    }

    @Bean
    public NotificationTypeDefinition noticeUrgentType() {
        return NotificationTypeDefinition.of(NOTICE_URGENT, CATEGORY).channels(Channel.IN_APP, Channel.PUSH).placeholders("title").priority(Priority.URGENT).build();
    }
}
