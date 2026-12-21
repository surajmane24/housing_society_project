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

    /**
     * The log (N15, design 3.1): newest first. Sentinels instead of null parameters: {@code type} and {@code category} empty = any,
     * {@code anyFlat} / {@code anyMember} true = no filter ({@code members} is then a one-element set no member has), {@code status}
     * empty = any (it matches when one external Delivery has it). {@code allCategories} (the Society Admin) or else {@code categories} is what the caller may see.
     */
    @org.springframework.data.jpa.repository.Query("""
            select n from Notification n
             where n.createdAt > :since and n.createdAt >= :from and n.createdAt < :to
               and (:allCategories = true or n.category in :categories)
               and (:type = '' or n.type = :type) and (:category = '' or n.category = :category)
               and (:anyFlat = true or n.flatId = :flatId)
               and (:anyMember = true or n.recipientMemberId in :members)
               and (:status = '' or exists (select d.id from Delivery d where d.notificationId = n.id and cast(d.status as String) = :status))
             order by n.createdAt desc, n.id desc
            """)
    org.springframework.data.domain.Page<Notification> findLog(@org.springframework.data.repository.query.Param("since") java.time.Instant since,
            @org.springframework.data.repository.query.Param("from") java.time.Instant from, @org.springframework.data.repository.query.Param("to") java.time.Instant to,
            @org.springframework.data.repository.query.Param("allCategories") boolean allCategories,
            @org.springframework.data.repository.query.Param("categories") java.util.Collection<String> categories,
            @org.springframework.data.repository.query.Param("type") String type, @org.springframework.data.repository.query.Param("category") String category,
            @org.springframework.data.repository.query.Param("anyFlat") boolean anyFlat, @org.springframework.data.repository.query.Param("flatId") UUID flatId,
            @org.springframework.data.repository.query.Param("anyMember") boolean anyMember, @org.springframework.data.repository.query.Param("members") java.util.Collection<UUID> members,
            @org.springframework.data.repository.query.Param("status") String status, org.springframework.data.domain.Pageable page);

    /** One log row, if it is inside the window and the caller may see its Category (N16). */
    @org.springframework.data.jpa.repository.Query("select n from Notification n where n.id = :id and n.createdAt > :since and (:allCategories = true or n.category in :categories)")
    java.util.Optional<Notification> findInLog(@org.springframework.data.repository.query.Param("id") UUID id, @org.springframework.data.repository.query.Param("since") java.time.Instant since,
            @org.springframework.data.repository.query.Param("allCategories") boolean allCategories, @org.springframework.data.repository.query.Param("categories") java.util.Collection<String> categories);
}
