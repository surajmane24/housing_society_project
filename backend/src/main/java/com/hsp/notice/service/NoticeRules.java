package com.hsp.notice.service;

import com.hsp.common.error.FieldViolation;
import com.hsp.common.error.ValidationFailedException;
import com.hsp.common.text.TextRules;
import com.hsp.notice.entity.NoticeCategory;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Pure checks of what a manager types (F-008 design 3.3): {@link #clean} first, then {@link #validate}, which lists every field error at once
 * (AC-2.3). Lengths are characters after every kind of space at both ends is gone. The texts are plain text: HTML, Markdown and a leading
 * {@code =} are kept as typed (AC-2.4), because nothing ever interprets them. The apps have the same rules in
 * {@code packages/shared/validation/notices.ts}; {@code test-fixtures/notice-rules.json} proves it.
 */
public final class NoticeRules {

    public static final int TITLE_MIN = 3;
    public static final int TITLE_MAX = 120;
    public static final int TEXT_MIN = 3;
    public static final int TEXT_MAX = 5000;
    public static final int REASON_MIN = 5;
    public static final int REASON_MAX = 200;
    public static final int SEARCH_MIN = 2;
    public static final int SEARCH_MAX = 100;
    public static final int MAX_DAYS_AHEAD = 365;

    private NoticeRules() {}

    static NoticeContent clean(String title, String category, String text, LocalDate showUntil) {
        NoticeCategory known = null;
        for (NoticeCategory c : NoticeCategory.values()) {
            if (c.name().equals(category)) {
                known = c;
            }
        }
        boolean given = category != null && !category.isEmpty();
        return new NoticeContent(TextRules.strip(title), known, given && known == null, TextRules.strip(TextRules.lines(text)), showUntil);
    }

    /**
     * @param today    the day in Asia/Kolkata
     * @param checkDay the last day is new, was changed, or the notice is being published; an old day that nobody touched stays (R-9)
     */
    static List<FieldViolation> validate(NoticeContent c, LocalDate today, boolean checkDay) {
        List<FieldViolation> v = new ArrayList<>();
        checkText(v, "title", c.title(), TITLE_MIN, TITLE_MAX, false);
        if (c.unknownCategory()) {
            v.add(new FieldViolation("category", "validation.invalid"));
        } else if (c.category() == null) {
            v.add(new FieldViolation("category", "validation.required"));
        }
        checkText(v, "text", c.text(), TEXT_MIN, TEXT_MAX, true);
        LocalDate last = today.plusDays(MAX_DAYS_AHEAD);
        if (checkDay && c.showUntil() != null && (c.showUntil().isBefore(today) || c.showUntil().isAfter(last))) {
            v.add(new FieldViolation("showUntil", "validation.dateRange", Map.of("min", today.toString(), "max", last.toString())));
        }
        return v;
    }

    /**
     * The reason of a withdrawal, cleaned (AC-6.4).
     *
     * @throws ValidationFailedException on {@code reason}
     */
    static String requireReason(String raw) {
        String reason = TextRules.strip(raw);
        List<FieldViolation> v = new ArrayList<>();
        checkText(v, "reason", reason, REASON_MIN, REASON_MAX, false);
        require(v);
        return reason;
    }

    /**
     * The text of a search box, cleaned; null when there is nothing to search for (AC-7.2).
     *
     * @throws ValidationFailedException on {@code q}
     */
    static String requireSearch(String raw) {
        String q = TextRules.strip(raw);
        if (q == null || q.isEmpty()) {
            return null;
        }
        List<FieldViolation> v = new ArrayList<>();
        checkText(v, "q", q, SEARCH_MIN, SEARCH_MAX, false); // also NUL, which the database cannot take
        require(v);
        return q;
    }

    static void require(List<FieldViolation> violations) {
        if (!violations.isEmpty()) {
            throw new ValidationFailedException(violations.size() + " field(s) are invalid", violations);
        }
    }

    private static void checkText(List<FieldViolation> v, String field, String text, int min, int max, boolean lineBreaks) {
        if (text == null || text.isEmpty()) {
            v.add(new FieldViolation(field, "validation.required"));
        } else if (!TextRules.isSafe(text, lineBreaks)) {
            v.add(new FieldViolation(field, "validation.text"));
        } else if (TextRules.length(text) < min || TextRules.length(text) > max) {
            v.add(FieldViolation.size(field, min, max));
        }
    }
}
