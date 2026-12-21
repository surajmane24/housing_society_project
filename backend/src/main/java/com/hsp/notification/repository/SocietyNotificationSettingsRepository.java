package com.hsp.notification.repository;

import com.hsp.common.entity.HspRepository;
import com.hsp.notification.entity.SocietyNotificationSettings;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

/** The one live settings row of the society, if any. */
@Transactional(readOnly = true)
public interface SocietyNotificationSettingsRepository extends HspRepository<SocietyNotificationSettings, UUID> {
}
