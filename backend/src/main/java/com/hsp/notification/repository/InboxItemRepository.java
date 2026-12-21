package com.hsp.notification.repository;

import com.hsp.common.entity.HspRepository;
import com.hsp.notification.entity.InboxItem;
import java.time.Instant;
import java.util.Collection;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

/**
 * Inbox items. Every query of a person's inbox filters by the person and by BR-17: an item of a flat is shown only while the person
 * has a current link to that flat ({@code flats}; never empty, the service passes a placeholder id when there is none).
 */
@Transactional(readOnly = true)
public interface InboxItemRepository extends HspRepository<InboxItem, UUID> {

    @Query("""
            select i from InboxItem i
             where i.recipientMemberId = :member and (i.flatId is null or i.flatId in :flats)
               and (:unreadOnly = false or i.readAt is null) and (:category is null or i.category = :category)
             order by i.createdAt desc, i.id desc
            """)
    Page<InboxItem> findVisible(@Param("member") UUID member, @Param("flats") Collection<UUID> flats, @Param("unreadOnly") boolean unreadOnly,
            @Param("category") String category, Pageable page);

    @Query("""
            select i from InboxItem i
             where i.id = :id and i.recipientMemberId = :member and (i.flatId is null or i.flatId in :flats)
            """)
    Optional<InboxItem> findVisible(@Param("id") UUID id, @Param("member") UUID member, @Param("flats") Collection<UUID> flats);

    @Query("""
            select count(i) from InboxItem i
             where i.recipientMemberId = :member and (i.flatId is null or i.flatId in :flats) and i.readAt is null
            """)
    long countUnread(@Param("member") UUID member, @Param("flats") Collection<UUID> flats);

    /** N5: only the caller's visible unread items. */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Transactional
    @Query("""
            update InboxItem i set i.readAt = :at, i.updatedAt = :at, i.updatedBy = :actor, i.version = i.version + 1
             where i.recipientMemberId = :member and (i.flatId is null or i.flatId in :flats) and i.readAt is null
            """)
    int markAllRead(@Param("member") UUID member, @Param("flats") Collection<UUID> flats, @Param("at") Instant at, @Param("actor") String actor);

    @Query("select count(i) from InboxItem i where i.sourceKind = :kind and i.sourceId = :id and i.readAt is not null")
    long countReadOfSource(@Param("kind") String kind, @Param("id") UUID id);

    @Query("select count(i) from InboxItem i where i.sourceKind = :kind and i.sourceId = :id and i.readAt is null")
    long countUnreadOfSource(@Param("kind") String kind, @Param("id") UUID id);
}
