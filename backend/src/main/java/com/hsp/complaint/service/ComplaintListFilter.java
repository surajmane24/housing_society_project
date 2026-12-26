package com.hsp.complaint.service;

import com.hsp.common.error.FieldViolation;
import com.hsp.common.text.TextRules;
import com.hsp.common.time.DayRange;
import com.hsp.complaint.dto.HandlerListQuery;
import com.hsp.complaint.entity.ComplaintAbout;
import com.hsp.complaint.entity.ComplaintCategory;
import com.hsp.complaint.entity.ComplaintStatus;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * What a handler looks for (AC-6.2, AC-6.3), checked. Pure.
 *
 * @param assignee null unless {@code assigned} is a member
 * @param from     first day in India, null: no bound; {@code to}: the last day, included
 * @param search   null: no search
 */
record ComplaintListFilter(Set<ComplaintStatus> statuses, ComplaintCategory category, ComplaintAbout about, Assigned assigned, UUID assignee, boolean pastTarget, LocalDate from, LocalDate to,
        HandlerListQuery.Rating rating, String search) {

    enum Assigned {
        ANYBODY,
        ME,
        NOBODY,
        MEMBER
    }

    /** @throws com.hsp.common.error.ValidationFailedException with every wrong field at once */
    static ComplaintListFilter of(HandlerListQuery q) {
        List<FieldViolation> v = new ArrayList<>();
        Assigned assigned = Assigned.ANYBODY;
        UUID assignee = null;
        String raw = TextRules.strip(q.assigned());
        if ("ME".equals(raw)) {
            assigned = Assigned.ME;
        } else if ("NONE".equals(raw)) {
            assigned = Assigned.NOBODY;
        } else if (raw != null && !raw.isEmpty()) {
            assigned = Assigned.MEMBER;
            assignee = uuid(raw);
            if (assignee == null) {
                v.add(new FieldViolation("assigned", "validation.invalid"));
            }
        }
        DayRange.check(v, "from", q.from(), "to", q.to());
        String search = ComplaintRules.check(v, ComplaintRules.Text.SEARCH, "q", q.q());
        ComplaintRules.require(v);
        return new ComplaintListFilter(q.status() == null ? Set.of() : Set.copyOf(q.status()), q.category(), q.about(), assigned, assignee, Boolean.TRUE.equals(q.pastTarget()), q.from(), q.to(),
                q.rating(), search);
    }

    private static UUID uuid(String raw) {
        try {
            UUID id = UUID.fromString(raw);
            return id.toString().equalsIgnoreCase(raw) ? id : null;
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    /** What somebody typed into the search box may be a name (design 5.6). */
    @Override
    public String toString() {
        return "ComplaintListFilter";
    }
}
