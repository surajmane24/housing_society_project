package com.hsp.complaint.entity;

import com.hsp.common.entity.BaseEntity;
import com.hsp.common.web.RequestKeys;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.SQLRestriction;

/**
 * One complaint with its state now (F-009 requirements 5.1, V25). Everything that happened is in {@link ComplaintEntry}. The texts are plain text and
 * never read as HTML; a text the committee took away is null and its {@code ...RemovedAt} says when. There is no setter: a step changes the fields that
 * belong together in one method. Who may see it is decided in {@code ComplaintVisibility} and nowhere else.
 */
@Entity
@Table(name = "complaint")
@SQLRestriction("deleted_at IS NULL")
public class Complaint extends BaseEntity {

    /** For handler steps; never in a resident answer (design 0.7). Raised by status, assignment, category and "Work given to" only (AC-8.7). */
    @Column(name = "state_version", nullable = false)
    private long stateVersion;

    /** Shown as C-1042; rising in the society, gaps are possible. */
    @Column(name = "number", nullable = false, updatable = false)
    private long number;

    @Enumerated(EnumType.STRING)
    @Column(name = "category", nullable = false, length = 30)
    private ComplaintCategory category;

    @Enumerated(EnumType.STRING)
    @Column(name = "about", nullable = false, updatable = false, length = 12)
    private ComplaintAbout about;

    @Column(name = "flat_id", updatable = false)
    private UUID flatId;

    @Column(name = "place", length = 80)
    private String place;

    @Column(name = "place_removed_at")
    private Instant placeRemovedAt;

    @Column(name = "title", length = 120)
    private String title;

    @Column(name = "title_removed_at")
    private Instant titleRemovedAt;

    @Column(name = "description", columnDefinition = "text")
    private String description;

    @Column(name = "description_removed_at")
    private Instant descriptionRemovedAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 12)
    private ComplaintStatus status;

    @Enumerated(EnumType.STRING)
    @Column(name = "closed_how", length = 10)
    private ClosedHow closedHow;

    @Column(name = "closed_at")
    private Instant closedAt;

    @Column(name = "raised_by_member_id", nullable = false, updatable = false)
    private UUID raisedByMemberId;

    @Column(name = "raised_at", nullable = false, updatable = false)
    private Instant raisedAt;

    /** May be a person who is no handler any more: that counts as unassigned everywhere (AC-7.5). */
    @Column(name = "assignee_member_id")
    private UUID assigneeMemberId;

    @Column(name = "assigned_by_member_id")
    private UUID assignedByMemberId;

    @Column(name = "assigned_at")
    private Instant assignedAt;

    /** Handlers only. */
    @Column(name = "work_given_to", length = 80)
    private String workGivenTo;

    @Column(name = "answer_by", nullable = false)
    private Instant answerBy;

    @Column(name = "first_answer_at")
    private Instant firstAnswerAt;

    /** The raising, or the last reopening: "Solve by" counts from here. */
    @Column(name = "solve_from", nullable = false)
    private Instant solveFrom;

    @Column(name = "solve_by", nullable = false)
    private Instant solveBy;

    /** The last time it became Resolved; the 7 times 24 hours of the automatic closing count from here. */
    @Column(name = "resolved_at")
    private Instant resolvedAt;

    @Column(name = "round", nullable = false)
    private short round;

    @Column(name = "raiser_reopen_count", nullable = false)
    private short raiserReopenCount;

    /** The last thing that happened which the raiser can see (AC-4.4). */
    @Column(name = "last_public_at", nullable = false)
    private Instant lastPublicAt;

    @Column(name = "comment_count", nullable = false)
    private short commentCount;

    @Column(name = "note_count", nullable = false)
    private short noteCount;

    @Column(name = "photo_count", nullable = false)
    private short photoCount;

    @Column(name = "rating_stars")
    private Short ratingStars;

    @Column(name = "rating_text", length = 500)
    private String ratingText;

    @Column(name = "rating_text_removed_at")
    private Instant ratingTextRemovedAt;

    @Column(name = "rated_at")
    private Instant ratedAt;

    /** The {@code Idempotency-Key} of the form (AC-2.6); unique per society. */
    @Column(name = "request_key", nullable = false, updatable = false)
    private UUID requestKey;

    /** Of everything the form said. A random value from the moment one of its texts is taken away (B-075). */
    @Column(name = "request_hash", nullable = false, length = 64)
    private String requestHash;

    /** Made by the database from the title and the description, in lower case; for the search only (D-14). */
    @Column(name = "search_text", insertable = false, updatable = false, columnDefinition = "text")
    private String searchText;

    protected Complaint() {}

    /**
     * A new, open complaint. The values are cleaned and checked before.
     *
     * @param flatId null for a common area
     * @param place  null for a flat, and when none was given
     */
    public Complaint(long number, ComplaintCategory category, ComplaintAbout about, UUID flatId, String place, String title, String description, UUID raisedBy, Instant raisedAt,
            Instant answerBy, Instant solveBy, UUID requestKey, String requestHash) {
        this.number = number;
        this.category = category;
        this.about = about;
        this.flatId = flatId;
        this.place = place;
        this.title = title;
        this.description = description;
        this.status = ComplaintStatus.OPEN;
        this.raisedByMemberId = raisedBy;
        this.raisedAt = raisedAt;
        this.answerBy = answerBy;
        this.solveFrom = raisedAt;
        this.solveBy = solveBy;
        this.round = 1;
        this.lastPublicAt = raisedAt;
        this.requestKey = requestKey;
        this.requestHash = requestHash;
    }

    // ---- the steps (BR-6). Whether one is possible now: ComplaintStatusPolicy. A step with a line the raiser reads takes the moment of that line; the others
    // take none for him, so they cannot move "last update" (design 0.7, trap 18).

    /** @param to null: nobody any more */
    public void assign(UUID to, UUID by, Instant at) {
        assigneeMemberId = to;
        assignedByMemberId = to == null ? null : by;
        assignedAt = to == null ? null : at;
        stateVersion++;
    }

    /** @param text null: taken away */
    public void giveWorkTo(String text) {
        workGivenTo = text;
        stateVersion++;
    }

    public void changeCategory(ComplaintCategory to, Instant newAnswerBy, Instant newSolveBy) {
        category = to;
        answerBy = newAnswerBy;
        solveBy = newSolveBy;
        stateVersion++;
    }

    public void start(Instant at) {
        changeStatus(ComplaintStatus.IN_PROGRESS, at);
        answered(at);
    }

    public void resolve(Instant at) {
        changeStatus(ComplaintStatus.RESOLVED, at);
        resolvedAt = at;
        answered(at);
    }

    /** By the raiser ("not solved") or by a handler: always a new round with a new "Solve by" (AC-13.5). */
    public void reopen(ActorSide by, Instant at, Instant newSolveBy) {
        changeStatus(ComplaintStatus.IN_PROGRESS, at);
        resolvedAt = null;
        round++;
        if (by == ActorSide.RAISER) {
            raiserReopenCount++;
        }
        solveFrom = at;
        solveBy = newSolveBy;
    }

    /** For good: by the raiser, or by HSP. */
    public void close(ClosedHow how, Instant at) {
        changeStatus(ComplaintStatus.CLOSED, at);
        closedHow = how;
        closedAt = at;
    }

    /** Once; the status and the numbers of the steps stay. */
    public void rate(int stars, String text, Instant at) {
        ratingStars = (short) stars;
        ratingText = text;
        ratedAt = at;
        lastPublicAt = at;
    }

    /** The raiser asks, or a handler answers him. No step: the number of the handlers stays (AC-8.7). */
    public void addComment(ActorSide by, Instant at) {
        commentCount++;
        lastPublicAt = at;
        if (by == ActorSide.HANDLER) {
            answered(at);
        }
    }

    /** Takes no moment: a note is nothing the raiser may notice (trap 18). */
    public void addNote() {
        noteCount++;
    }

    /** Of the complaint, a comment or a note alike (AC-10.2). Takes no moment either: the comment they come with does. */
    public void addPhotos(int more) {
        photoCount += (short) more;
    }

    /** The place is free again (Q27); nothing else moves (AC-11.6). */
    public void removePhoto() {
        photoCount--;
    }

    // ---- a text is taken away: for good, and nothing else changes (D-11, AC-11.6). The raiser sees when, but it is no news of his complaint.

    public void removeTitle(Instant at) {
        requestHash = RequestKeys.randomHash();
        title = null;
        titleRemovedAt = at;
    }

    public void removeDescription(Instant at) {
        requestHash = RequestKeys.randomHash();
        description = null;
        descriptionRemovedAt = at;
    }

    public void removePlace(Instant at) {
        requestHash = RequestKeys.randomHash();
        place = null;
        placeRemovedAt = at;
    }

    public void removeRatingText(Instant at) {
        ratingText = null;
        ratingTextRemovedAt = at;
    }

    private void changeStatus(ComplaintStatus to, Instant at) {
        status = to;
        lastPublicAt = at;
        stateVersion++;
    }

    /** AC-13.4: the first comment, "Start work" or "Resolve" of a handler. */
    private void answered(Instant at) {
        if (firstAnswerAt == null) {
            firstAnswerAt = at;
        }
    }

    public long getStateVersion() { return stateVersion; }
    public long getNumber() { return number; }
    public ComplaintCategory getCategory() { return category; }
    public ComplaintAbout getAbout() { return about; }
    public UUID getFlatId() { return flatId; }
    public String getPlace() { return place; }
    public Instant getPlaceRemovedAt() { return placeRemovedAt; }
    public String getTitle() { return title; }
    public Instant getTitleRemovedAt() { return titleRemovedAt; }
    public String getDescription() { return description; }
    public Instant getDescriptionRemovedAt() { return descriptionRemovedAt; }
    public ComplaintStatus getStatus() { return status; }
    public ClosedHow getClosedHow() { return closedHow; }
    public Instant getClosedAt() { return closedAt; }
    public UUID getRaisedByMemberId() { return raisedByMemberId; }
    public Instant getRaisedAt() { return raisedAt; }
    public UUID getAssigneeMemberId() { return assigneeMemberId; }
    public UUID getAssignedByMemberId() { return assignedByMemberId; }
    public Instant getAssignedAt() { return assignedAt; }
    public String getWorkGivenTo() { return workGivenTo; }
    public Instant getAnswerBy() { return answerBy; }
    public Instant getFirstAnswerAt() { return firstAnswerAt; }
    public Instant getSolveFrom() { return solveFrom; }
    public Instant getSolveBy() { return solveBy; }
    public Instant getResolvedAt() { return resolvedAt; }
    public int getRound() { return round; }
    public int getRaiserReopenCount() { return raiserReopenCount; }
    public Instant getLastPublicAt() { return lastPublicAt; }
    public int getCommentCount() { return commentCount; }
    public int getNoteCount() { return noteCount; }
    public int getPhotoCount() { return photoCount; }
    public Integer getRatingStars() { return ratingStars == null ? null : ratingStars.intValue(); }
    public String getRatingText() { return ratingText; }
    public Instant getRatingTextRemovedAt() { return ratingTextRemovedAt; }
    public Instant getRatedAt() { return ratedAt; }
    public UUID getRequestKey() { return requestKey; }
    public String getRequestHash() { return requestHash; }

    /** The id only: no text, name or place may end up in a log (design 5.6). */
    @Override
    public String toString() {
        return "Complaint[" + getId() + "]";
    }
}
