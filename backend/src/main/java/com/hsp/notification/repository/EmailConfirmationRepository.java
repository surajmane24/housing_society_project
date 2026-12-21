package com.hsp.notification.repository;

import com.hsp.common.entity.HspRepository;
import com.hsp.notification.entity.EmailConfirmation;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

/** E-mail confirmation codes of members (US-6): only the keyed MACs of the code and the address are stored. */
@Transactional(readOnly = true)
public interface EmailConfirmationRepository extends HspRepository<EmailConfirmation, UUID> {

    /** Codes not yet used or replaced, newest first. */
    List<EmailConfirmation> findByMemberIdAndUsedAtIsNullOrderByCreatedAtDesc(UUID memberId);

    /** Codes made after the time, oldest first (the limit per hour counts every one, used or not). */
    List<EmailConfirmation> findByMemberIdAndCreatedAtAfterOrderByCreatedAtAsc(UUID memberId, Instant after);
}
