package com.hsp.notification.repository;

import com.hsp.common.entity.HspRepository;
import com.hsp.notification.entity.NotificationRequestRecord;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

/** Notification requests (outbox rows); written only by NotificationStore. */
@Transactional(readOnly = true)
public interface NotificationRequestRepository extends HspRepository<NotificationRequestRecord, UUID> {
}
