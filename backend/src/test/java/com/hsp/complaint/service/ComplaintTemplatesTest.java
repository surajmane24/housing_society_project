package com.hsp.complaint.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.hsp.complaint.entity.ComplaintCategory;
import com.hsp.complaint.entity.EntryKind;
import com.hsp.complaint.entity.ReminderKind;
import com.hsp.notification.api.NotificationTypeDefinition;
import com.hsp.notification.api.Value;
import com.hsp.notification.service.NotificationCatalogue;
import com.hsp.notification.template.TemplateCatalogue;
import com.hsp.notification.template.TemplateRenderer;
import com.hsp.notification.template.TemplateRenderer.Rendered;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/** F-009 AC-14.11: six types, three languages, inbox and push, with every category and every event: no raw key, no open Placeholder, nothing cut off, no text left in English. */
class ComplaintTemplatesTest {

    private static final ComplaintNotificationTypes TYPES = new ComplaintNotificationTypes();
    private static final List<NotificationTypeDefinition> ALL = List.of(TYPES.complaintRaisedType(), TYPES.complaintAssignedType(), TYPES.complaintStatusChangedType(), TYPES.complaintCommentAddedType(),
            TYPES.complaintSlaDueType(), TYPES.complaintOverdueSummaryType());
    private static final List<String> EVENTS = Stream.of(EntryKind.STARTED, EntryKind.RESOLVED, EntryKind.REOPENED_BY_HANDLER, EntryKind.AUTO_CLOSED, EntryKind.REOPENED_BY_RAISER, EntryKind.WITHDRAWN)
            .map(k -> "complaintEvent." + k).toList();
    private static final List<String> REMINDERS = Stream.of(ReminderKind.values()).map(k -> "complaintReminder." + k).toList();

    private final TemplateRenderer renderer = new TemplateRenderer(new TemplateCatalogue(new NotificationCatalogue(ALL, List.of(TYPES.complaintsCategory())), List.of("notifications"), List.of("en", "hi", "mr"), List.of()));

    private static Map<String, Value> values(String what, String category, Value lastDay) {
        return new HashMap<>(Map.of("number", Value.text("C-123456"), "category", Value.label("complaintCategory." + category), "what", Value.label(what), "lastDay", lastDay, "count", Value.text("3")));
    }

    private static List<String> parts(Rendered r) {
        return List.of(r.inAppTitle(), r.inAppBody(), r.pushTitle(), r.pushBody());
    }

    @Test
    void everyTextInThreeLanguages() {
        for (NotificationTypeDefinition type : ALL) {
            List<String> whats = switch (type.code()) {
                case "COMPLAINT_STATUS_CHANGED" -> EVENTS;
                case "COMPLAINT_SLA_DUE" -> REMINDERS;
                default -> List.of(EVENTS.getFirst());
            };
            for (String what : whats) {
                for (ComplaintCategory category : ComplaintCategory.values()) {
                    for (Value lastDay : List.of(Value.omit(), Value.date(LocalDate.of(2027, 1, 2)))) {
                        Set<List<String>> languages = new HashSet<>();
                        for (String language : List.of("en", "hi", "mr")) {
                            Rendered r = renderer.render(type, language, values(what, category.name(), lastDay));
                            assertThat(r.emailBody()).as("no e-mail").isNull();
                            assertThat(parts(r)).as("%s %s %s %s", type.code(), language, what, category)
                                    .allSatisfy(t -> assertThat(t).isNotBlank().doesNotContain("{", "}", "complaintEvent", "complaintReminder", "complaintCategory", "complaint.line", "…", "..."));
                            assertThat(r.cleanedPlaceholders()).isEmpty();
                            languages.add(parts(r));
                        }
                        assertThat(languages).as("%s %s: three different texts", type.code(), what).hasSize(3);
                    }
                }
            }
        }
    }

    /** The words of the requirements (AC-14.2 to AC-14.5, AC-13.11, section 7). */
    @Test
    void theEnglishTexts() {
        Map<String, Value> v = values("complaintReminder.PAST_TARGET", "LIFT", Value.date(LocalDate.of(2027, 1, 2)));
        List<String> titles = new ArrayList<>();
        ALL.forEach(t -> titles.add(renderer.render(t, "en", v).inAppTitle()));
        assertThat(titles).containsExactly("New complaint C-123456: Lift", "Complaint C-123456 was assigned to you", "Complaint C-123456: past its target date", "New comment on complaint C-123456",
                "Complaint C-123456 (Lift): past its target date", "3 complaints are past their target date");
        // B-072 (AC-B072.1 to .3): one complaint has a text of its own
        for (var one : Map.of("en", "1 complaint is past its target date", "hi", "1 शिकायत की लक्ष्य तिथि बीत चुकी है", "mr", "1 तक्रारीची लक्ष्य तारीख उलटून गेली आहे").entrySet()) {
            Rendered r = renderer.render(ALL.get(5), one.getKey(), Map.of("count", Value.text("1")));
            assertThat(List.of(r.inAppTitle(), r.pushTitle())).containsOnly(one.getValue());
        }
        for (String count : List.of("0", "2", "11", "21", "100")) {
            assertThat(renderer.render(ALL.get(5), "en", Map.of("count", Value.text(count))).inAppTitle()).isEqualTo(count + " complaints are past their target date");
        }
        assertThat(renderer.render(ALL.get(2), "en", v).pushBody()).isEqualTo("Please confirm by 02-Jan-2027. Open the complaint to read it.");
    }
}
