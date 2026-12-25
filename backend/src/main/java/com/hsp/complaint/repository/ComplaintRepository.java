package com.hsp.complaint.repository;

import com.hsp.common.entity.HspRepository;
import com.hsp.complaint.entity.Complaint;
import jakarta.persistence.LockModeType;
import java.util.Collection;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** The complaints of the society of the request. Whether the caller may see one is asked in {@code ComplaintVisibility}, which every read goes through. */
@Transactional(readOnly = true)
public interface ComplaintRepository extends HspRepository<Complaint, UUID> {

    /** With a row lock until the end of the transaction. Where the lock of the person is needed too, that one comes first, always (D-8). */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Transactional(propagation = Propagation.MANDATORY)
    @Query("select c from Complaint c where c.id = :id")
    Optional<Complaint> findWithLockById(@Param("id") UUID id);

    /** "My complaints", newest first: raised by this person, and about one of his current flats or a common area (AC-5.1, 5.5). */
    @Query("select c from Complaint c where c.raisedByMemberId = :me and (c.about = com.hsp.complaint.entity.ComplaintAbout.COMMON_AREA or c.flatId in :flats)"
            + " order by c.raisedAt desc, c.id")
    Page<Complaint> mine(@Param("me") UUID me, @Param("flats") Collection<UUID> flats, Pageable page);

    /** Every complaint of the society, newest first: for handlers. */
    @Query("select c from Complaint c order by c.raisedAt desc, c.id")
    Page<Complaint> newestFirst(Pageable page);
}
