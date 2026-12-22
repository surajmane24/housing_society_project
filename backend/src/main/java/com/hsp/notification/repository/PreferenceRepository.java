package com.hsp.notification.repository;

import com.hsp.common.entity.HspRepository;
import com.hsp.notification.entity.Preference;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

/** Preferences per member, Category and Channel. */
@Transactional(readOnly = true)
public interface PreferenceRepository extends HspRepository<Preference, UUID> {

    /** The Preferences of these members for one Category (every Channel). */
    List<Preference> findByMemberIdInAndCategory(Collection<UUID> memberIds, String category);

    /** Every Preference of one member (own settings screen, N6, N7). */
    List<Preference> findByMemberId(UUID memberId);
}
