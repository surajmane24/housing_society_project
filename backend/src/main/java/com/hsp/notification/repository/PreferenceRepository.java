package com.hsp.notification.repository;

import com.hsp.common.entity.HspRepository;
import com.hsp.notification.entity.Preference;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

/** Preferences per member, Category and Channel. */
@Transactional(readOnly = true)
public interface PreferenceRepository extends HspRepository<Preference, UUID> {
}
