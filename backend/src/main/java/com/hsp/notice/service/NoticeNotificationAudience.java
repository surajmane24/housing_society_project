package com.hsp.notice.service;

import com.hsp.notice.entity.Notice;
import com.hsp.notice.repository.NoticeRepository;
import com.hsp.notice.service.NoticeReaders.Reader;
import com.hsp.notification.api.NotificationAudience;
import com.hsp.notification.api.Recipient;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

/**
 * Who gets the message about a notice, decided when it is processed (F-008 D-1, AC-12.1): the candidates have any role in the society; the readers
 * among them stay ({@link NoticeReaders}, the rule of the feed), without the person who published it. Nobody when the notice is not live any more: it
 * was withdrawn before the message was made, and "Open" would lead nowhere.
 */
@Component
class NoticeNotificationAudience implements NotificationAudience {

    private final NoticeRepository notices;
    private final NoticeVisibility visibility;
    private final NoticeReaders readers;

    NoticeNotificationAudience(NoticeRepository notices, NoticeVisibility visibility, NoticeReaders readers) {
        this.notices = notices;
        this.visibility = visibility;
        this.readers = readers;
    }

    @Override
    public Set<String> types() {
        return Set.of(NoticeNotificationTypes.NOTICE_PUBLISHED, NoticeNotificationTypes.NOTICE_URGENT);
    }

    @Override
    public List<Recipient> refine(AudienceRequest request, List<Recipient> candidates) {
        Notice n = request.source() == null ? null : notices.findById(request.source().id()).orElse(null);
        if (n == null || !visibility.isLive(n)) {
            return List.of();
        }
        Set<UUID> reading = readers.among(candidates.stream().map(Recipient::memberId).toList()).stream().map(Reader::memberId).collect(Collectors.toSet());
        return candidates.stream().filter(r -> reading.contains(r.memberId()) && !r.memberId().equals(n.getPublishedByMemberId())).toList();
    }
}
