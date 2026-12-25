package com.hsp.complaint.repository;

import com.hsp.common.entity.HspRepository;
import com.hsp.complaint.entity.ComplaintPhoto;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

/** The photos of a complaint and of its comments and notes, taken away ones too. Two reads on purpose, as in {@link ComplaintEntryRepository}. */
@Transactional(readOnly = true)
public interface ComplaintPhotoRepository extends HspRepository<ComplaintPhoto, UUID> {

    /** The only source of the resident view: no photo of an internal note (AC-5.11). */
    @Query("select p from ComplaintPhoto p where p.complaintId = :complaint and p.audience = com.hsp.complaint.entity.EntryAudience.ALL order by p.position, p.id")
    List<ComplaintPhoto> publicPhotos(@Param("complaint") UUID complaint);

    /** With the photos of internal notes: for the handler view only. */
    @Query("select p from ComplaintPhoto p where p.complaintId = :complaint order by p.position, p.id")
    List<ComplaintPhoto> allPhotos(@Param("complaint") UUID complaint);

    /** One photo in the view of the raiser: that of an internal note is not found by the same read as an id that never existed. */
    @Query("select p from ComplaintPhoto p where p.id = :id and p.complaintId = :complaint and p.audience = com.hsp.complaint.entity.EntryAudience.ALL")
    Optional<ComplaintPhoto> publicPhoto(@Param("complaint") UUID complaint, @Param("id") UUID id);

    /** One photo, also of an internal note: for handlers only. */
    @Query("select p from ComplaintPhoto p where p.id = :id and p.complaintId = :complaint")
    Optional<ComplaintPhoto> anyPhoto(@Param("complaint") UUID complaint, @Param("id") UUID id);
}
