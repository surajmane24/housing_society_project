package com.hsp.complaint.service;

import com.hsp.common.error.FieldViolation;
import com.hsp.common.error.ValidationFailedException;
import com.hsp.common.text.ReasonRules;
import com.hsp.common.text.TextRules;
import com.hsp.complaint.entity.ComplaintAbout;
import com.hsp.complaint.entity.ComplaintCategory;
import com.hsp.complaint.entity.EntryKind;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Pure checks of what people type about a complaint (F-009 design 3.3): cleaned first (every kind of space at both ends is gone, line breaks are U+000A), then
 * checked, all field errors at once. Lengths are characters as a person sees them. The texts are plain text: HTML, Markdown and a leading {@code =} are kept as
 * typed (AC-2.5), because nothing ever interprets them.
 */
public final class ComplaintRules {

    /** Every free text of a complaint with its length (BR-7, BR-9); {@code min} 0: it may be left out. */
    public enum Text {
        TITLE(3, 120, false),
        DESCRIPTION(10, 2000, true),
        PLACE(0, 80, false),
        COMMENT(1, 1000, true),
        RESOLUTION_NOTE(5, 1000, true),
        NOT_SOLVED_REASON(5, 500, false),
        HANDLER_REOPEN_REASON(ReasonRules.MIN, ReasonRules.MAX, false),
        WITHDRAW_REASON(0, 200, false),
        REMOVAL_REASON(ReasonRules.MIN, ReasonRules.MAX, false),
        WORK_GIVEN_TO(0, 80, false),
        RATING_TEXT(0, 500, true),
        SEARCH(2, 100, false);

        private final int min;
        private final int max;
        private final boolean lineBreaks;
        /** A reason is cleaned by the rule of every reason (B-055): also invisible characters at its ends are gone. */
        private final boolean reason = name().endsWith("_REASON");

        Text(int min, int max, boolean lineBreaks) {
            this.min = min;
            this.max = max;
            this.lineBreaks = lineBreaks;
        }
    }

    /**
     * The steps of a handler that send a message (B-076): {@link ComplaintNotifications} sends for these and no others, and at most
     * {@link #MAX_NOTIFYING_PER_HOUR} of them are possible on a complaint in an hour.
     */
    static final Set<EntryKind> NOTIFYING_HANDLER_KINDS = Set.of(EntryKind.ASSIGNED, EntryKind.STARTED, EntryKind.RESOLVED, EntryKind.REOPENED_BY_HANDLER, EntryKind.COMMENT);

    /** D-4: of all handlers together (D-23). */
    static final int MAX_NOTIFYING_PER_HOUR = 10;

    private static final String FLAT = "validation.complaint.flat";

    private ComplaintRules() {}

    static ComplaintContent clean(String category, String about, UUID flatId, String place, String title, String description) {
        ComplaintCategory knownCategory = oneOf(ComplaintCategory.values(), category);
        ComplaintAbout knownAbout = oneOf(ComplaintAbout.values(), about);
        return new ComplaintContent(knownCategory, given(category) && knownCategory == null, knownAbout, given(about) && knownAbout == null, flatId, clean(place), clean(title),
                clean(description));
    }

    /** Whether the flat is one of the person's own is asked later, behind the lock of the person. */
    static List<FieldViolation> validate(ComplaintContent c) {
        List<FieldViolation> v = new ArrayList<>();
        checkChoice(v, "category", c.category(), c.unknownCategory());
        checkChoice(v, "about", c.about(), c.unknownAbout());
        if (c.about() == ComplaintAbout.FLAT && c.flatId() == null || c.about() == ComplaintAbout.COMMON_AREA && c.flatId() != null) {
            v.add(new FieldViolation("flatId", FLAT));
        }
        if (c.about() == ComplaintAbout.FLAT && c.place() != null) {
            v.add(new FieldViolation("place", "validation.invalid"));
        } else {
            checkClean(v, Text.PLACE, "place", c.place());
        }
        checkClean(v, Text.TITLE, "title", c.title());
        checkClean(v, Text.DESCRIPTION, "description", c.description());
        return v;
    }

    /** The one answer for every flat the person has no current link to, whatever the reason (AC-2.7). */
    static ValidationFailedException notYourFlat() {
        return refused("flatId", FLAT);
    }

    /**
     * One text on its own, cleaned; null when it was left out and may be.
     *
     * @throws ValidationFailedException on {@code field}
     */
    static String require(Text rule, String field, String raw) {
        List<FieldViolation> v = new ArrayList<>();
        String text = check(v, rule, field, raw);
        require(v);
        return text;
    }

    /** The text of a step of a handler, cleaned, checked together with the version he sent. */
    static String require(Long stateVersion, Text rule, String field, String raw) {
        List<FieldViolation> v = new ArrayList<>();
        checkStateVersion(v, stateVersion);
        String text = check(v, rule, field, raw);
        require(v);
        return text;
    }

    /** The text of a step of the raiser, cleaned, checked together with the version he sent. */
    static String requireForRaiser(Long statusVersion, Text rule, String field, String raw) {
        List<FieldViolation> v = new ArrayList<>();
        checkStatusVersion(v, statusVersion);
        String text = check(v, rule, field, raw);
        require(v);
        return text;
    }

    static void checkStatusVersion(List<FieldViolation> v, Long statusVersion) {
        if (statusVersion == null) {
            v.add(new FieldViolation("statusVersion", "validation.required"));
        } else if (statusVersion < 0) {
            v.add(new FieldViolation("statusVersion", "validation.min", Map.of("value", 0)));
        }
    }

    /** The cleaned rating of the raiser. */
    record Rating(int stars, String text) {

        /** No text of a person may end up in a log (design 5.6). */
        @Override
        public String toString() {
            return "Rating";
        }
    }

    /** @param prefix of the field names in the errors; do not use the answer before {@link #require(List)} */
    static Rating rating(List<FieldViolation> v, String prefix, BigDecimal stars, String rawText) {
        int whole = 0;
        if (stars == null) {
            v.add(new FieldViolation(prefix + "stars", "validation.required"));
        } else if (stars.compareTo(BigDecimal.ONE) < 0 || stars.compareTo(BigDecimal.valueOf(5)) > 0) {
            v.add(new FieldViolation(prefix + "stars", "validation.range", Map.of("min", 1, "max", 5)));
        } else if (stars.stripTrailingZeros().scale() > 0) {
            v.add(new FieldViolation(prefix + "stars", "validation.invalid"));
        } else {
            whole = stars.intValue();
        }
        return new Rating(whole, check(v, Text.RATING_TEXT, prefix + "text", rawText));
    }

    static void requireStateVersion(Long stateVersion) {
        List<FieldViolation> v = new ArrayList<>();
        checkStateVersion(v, stateVersion);
        require(v);
    }

    static void checkStateVersion(List<FieldViolation> v, Long stateVersion) {
        if (stateVersion == null) {
            v.add(new FieldViolation("stateVersion", "validation.required"));
        }
    }

    /** One of the 11, or an error at {@code category}. */
    static ComplaintCategory category(List<FieldViolation> v, String raw) {
        return choice(v, "category", ComplaintCategory.values(), raw);
    }

    /** One of these, or null when it was left out: the caller knows what that means. */
    static String kind(List<FieldViolation> v, String raw, String... allowed) {
        if (raw != null && !List.of(allowed).contains(raw)) {
            v.add(new FieldViolation("kind", "validation.invalid"));
        }
        return raw;
    }

    /** The cleaned text; its errors are in {@code v}. */
    static String check(List<FieldViolation> v, Text rule, String field, String raw) {
        String text = rule.reason ? emptyIsNull(ReasonRules.clean(raw)) : clean(raw);
        checkClean(v, rule, field, text);
        return text;
    }

    /** Never null. How many, and empty elements, are checked with the form; whether they are his photos, when they are attached (AC-3.10). */
    static List<UUID> photoIds(List<FieldViolation> v, List<UUID> ids) {
        if (ids == null) {
            return List.of();
        }
        if (Set.copyOf(ids).size() != ids.size()) {
            v.add(new FieldViolation("photoIds", "validation.duplicate"));
        }
        return ids;
    }

    /** The same for a text that may be left out here: null when it was. */
    static String checkIfGiven(List<FieldViolation> v, Text rule, String field, String raw) {
        return emptyIsNull(ReasonRules.clean(raw)) == null ? null : check(v, rule, field, raw);
    }

    /** One of the values by its name, or an error at {@code field}. */
    static <E extends Enum<E>> E choice(List<FieldViolation> v, String field, E[] values, String raw) {
        E known = oneOf(values, raw);
        checkChoice(v, field, known, given(raw));
        return known;
    }

    static ValidationFailedException refused(String field, String messageKey) {
        return new ValidationFailedException("1 field(s) are invalid", List.of(new FieldViolation(field, messageKey)));
    }

    static void require(List<FieldViolation> violations) {
        if (!violations.isEmpty()) {
            throw new ValidationFailedException(violations.size() + " field(s) are invalid", violations);
        }
    }

    private static void checkClean(List<FieldViolation> v, Text rule, String field, String text) {
        if (text == null) {
            if (rule.min > 0 && rule != Text.SEARCH) { // an empty search box is no search
                v.add(new FieldViolation(field, "validation.required"));
            }
        } else if (!TextRules.isSafe(text, rule.lineBreaks)) {
            v.add(new FieldViolation(field, "validation.text"));
        } else if (TextRules.length(text) < rule.min || TextRules.length(text) > rule.max) {
            v.add(FieldViolation.size(field, rule.min, rule.max));
        }
    }

    private static void checkChoice(List<FieldViolation> v, String field, Object known, boolean unknown) {
        if (known == null) {
            v.add(new FieldViolation(field, unknown ? "validation.invalid" : "validation.required"));
        }
    }

    /** Null when nothing is left. */
    private static String clean(String raw) {
        return emptyIsNull(TextRules.strip(TextRules.lines(raw)));
    }

    private static String emptyIsNull(String text) {
        return text == null || text.isEmpty() ? null : text;
    }

    private static boolean given(String choice) {
        return choice != null && !choice.isEmpty();
    }

    private static <E extends Enum<E>> E oneOf(E[] values, String name) {
        for (E value : values) {
            if (value.name().equals(name)) {
                return value;
            }
        }
        return null;
    }
}
