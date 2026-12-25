package com.hsp.complaint.service;

import static com.hsp.complaint.entity.ActorSide.HANDLER;
import static com.hsp.complaint.entity.ActorSide.RAISER;
import static com.hsp.complaint.entity.ActorSide.SYSTEM;
import static com.hsp.complaint.entity.ComplaintStatus.CLOSED;
import static com.hsp.complaint.entity.ComplaintStatus.IN_PROGRESS;
import static com.hsp.complaint.entity.ComplaintStatus.OPEN;
import static com.hsp.complaint.entity.ComplaintStatus.RESOLVED;

import com.hsp.complaint.entity.ActorSide;
import com.hsp.complaint.entity.ClosedHow;
import com.hsp.complaint.entity.ComplaintStatus;
import java.time.Duration;
import java.time.Instant;
import java.util.EnumSet;
import java.util.Optional;
import java.util.Set;

/**
 * What may happen to a complaint in which status, by which side, and where it leads (BR-6): the only place that knows. Pure, every cell is tested. Whether
 * a person <b>is</b> the raiser or a handler is decided in {@link ComplaintVisibility}.
 */
public final class ComplaintStatusPolicy {

    /** The raiser says "not solved" at most this often (AC-9.3). */
    public static final int MAX_RAISER_REOPENINGS = 2;
    /** "Resolved" becomes "Closed" by itself after this time (AC-9.5). */
    public static final Duration CONFIRM_WITHIN = Duration.ofDays(7);
    /** After the closing (AC-12.1). */
    public static final Duration RATE_WITHIN = Duration.ofDays(30);

    public enum Action {
        /** Assign, change the assignee, or unassign. */
        ASSIGN(null, EnumSet.of(HANDLER), EnumSet.of(OPEN, IN_PROGRESS)),
        WORK_GIVEN_TO(null, EnumSet.of(HANDLER), EnumSet.of(OPEN, IN_PROGRESS, RESOLVED)),
        CHANGE_CATEGORY(null, EnumSet.of(HANDLER), EnumSet.of(OPEN, IN_PROGRESS)),
        START(IN_PROGRESS, EnumSet.of(HANDLER), EnumSet.of(OPEN)),
        RESOLVE(RESOLVED, EnumSet.of(HANDLER), EnumSet.of(OPEN, IN_PROGRESS)),
        /** By the committee: it was resolved by mistake. */
        REOPEN(IN_PROGRESS, EnumSet.of(HANDLER), EnumSet.of(RESOLVED)),
        /** "No, it is not solved"; how often: {@link #MAX_RAISER_REOPENINGS}. */
        NOT_SOLVED(IN_PROGRESS, EnumSet.of(RAISER), EnumSet.of(RESOLVED)),
        CONFIRM(CLOSED, EnumSet.of(RAISER), EnumSet.of(RESOLVED)),
        WITHDRAW(CLOSED, EnumSet.of(RAISER), EnumSet.of(OPEN, IN_PROGRESS)),
        AUTO_CLOSE(CLOSED, EnumSet.of(SYSTEM), EnumSet.of(RESOLVED)),
        /** A comment of the raiser, or a reply of a handler to him. */
        COMMENT(null, EnumSet.of(RAISER, HANDLER), EnumSet.of(OPEN, IN_PROGRESS, RESOLVED)),
        /** An internal note. */
        NOTE(null, EnumSet.of(HANDLER), EnumSet.allOf(ComplaintStatus.class)),
        /** Any text or photo, with a reason. */
        REMOVE(null, EnumSet.of(HANDLER), EnumSet.allOf(ComplaintStatus.class)),
        REMOVE_OWN_PHOTO(null, EnumSet.of(RAISER, HANDLER), EnumSet.of(OPEN, IN_PROGRESS, RESOLVED)),
        /** Outside the confirming step; the other conditions: {@link #mayRate}. */
        RATE(null, EnumSet.of(RAISER), EnumSet.of(CLOSED));

        private final ComplaintStatus next;
        private final Set<ActorSide> by;
        private final Set<ComplaintStatus> in;

        Action(ComplaintStatus next, Set<ActorSide> by, Set<ComplaintStatus> in) {
            this.next = next;
            this.by = by;
            this.in = in;
        }
    }

    private ComplaintStatusPolicy() {}

    public static boolean allowed(Action action, ComplaintStatus status, ActorSide side) {
        return action.by.contains(side) && action.in.contains(status);
    }

    /** The status after the action, or empty when it changes nothing. */
    public static Optional<ComplaintStatus> next(Action action) {
        return Optional.ofNullable(action.next);
    }

    /**
     * What the raiser sends back with a step of his (design 0.7, A-1): rises with every change of status and with nothing else, so it says no more than the status
     * and "reopened n times" say, and no step he must not see can move it. True only while every reopening starts a new round.
     */
    public static long statusVersion(ComplaintStatus status, int round) {
        int step = switch (status) {
            case OPEN -> 0;
            case IN_PROGRESS -> 1;
            case RESOLVED -> 2;
            case CLOSED -> 3;
        };
        return 2L * (round - 1) + step;
    }

    /** The raiser may still say "not solved". */
    public static boolean mayReopen(ComplaintStatus status, int raiserReopenings) {
        return allowed(Action.NOT_SOLVED, status, RAISER) && raiserReopenings < MAX_RAISER_REOPENINGS;
    }

    /** AC-12.1 to 12.3: once, not after a withdrawal, and not later than 30 times 24 hours after the closing. */
    public static boolean mayRate(ComplaintStatus status, ClosedHow closedHow, Instant closedAt, boolean rated, Instant now) {
        return allowed(Action.RATE, status, RAISER) && !rated && closedHow != ClosedHow.WITHDRAWN && !now.isAfter(closedAt.plus(RATE_WITHIN));
    }
}
