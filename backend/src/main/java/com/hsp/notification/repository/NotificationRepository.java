package com.hsp.notification.repository;

import com.hsp.common.entity.HspRepository;
import com.hsp.notification.entity.Notification;
import java.util.List;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

/** Notifications of the society. */
@Transactional(readOnly = true)
public interface NotificationRepository extends HspRepository<Notification, UUID> {

    List<Notification> findByRequestId(UUID requestId);
}
