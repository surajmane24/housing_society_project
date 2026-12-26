package com.hsp.complaint.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.hsp.complaint.entity.ComplaintCategory;
import com.hsp.complaint.service.ComplaintTargets.Rule;
import java.util.EnumMap;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** AC-13.14: the table of BR-11, line by line. */
class ComplaintTargetsTest {

    @Test
    void theTableOfTheRequirements() {
        Map<ComplaintCategory, Rule> found = new EnumMap<>(ComplaintCategory.class);
        for (ComplaintCategory c : ComplaintCategory.values()) {
            found.put(c, ComplaintTargets.rule(c));
        }
        assertThat(found).containsExactlyInAnyOrderEntriesOf(Map.ofEntries(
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
    }

    /** AC-13.9: from 7 days on. */
    @Test
    void onlyLongCategoriesRemindTheDayBefore() {
        for (ComplaintCategory c : ComplaintCategory.values()) {
            assertThat(ComplaintTargets.remindsDayBefore(c)).as(c.name()).isEqualTo(ComplaintTargets.rule(c).solveDays() >= 7);
        }
        assertThat(ComplaintTargets.remindsDayBefore(ComplaintCategory.CLEANING_GARBAGE)).isFalse();
        assertThat(ComplaintTargets.remindsDayBefore(ComplaintCategory.PARKING)).isTrue();
    }
}
