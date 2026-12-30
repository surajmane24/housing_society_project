package com.hsp.complaint.repository;

import com.hsp.common.entity.HspRepository;
import com.hsp.complaint.entity.ComplaintEntry;
import com.hsp.complaint.entity.EntryKind;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

/** What happened to a complaint, oldest first. There are two reads on purpose: the raiser never gets an entry that is for handlers (AC-4.4, C-2). */
@Transactional(readOnly = true)
public interface ComplaintEntryRepository extends HspRepository<ComplaintEntry, UUID> {

    /** The key is unique in the society, so it may belong to another complaint or person: compare them and the hash. */
    Optional<ComplaintEntry> findByRequestKey(UUID requestKey);

    /** When this person wrote comments and notes after this moment, newest first, on any complaint (AC-10.8). */
    @Query("select e.happenedAt from ComplaintEntry e where e.actorMemberId = :me and e.kind in (com.hsp.complaint.entity.EntryKind.COMMENT, com.hsp.complaint.entity.EntryKind.NOTE)"
            + " and e.happenedAt > :after order by e.happenedAt desc")
    List<Instant> writtenAfter(@Param("me") UUID me, @Param("after") Instant after, Limit limit);

    /** What handlers did with this complaint after this moment, of these kinds, newest first (B-076). */
    @Query("select e from ComplaintEntry e where e.complaintId = :complaint and e.actorSide = com.hsp.complaint.entity.ActorSide.HANDLER and e.kind in :kinds and e.happenedAt > :after"
            + " order by e.happenedAt desc")
    List<ComplaintEntry> stepsOfHandlers(@Param("complaint") UUID complaint, @Param("kinds") Collection<EntryKind> kinds, @Param("after") Instant after);

    /** The entries of these kinds whose request can be compared: for {@link ComplaintEntry#forgetRequest()} only. */
    @Query("select e from ComplaintEntry e where e.complaintId = :complaint and e.kind in :kinds and e.requestHash is not null")
    List<ComplaintEntry> withRequest(@Param("complaint") UUID complaint, @Param("kinds") Collection<EntryKind> kinds);

    /** The only source of the resident view. */
    @Query("select e from ComplaintEntry e where e.complaintId = :complaint and e.audience = com.hsp.complaint.entity.EntryAudience.ALL"
            + " order by e.happenedAt, e.createdAt, e.id")
    List<ComplaintEntry> publicTimeline(@Param("complaint") UUID complaint);

    /** With the internal notes and every step of the committee: for the handler view only (guard rail {@code COMPLAINT_FULL_TIMELINE_ONLY_FOR_HANDLERS}). */
    @Query("select e from ComplaintEntry e where e.complaintId = :complaint order by e.happenedAt, e.createdAt, e.id")
    List<ComplaintEntry> fullTimeline(@Param("complaint") UUID complaint);
}
