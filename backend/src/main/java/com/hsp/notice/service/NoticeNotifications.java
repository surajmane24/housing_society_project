package com.hsp.notice.service;

import com.hsp.common.security.Role;
import com.hsp.notice.entity.Notice;
import com.hsp.notification.api.NotificationRequest;
import com.hsp.notification.api.NotificationService;
import com.hsp.notification.api.RecipientRule;
import com.hsp.notification.api.Source;
import com.hsp.notification.api.Value;
import org.springframework.stereotype.Component;

/**
 * The one message about a notice (F-008 US-12): asked for in the transaction that publishes it, so there is none when that is rolled back, and only
 * one row is written there however many readers there are. The key is the notice, and a notice is published once with one type: nobody ever gets a
 * second one (AC-12.5). Who gets it is decided when it is processed, by {@link NoticeNotificationAudience}. Only the title goes out (AC-12.7).
 */
@Component
class NoticeNotifications {

    private final NotificationService notifications;

    NoticeNotifications(NotificationService notifications) {
        this.notifications = notifications;
    }

    void published(Notice n) {
        notifications.request(NotificationRequest.of(n.isUrgent() ? NoticeNotificationTypes.NOTICE_URGENT : NoticeNotificationTypes.NOTICE_PUBLISHED).key("notice:" + n.getId())
                .source(Source.of(NoticeNotificationTypes.SOURCE_KIND, n.getId())).recipients(RecipientRule.societyRoles(Role.values())).value("title", Value.text(n.getTitle()))
                .requestedBy(n.getPublishedByMemberId()).build());
    }
}
