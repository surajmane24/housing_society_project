package com.hsp.notice.service;

import com.hsp.notice.entity.Notice;
import com.hsp.notice.repository.NoticeRepository;
import com.hsp.notification.api.NotificationSourceAccess;
import com.hsp.notification.api.NotificationSourceGate;
import com.hsp.notification.api.Source;
import java.util.Collection;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * The Source "notice" for F-010: "Open" of an Inbox item only while the person may see the notice (AC-6.6, AC-12.4), and no push any more about a
 * notice that is not live (AC-12.8).
 */
@Component
class NoticeSourceAccess implements NotificationSourceAccess, NotificationSourceGate {

    private final NoticeRepository notices;
    private final NoticeVisibility visibility;

    NoticeSourceAccess(NoticeRepository notices, NoticeVisibility visibility) {
        this.notices = notices;
        this.visibility = visibility;
    }

    @Override
    public Set<String> sourceKinds() {
        return Set.of(NoticeNotificationTypes.SOURCE_KIND);
    }

    @Override
    @Transactional(readOnly = true)
    public boolean available(UUID memberId, Source source) {
        return notices.findById(source.id()).filter(n -> visibility.maySee(memberId, n)).isPresent();
    }

    @Override
    @Transactional(readOnly = true)
    public Set<UUID> closed(String sourceKind, Collection<UUID> sourceIds) {
        Set<UUID> closed = new HashSet<>(sourceIds);
        notices.findAllById(sourceIds).stream().filter(visibility::isLive).map(Notice::getId).forEach(closed::remove);
        return closed;
    }
}
