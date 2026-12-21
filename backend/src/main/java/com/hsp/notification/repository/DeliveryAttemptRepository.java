package com.hsp.notification.repository;

import com.hsp.common.entity.HspRepository;
import com.hsp.notification.entity.DeliveryAttempt;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

/** Delivery attempts (read only; written by NotificationStore). */
@Transactional(readOnly = true)
public interface DeliveryAttemptRepository extends HspRepository<DeliveryAttempt, UUID> {
}
