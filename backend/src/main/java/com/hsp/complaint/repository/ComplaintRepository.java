package com.hsp.complaint.repository;

import com.hsp.common.entity.HspRepository;
import com.hsp.complaint.entity.ClosedHow;
import com.hsp.complaint.entity.Complaint;
import com.hsp.complaint.entity.ComplaintCategory;
import com.hsp.complaint.entity.ComplaintStatus;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Limit;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** The complaints of the society of the request. Whether the caller may see one is asked in {@code ComplaintVisibility}, which every read goes through. */
@Transactional(readOnly = true)
public interface ComplaintRepository extends HspRepository<Complaint, UUID>, JpaSpecificationExecutor<Complaint> {

    /** What the raiser sees (AC-5.1, 5.5): he raised it, and it is about one of his current flats or a common area. The twin of {@code ComplaintVisibility.isRaiser}. */
    String MINE = "c.raisedByMemberId = :me and (c.about = com.hsp.complaint.entity.ComplaintAbout.COMMON_AREA or c.flatId in :flats)";

    /** With a row lock until the end of the transaction. Where the lock of the person is needed too, that one comes first, always (D-8). */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Transactional(propagation = Propagation.MANDATORY)
    @Query("select c from Complaint c where c.id = :id")
    Optional<Complaint> findWithLockById(@Param("id") UUID id);

    /** The key is unique in the society, so it may be the form of somebody else: compare the hash. */
    Optional<Complaint> findByRequestKey(UUID requestKey);

    /** When this person raised complaints after this moment, newest first; also those he cannot see any more (AC-15.1). */
    @Query("select c.raisedAt from Complaint c where c.raisedByMemberId = :me and c.raisedAt > :after order by c.raisedAt desc")
    List<Instant> raisedAfter(@Param("me") UUID me, @Param("after") Instant after, Limit limit);

    /** "My complaints" in one of these statuses, newest first and in no other order (design 0.7). {@code pattern}: lower case for LIKE; {@code %} finds every one. */
    @Query("select c from Complaint c where " + MINE + " and c.status in :statuses and (:pattern = '%' or lower(c.title) like :pattern escape '\\'"
            + " or concat('c-', cast(c.number as String)) like :pattern escape '\\') order by c.raisedAt desc, c.id")
    Page<Complaint> mine(@Param("me") UUID me, @Param("flats") Collection<UUID> flats, @Param("statuses") Collection<ComplaintStatus> statuses, @Param("pattern") String pattern, Pageable page);

    /** How many of "My complaints" are not in this status (AC-15.2). */
    @Query("select count(c) from Complaint c where " + MINE + " and c.status <> :status")
    long countMineNotIn(@Param("me") UUID me, @Param("flats") Collection<UUID> flats, @Param("status") ComplaintStatus status);

    /** @param handlers never empty */
    @Query("select count(case when c.status = com.hsp.complaint.entity.ComplaintStatus.OPEN then 1 end) as open,"
            + " count(case when c.status = com.hsp.complaint.entity.ComplaintStatus.IN_PROGRESS then 1 end) as inProgress,"
            + " count(case when c.status = com.hsp.complaint.entity.ComplaintStatus.RESOLVED then 1 end) as resolved,"
            + " count(case when c.status <> com.hsp.complaint.entity.ComplaintStatus.RESOLVED and c.solveBy < :now then 1 end) as pastTarget,"
            + " count(case when c.assigneeMemberId is null or c.assigneeMemberId not in :handlers then 1 end) as unassigned"
            + " from Complaint c where c.status <> com.hsp.complaint.entity.ComplaintStatus.CLOSED")
    Counts countNotClosed(@Param("handlers") Collection<UUID> handlers, @Param("now") Instant now);

    /** Whether any complaint that is Open or In progress has a "Solve by" before this moment. */
    @Query("select count(c) > 0 from Complaint c where c.status in (com.hsp.complaint.entity.ComplaintStatus.OPEN, com.hsp.complaint.entity.ComplaintStatus.IN_PROGRESS) and c.solveBy < :moment")
    boolean existsPastTarget(@Param("moment") Instant moment);

    /** Open or In progress and past "Solve by", by assignee; the row without one, and one of a person who is no handler any more, count for the society only. */
    @Query("select c.assigneeMemberId as assignee, count(c) as count from Complaint c where c.status in (com.hsp.complaint.entity.ComplaintStatus.OPEN,"
            + " com.hsp.complaint.entity.ComplaintStatus.IN_PROGRESS) and c.solveBy < :now group by c.assigneeMemberId")
    List<OfAssignee> countPastTargetByAssignee(@Param("now") Instant now);

    @Query("select count(c) as count, sum(c.ratingStars) as stars from Complaint c where c.ratingStars is not null and c.ratedAt >= :from")
    Ratings ratingsSince(@Param("from") Instant from);

    /** From this moment until before that one. */
    @Query("select count(c) as count, sum(c.ratingStars) as stars from Complaint c where c.ratingStars is not null and c.ratedAt >= :from and c.ratedAt < :until")
    Ratings ratingsBetween(@Param("from") Instant from, @Param("until") Instant until);

    /** From this moment until before that one; a category without a complaint is absent. */
    @Query("select c.category as category, count(c) as raised, count(case when c.status <> com.hsp.complaint.entity.ComplaintStatus.CLOSED then 1 end) as notClosed"
            + " from Complaint c where c.raisedAt >= :from and c.raisedAt < :until group by c.category")
    List<OfCategory> countRaisedByCategory(@Param("from") Instant from, @Param("until") Instant until);

    /** From this moment until before that one; a way of closing without a complaint is absent. */
    @Query("select c.closedHow as how, count(c) as count from Complaint c where c.status = com.hsp.complaint.entity.ComplaintStatus.CLOSED"
            + " and c.closedAt >= :from and c.closedAt < :until group by c.closedHow")
    List<OfClosing> countClosedByHow(@Param("from") Instant from, @Param("until") Instant until);

    /** Of the complaints that are not closed. */
    interface Counts {
        long getOpen();

        long getInProgress();

        long getResolved();

        long getPastTarget();

        long getUnassigned();
    }

    interface OfAssignee {
        /** Null: nobody. */
        UUID getAssignee();

        long getCount();
    }

    interface OfCategory {
        ComplaintCategory getCategory();

        long getRaised();

        long getNotClosed();
    }

    interface OfClosing {
        ClosedHow getHow();

        long getCount();
    }

    interface Ratings {
        long getCount();

        /** All stars together; null without a rating. */
        Long getStars();
    }
}
