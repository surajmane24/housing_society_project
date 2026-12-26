package com.hsp.complaint.service;

import com.hsp.complaint.entity.ComplaintCategory;
import java.util.EnumMap;
import java.util.Map;

/**
 * How fast a complaint of a category should be answered and solved (BR-11). <b>The only place with these numbers</b> (C-8): when a society can set its own
 * times later, only the inside of this class changes.
 */
public final class ComplaintTargets {

    /**
     * @param answerHours hours of the helpdesk (08:00 to 20:00 in India) until the first answer
     * @param solveDays   days after the day of raising or reopening
     */
    public record Rule(int answerHours, int solveDays) {}

    /** From this many days on, the handlers are reminded the day before too (AC-13.9). */
    private static final int LONG_CATEGORY_DAYS = 7;

    private static final Map<ComplaintCategory, Rule> RULES = new EnumMap<>(Map.ofEntries(
            Map.entry(ComplaintCategory.WATER_PLUMBING, new Rule(4, 2)),
            Map.entry(ComplaintCategory.ELECTRICITY, new Rule(4, 2)),
            Map.entry(ComplaintCategory.LIFT, new Rule(4, 2)),
            Map.entry(ComplaintCategory.SECURITY_SAFETY, new Rule(4, 2)),
            Map.entry(ComplaintCategory.CLEANING_GARBAGE, new Rule(12, 3)),
            Map.entry(ComplaintCategory.PARKING, new Rule(12, 7)),
            Map.entry(ComplaintCategory.COMMON_AMENITIES, new Rule(12, 7)),
            Map.entry(ComplaintCategory.NOISE_NUISANCE, new Rule(12, 7)),
            Map.entry(ComplaintCategory.PEST_CONTROL, new Rule(12, 7)),
            Map.entry(ComplaintCategory.BUILDING_REPAIRS, new Rule(12, 15)),
            Map.entry(ComplaintCategory.OTHER, new Rule(12, 7))));

    private ComplaintTargets() {}

    public static Rule rule(ComplaintCategory category) {
        return RULES.get(category);
    }

    public static boolean remindsDayBefore(ComplaintCategory category) {
        return rule(category).solveDays() >= LONG_CATEGORY_DAYS;
    }
}
