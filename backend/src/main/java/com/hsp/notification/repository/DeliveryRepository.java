package com.hsp.notification.repository;

import com.hsp.common.entity.HspRepository;
import com.hsp.notification.entity.Delivery;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

/** Deliveries; claimed and finished by NotificationStore (design 5.4). */
@Transactional(readOnly = true)
public interface DeliveryRepository extends HspRepository<Delivery, UUID> {

    /** The Deliveries of one Notification (test message answer, log). */
    java.util.List<Delivery> findByNotificationId(UUID notificationId);

    /** The Deliveries of many Notifications (one page of the log). */
    java.util.List<Delivery> findByNotificationIdIn(java.util.Collection<UUID> notificationIds);
}
