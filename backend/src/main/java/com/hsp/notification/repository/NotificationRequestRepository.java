package com.hsp.notification.repository;

import com.hsp.common.entity.HspRepository;
import com.hsp.notification.entity.NotificationRequestRecord;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

/** Notification requests (outbox rows); written only by NotificationStore. */
@Transactional(readOnly = true)
public interface NotificationRequestRepository extends HspRepository<NotificationRequestRecord, UUID> {

    /** The requests of one type that a member made (limits, design 5.9). */
    java.util.List<NotificationRequestRecord> findByTypeAndRequestedByMemberIdAndCreatedAtAfter(String type, UUID requestedByMemberId, java.time.Instant after);

    /** The newest processed requests of these types for a flat that reached somebody ("Last reminder", AC-13.6). */
    @org.springframework.data.jpa.repository.Query("""
            select r from NotificationRequestRecord r
             where r.flatId = :flat and r.type in :types and r.status = com.hsp.notification.entity.RequestStatus.DONE and r.recipientCount > 0
             order by r.createdAt desc, r.id desc
            """)
    java.util.List<NotificationRequestRecord> findLastReached(@org.springframework.data.repository.query.Param("flat") UUID flat,
            @org.springframework.data.repository.query.Param("types") java.util.Collection<String> types, org.springframework.data.domain.Pageable limit);

    /** Per flat, the newest request of these types since a time that is waiting or reached somebody (design 5.9, 24 h rule). */
    @org.springframework.data.jpa.repository.Query("""
            select r.flatId as flatId, max(r.createdAt) as at from NotificationRequestRecord r
             where r.flatId in :flats and r.type in :types and r.createdAt > :since
               and (r.status = com.hsp.notification.entity.RequestStatus.PENDING or r.recipientCount > 0)
             group by r.flatId
            """)
    java.util.List<FlatTime> findRecentPerFlat(@org.springframework.data.repository.query.Param("flats") java.util.Collection<UUID> flats,
            @org.springframework.data.repository.query.Param("types") java.util.Collection<String> types,
            @org.springframework.data.repository.query.Param("since") java.time.Instant since);

    interface FlatTime {
        UUID getFlatId();

        java.time.Instant getAt();
    }

    java.util.Optional<NotificationRequestRecord> findByTypeAndRequestKey(String type, String requestKey);
}
