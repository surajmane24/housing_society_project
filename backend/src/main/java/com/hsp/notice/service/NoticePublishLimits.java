package com.hsp.notice.service;

import com.hsp.common.error.ErrorCode;
import com.hsp.common.error.HspException;
import com.hsp.common.time.DateText;
import com.hsp.notice.repository.NoticeRepository;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Component;

/**
 * How many notices a society may publish in 24 hours: Urgent ones (F-008 BR-9) and normal ones (B-067, D-3), each kind with places of its own (D-22).
 * Publishing is the only step of a notice that makes an Inbox item for every reader; a change, a pin and a withdrawal send nothing. Asked under
 * {@link NoticeLock}, so two managers never share the last place. A withdrawn notice keeps its place, because its message went out (Q25).
 */
@Component
class NoticePublishLimits {

    static final int MAX_URGENT = 3;
    static final Duration WINDOW = Duration.ofHours(24);

    private final NoticeRepository notices;
    private final int maxNormal;

    NoticePublishLimits(NoticeRepository notices, @Value("${hsp.notice.normal-per-day}") int maxNormal) {
        if (maxNormal < 1 || maxNormal > 200) {
            throw new IllegalStateException("hsp.notice.normal-per-day must be 1 to 200");
        }
        this.notices = notices;
        this.maxNormal = maxNormal;
    }

    /** @param nextAt null while {@code left} is more than 0 */
    record Room(int left, Instant nextAt) {}

    /** How many more notices of this kind are possible now, and when the next one is. */
    Room room(boolean urgent, Instant now) {
        int most = most(urgent);
        List<Instant> newest = notices.publishedAfter(urgent, now.minus(WINDOW), Limit.of(most));
        return newest.size() < most ? new Room(most - newest.size(), null) : new Room(0, newest.get(most - 1).plus(WINDOW));
    }

    /** @throws HspException when no place is left, with the time of the next one ({@code retryAt}) */
    void requirePlace(boolean urgent, Instant now) {
        Room room = room(urgent, now);
        if (room.left() > 0) {
            return;
        }
        String next = DateText.dateTime(room.nextAt());
        throw (urgent ? new HspException(ErrorCode.NOTICE_URGENT_LIMIT, "The limit of Urgent notices is reached", List.of(), next)
                : new HspException(ErrorCode.NOTICE_LIMIT, "The limit of normal notices is reached", List.of(), String.valueOf(maxNormal), next).with("most", maxNormal))
                .with("retryAt", room.nextAt().toString());
    }

    private int most(boolean urgent) {
        return urgent ? MAX_URGENT : maxNormal;
    }
}
