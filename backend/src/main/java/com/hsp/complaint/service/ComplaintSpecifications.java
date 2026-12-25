package com.hsp.complaint.service;

import com.hsp.common.text.SearchText;
import com.hsp.common.time.BusinessTime;
import com.hsp.complaint.dto.HandlerListQuery;
import com.hsp.complaint.entity.Complaint;
import com.hsp.complaint.entity.ComplaintStatus;
import com.hsp.flat.service.FlatRecipients;
import com.hsp.people.service.NotificationContacts;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Subquery;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.hibernate.query.criteria.HibernateCriteriaBuilder;
import org.hibernate.query.criteria.JpaSubQuery;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Component;

/** The filters and the search of "All complaints" as conditions of the database (D-14). Who may ask is decided in {@link ComplaintVisibility}. */
@Component
class ComplaintSpecifications {

    /** More than a society has members: a search for a common syllable must not lose complaints. */
    private static final int ALL_NAMES = 20_000;

    private final ComplaintHandlers handlers;
    private final FlatRecipients flats;
    private final NotificationContacts contacts;
    private final Clock clock;

    ComplaintSpecifications(ComplaintHandlers handlers, FlatRecipients flats, NotificationContacts contacts, Clock clock) {
        this.handlers = handlers;
        this.flats = flats;
        this.contacts = contacts;
        this.clock = clock;
    }

    Specification<Complaint> of(ComplaintListFilter f, UUID caller) {
        Set<UUID> handling = f.assigned() == ComplaintListFilter.Assigned.ANYBODY ? Set.of() : handlers.current().keySet();
        Set<UUID> flatIds = f.search() == null ? Set.of() : flats.flatIdsByLabel(f.search());
        Set<UUID> raisers = f.search() == null ? Set.of() : contacts.memberIdsByName(f.search(), ALL_NAMES);
        Instant now = clock.instant();
        return (c, query, cb) -> {
            List<Predicate> all = new ArrayList<>();
            if (!f.statuses().isEmpty()) {
                all.add(c.get("status").in(f.statuses()));
            }
            if (f.category() != null) {
                all.add(cb.equal(c.get("category"), f.category()));
            }
            if (f.about() != null) {
                all.add(cb.equal(c.get("about"), f.about()));
            }
            switch (f.assigned()) {
                case ANYBODY -> {}
                case ME -> all.add(cb.equal(c.get("assigneeMemberId"), caller));
                // a person who is no handler any more is nobody's assignee (AC-7.5)
                case MEMBER -> all.add(handling.contains(f.assignee()) ? cb.equal(c.get("assigneeMemberId"), f.assignee()) : cb.disjunction());
                case NOBODY -> {
                    all.add(cb.notEqual(c.get("status"), ComplaintStatus.CLOSED));
                    all.add(cb.or(cb.isNull(c.get("assigneeMemberId")), handling.isEmpty() ? cb.conjunction() : cb.not(c.get("assigneeMemberId").in(handling))));
                }
            }
            if (f.pastTarget()) {
                all.add(c.get("status").in(ComplaintStatus.OPEN, ComplaintStatus.IN_PROGRESS));
                all.add(cb.lessThan(c.<Instant>get("solveBy"), now));
            }
            if (f.from() != null) {
                all.add(cb.greaterThanOrEqualTo(c.<Instant>get("raisedAt"), startOf(f.from())));
            }
            if (f.to() != null) {
                all.add(cb.lessThan(c.<Instant>get("raisedAt"), startOf(f.to().plusDays(1))));
            }
            if (f.rating() != null) {
                all.add(rated(f.rating(), c, cb));
            }
            if (f.search() != null) {
                all.add(contains(f.search(), flatIds, raisers, c, query, cb));
            }
            return cb.and(all.toArray(Predicate[]::new));
        };
    }

    private static Predicate rated(HandlerListQuery.Rating wanted, Root<Complaint> c, CriteriaBuilder cb) {
        var stars = c.<Short>get("ratingStars");
        return switch (wanted) {
            case LOW -> cb.lessThanOrEqualTo(stars, (short) 2);
            case MID -> cb.equal(stars, (short) 3);
            case HIGH -> cb.greaterThanOrEqualTo(stars, (short) 4);
            case NONE -> cb.isNull(stars);
        };
    }

    /** AC-6.3. {@code searchText} is made by the database from the title and the description as they are now, so a text that was taken away is not in it (D-11). */
    private static Predicate contains(String text, Set<UUID> flatIds, Set<UUID> raisers, Root<Complaint> c, CriteriaQuery<?> query, CriteriaBuilder cb) {
        String pattern = SearchText.contains(text);
        List<Predicate> any = new ArrayList<>();
        any.add(cb.like(c.get("searchText"), pattern, SearchText.ESCAPE));
        any.add(cb.like(cb.concat(ComplaintNumbers.SEARCH_PREFIX, c.get("number").as(String.class)), pattern, SearchText.ESCAPE));
        if (!flatIds.isEmpty()) {
            any.add(c.get("flatId").in(oneArray(flatIds, query, cb)));
        }
        if (!raisers.isEmpty()) {
            any.add(c.get("raisedByMemberId").in(oneArray(raisers, query, cb)));
        }
        return cb.or(any.toArray(Predicate[]::new));
    }

    /**
     * The ids as one parameter. A name that everybody has gives thousands of ids; as a list of as many parameters the database can compare every complaint with
     * every one of them once it reuses a plan (5.6 s for 6,000 ids and 51,000 rows, tried on a separate database).
     */
    private static Subquery<UUID> oneArray(Set<UUID> ids, CriteriaQuery<?> query, CriteriaBuilder cb) {
        HibernateCriteriaBuilder h = (HibernateCriteriaBuilder) cb;
        JpaSubQuery<UUID> all = (JpaSubQuery<UUID>) query.subquery(UUID.class);
        return all.select(all.from(h.unnestArray(h.value(ids.toArray(UUID[]::new)))));
    }

    private static Instant startOf(LocalDate day) {
        return day.atStartOfDay(BusinessTime.ASIA_KOLKATA).toInstant();
    }
}
