package com.hsp.notification.repository;

import com.hsp.common.entity.HspRepository;
import com.hsp.notification.api.AddressProofs.Purpose;
import com.hsp.notification.entity.EmailConfirmation;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

/** Codes of members that prove an address (F-010 US-6, F-025 US-8): only the keyed MACs of the code and the address are stored. */
@Transactional(readOnly = true)
public interface EmailConfirmationRepository extends HspRepository<EmailConfirmation, UUID> {

    /** Codes and proofs not yet used or replaced, newest first. */
    List<EmailConfirmation> findByMemberIdAndUsedAtIsNullOrderByCreatedAtDesc(UUID memberId);

    /** Codes made after the time, oldest first (the limit per hour counts every one, used or not). */
    List<EmailConfirmation> findByMemberIdAndPurposeAndCreatedAtAfterOrderByCreatedAtAsc(UUID memberId, Purpose purpose, Instant after);

    /** What one session asked for since the time, newest first, used or not. */
    List<EmailConfirmation> findByMemberIdAndSessionIdAndCreatedAtAfterOrderByCreatedAtDesc(UUID memberId, UUID sessionId, Instant after);
}
