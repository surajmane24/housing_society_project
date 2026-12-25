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
 * Inbox items. Every query of a person's inbox uses {@link #VISIBLE}: the person's own items, and an item of a flat only while the
 * person has a current link to that flat (BR-17, {@code flats}); for a relation-bound Category ({@code bound}, Manager ruling 4a,
 * R-6a) only while that current link has one of the relations stored with the item ({@code ownerFlats}, {@code tenantFlats},
 * {@code familyFlats}: the flats of his current links of that relation). An empty {@code audienceRelations} means "any link" (rules
 * that name persons, rows from before V19). No collection is ever empty: the service passes an id or code nothing has.
 */
@Transactional(readOnly = true)
public interface InboxItemRepository extends HspRepository<InboxItem, UUID> {

    String VISIBLE = """
            i.recipientMemberId = :member and (
                 i.flatId is null
              or (i.flatId in :flats and (i.audienceRelations = '' or i.category not in :bound))
              or (i.category in :bound and (
                      (i.flatId in :ownerFlats and i.audienceRelations like '%OWNER%')
                   or (i.flatId in :tenantFlats and i.audienceRelations like '%TENANT%')
                   or (i.flatId in :familyFlats and i.audienceRelations like '%FAMILY%'))))
            """;

    @Query("select i from InboxItem i where " + VISIBLE + """
               and (:unreadOnly = false or i.readAt is null) and (:category is null or i.category = :category)
             order by i.createdAt desc, i.id desc
            """)
    Page<InboxItem> findVisible(@Param("member") UUID member, @Param("flats") Collection<UUID> flats, @Param("bound") Collection<String> bound,
            @Param("ownerFlats") Collection<UUID> ownerFlats, @Param("tenantFlats") Collection<UUID> tenantFlats,
            @Param("familyFlats") Collection<UUID> familyFlats, @Param("unreadOnly") boolean unreadOnly, @Param("category") String category,
            Pageable page);

    @Query("select i from InboxItem i where i.id = :id and " + VISIBLE)
    Optional<InboxItem> findVisible(@Param("id") UUID id, @Param("member") UUID member, @Param("flats") Collection<UUID> flats,
            @Param("bound") Collection<String> bound, @Param("ownerFlats") Collection<UUID> ownerFlats,
            @Param("tenantFlats") Collection<UUID> tenantFlats, @Param("familyFlats") Collection<UUID> familyFlats);

    @Query("select count(i) from InboxItem i where i.readAt is null and " + VISIBLE)
    long countUnread(@Param("member") UUID member, @Param("flats") Collection<UUID> flats, @Param("bound") Collection<String> bound,
            @Param("ownerFlats") Collection<UUID> ownerFlats, @Param("tenantFlats") Collection<UUID> tenantFlats,
            @Param("familyFlats") Collection<UUID> familyFlats);

    /** N5: only the caller's visible unread items. */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Transactional
    @Query("update InboxItem i set i.readAt = :at, i.updatedAt = :at, i.updatedBy = :actor, i.version = i.version + 1 where i.readAt is null and "
            + VISIBLE)
    int markAllRead(@Param("member") UUID member, @Param("flats") Collection<UUID> flats, @Param("bound") Collection<String> bound,
            @Param("ownerFlats") Collection<UUID> ownerFlats, @Param("tenantFlats") Collection<UUID> tenantFlats,
            @Param("familyFlats") Collection<UUID> familyFlats, @Param("at") Instant at, @Param("actor") String actor);

    /**
     * F-008: the member's unread items of this Source. The version stays: the inbox marks the same item Read by itself when a push is tapped, and
     * that save must not fail because of this one. The persistence context is not cleared, because it is the calling feature's.
     */
    @Modifying(flushAutomatically = true)
    @Transactional
    @Query("update InboxItem i set i.readAt = :at, i.updatedAt = :at, i.updatedBy = :actor where i.readAt is null and i.recipientMemberId = :member"
            + " and i.sourceKind = :kind and i.sourceId = :id")
    int markReadOfSource(@Param("member") UUID member, @Param("kind") String kind, @Param("id") UUID id, @Param("at") Instant at, @Param("actor") String actor);

    @Query("select count(i) from InboxItem i where i.sourceKind = :kind and i.sourceId = :id and i.readAt is not null")
    long countReadOfSource(@Param("kind") String kind, @Param("id") UUID id);

    @Query("select count(i) from InboxItem i where i.sourceKind = :kind and i.sourceId = :id and i.readAt is null")
    long countUnreadOfSource(@Param("kind") String kind, @Param("id") UUID id);
}
