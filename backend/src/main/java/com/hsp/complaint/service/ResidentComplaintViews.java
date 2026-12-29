package com.hsp.complaint.service;

import com.hsp.complaint.dto.ResidentActions;
import com.hsp.complaint.dto.ResidentComplaintListItem;
import com.hsp.complaint.dto.ResidentComplaintView;
import com.hsp.complaint.dto.ResidentEntry;
import com.hsp.complaint.dto.ResidentRating;
import com.hsp.complaint.entity.ActorSide;
import com.hsp.complaint.entity.Complaint;
import com.hsp.complaint.entity.ComplaintEntry;
import com.hsp.complaint.entity.ComplaintStatus;
import com.hsp.complaint.repository.ComplaintEntryRepository;
import com.hsp.complaint.repository.ComplaintPhotoRepository;
import com.hsp.complaint.service.ComplaintPhotos.Places;
import com.hsp.complaint.service.ComplaintStatusPolicy.Action;
import com.hsp.flat.service.FlatRecipients;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * Builds what the raiser gets (AC-4.3), from {@code publicTimeline} and {@code publicPhotos} only. What he must not see (AC-4.4) is never read here, so it cannot slip out: guard rail
 * {@code COMPLAINT_RESIDENT_VIEW_KNOWS_NOTHING_INTERNAL}. Somebody of the committee is always "Committee", never a name.
 */
@Component
class ResidentComplaintViews {

    private final ComplaintEntryRepository entries;
    private final ComplaintPhotoRepository photoRows;
    private final ComplaintPhotos photos;
    private final FlatRecipients flats;
    private final Clock clock;

    ResidentComplaintViews(ComplaintEntryRepository entries, ComplaintPhotoRepository photoRows, ComplaintPhotos photos, FlatRecipients flats, Clock clock) {
        this.entries = entries;
        this.photoRows = photoRows;
        this.photos = photos;
        this.flats = flats;
        this.clock = clock;
    }

    /** In the order given, with one read for the labels of all. */
    List<ResidentComplaintListItem> listItems(List<Complaint> page) {
        Map<UUID, String> labels = flats.labels(page.stream().map(Complaint::getFlatId).filter(Objects::nonNull).toList());
        return page.stream().map(c -> new ResidentComplaintListItem(c.getId(), c.getNumber(), c.getCategory(), c.getTitle(), c.getAbout(), labels.get(c.getFlatId()), c.getPlace(), c.getStatus(),
                c.getClosedHow(), c.getRaisedAt(), c.getLastPublicAt())).toList();
    }

    /** @param me who asks: only for "this photo is mine" */
    ResidentComplaintView view(Complaint c, UUID me) {
        String flatLabel = c.getFlatId() == null ? null : flats.labels(List.of(c.getFlatId())).get(c.getFlatId());
        Places places = photos.places(photoRows.publicPhotos(c.getId()), me);
        List<ResidentEntry> timeline = entries.publicTimeline(c.getId()).stream().map(e -> entry(e, places)).toList();
        return new ResidentComplaintView(c.getId(), c.getNumber(), c.getCategory(), c.getAbout(), c.getFlatId(), flatLabel, c.getPlace(), c.getPlaceRemovedAt(), c.getTitle(), c.getTitleRemovedAt(), c.getDescription(),
                c.getDescriptionRemovedAt(), c.getStatus(), c.getClosedHow(), c.getClosedAt(), c.getRaisedAt(), c.getLastPublicAt(), statusVersion(c), reopenedTimes(c), confirmUntil(c),
                places.ofComplaint(), timeline, rating(c), actions(c, clock.instant()));
    }

    private static ResidentEntry entry(ComplaintEntry e, Places places) {
        return new ResidentEntry(e.getId(), ResidentEntry.Kind.valueOf(e.getKind().name()), e.getHappenedAt(), by(e.getActorSide()), e.getText(), e.getTextRemovedAt(), places.of(e.getId()));
    }

    private static ResidentEntry.By by(ActorSide side) {
        return switch (side) {
            case RAISER -> ResidentEntry.By.YOU;
            case HANDLER -> ResidentEntry.By.COMMITTEE;
            case SYSTEM -> ResidentEntry.By.SYSTEM;
        };
    }

    // ---- the same in both views ----

    static ResidentActions actions(Complaint c, Instant now) {
        return new ResidentActions(
                ComplaintStatusPolicy.allowed(Action.COMMENT, c.getStatus(), ActorSide.RAISER),
                ComplaintStatusPolicy.allowed(Action.CONFIRM, c.getStatus(), ActorSide.RAISER),
                ComplaintStatusPolicy.mayReopen(c.getStatus(), c.getRaiserReopenCount()),
                ComplaintStatusPolicy.allowed(Action.WITHDRAW, c.getStatus(), ActorSide.RAISER),
                ComplaintStatusPolicy.mayRate(c.getStatus(), c.getClosedHow(), c.getClosedAt(), c.getRatedAt() != null, now));
    }

    static ResidentRating rating(Complaint c) {
        return c.getRatedAt() == null ? null : new ResidentRating(c.getRatingStars(), c.getRatingText(), c.getRatingTextRemovedAt(), c.getRatedAt());
    }

    static long statusVersion(Complaint c) {
        return ComplaintStatusPolicy.statusVersion(c.getStatus(), c.getRound());
    }

    /** Every reopening counts, of the raiser and of the committee (R-15). */
    static int reopenedTimes(Complaint c) {
        return c.getRound() - 1;
    }

    /** Until when the raiser can answer before it closes by itself. */
    static Instant confirmUntil(Complaint c) {
        return c.getStatus() == ComplaintStatus.RESOLVED ? c.getResolvedAt().plus(ComplaintStatusPolicy.CONFIRM_WITHIN) : null;
    }
}
