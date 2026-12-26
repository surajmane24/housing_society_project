package com.hsp.complaint;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.security.Role;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

/**
 * F-009 AC-14.7, in three languages: every free text of a complaint is a word that exists nowhere else, and none of them, no name, no flat and no place is in any
 * row of the notification service, in any push or in the log. The marked words cannot turn up by chance in an id, a hash or a time.
 */
@ExtendWith(OutputCaptureExtension.class)
class ComplaintMessageContentIT extends ComplaintMessageSupport {

    private static final String[] MARKED = {"Titleqq", "Descriptionqq", "Placeqq", "Workerqq", "Commentqq", "Replyqq", "Noteqq", "Solutionqq", "Reasonqq", "Ratingqq", "Zorander", "Zenobia", "Zacharias"};

    private void speaks(LoggedIn who, String language) {
        db.update("update person set language = ? where id = ?", language, who.person().getId());
    }

    @Test
    void numberCategoryAndEventOnly(CapturedOutput output) throws Exception {
        LoggedIn a = withPhone(person(handler(), "Zenobia Handler", Role.SOCIETY_ADMIN));
        List<LoggedIn> people = new ArrayList<>(List.of(a));
        for (String language : List.of("en", "hi", "mr")) {
            LoggedIn h = committee(a, "Zacharias " + language);
            speaks(h, language);
            people.add(h);
        }
        for (String language : List.of("en", "hi", "mr")) {
            LoggedIn raiser = withPhone(person(a, "Quentin Zorander", Role.OWNER));
            speaks(raiser, language);
            people.add(raiser);
            UUID flat = flat(a);
            link(raiser, flat, "OWNER", null);
            String ofFlat = read(raise(raiser, form(flat, "title", "Titleqq", "description", "Descriptionqq of it")).andExpect(status().isCreated()), "$.id");
            String id = read(raise(raiser, form(null, "title", "Titleqq", "description", "Descriptionqq of it", "place", "Placeqq")).andExpect(status().isCreated()), "$.id");
            for (String c : List.of(id, ofFlat)) {
                done(a, c, "assignee", "memberId", people.get(1).member().getId());
                done(a, c, "work-given-to", "text", "Workerqq");
                done(a, c, "start");
                note(a, c, "Noteqq");
                reply(a, c, "Replyqq");
                comment(raiser, c, "Commentqq");
                done(a, c, "resolve", "note", "Solutionqq");
                answered(raiser, c, "not-solved", "reason", "Reasonqq of him");
                done(a, c, "resolve", "note", "Solutionqq");
                done(a, c, "reopen", "reason", "Reasonqq of us");
            }
            answered(raiser, ofFlat, "withdraw", "reason", "Reasonqq again");
            done(a, id, "resolve", "note", "Solutionqq");
            answered(raiser, id, "confirm", "rating", Map.of("stars", 1, "text", "Ratingqq"));
        }
        process(a);
        UUID society = a.society().getId();
        List<String> labels = db.queryForList("select w.code || '-' || f.number from flat f join wing w on w.id = f.wing_id where f.society_id = ?", String.class, society);
        List<String> codes = db.queryForList("select code from wing where society_id = ?", String.class, society);
        assertThat(labels).hasSize(3);
        StringBuilder all = new StringBuilder();
        for (String table : List.of("notification_request", "notification", "inbox_item", "delivery", "delivery_attempt")) {
            List<String> rows = db.queryForList("select row_to_json(t)::text from " + table + " t where society_id = ?", String.class, society);
            assertThat(rows).as(table).isNotEmpty();
            rows.forEach(r -> all.append(r).append('\n'));
        }
        people.forEach(p -> pushes(p).forEach(push -> all.append(push).append('\n')));
        assertThat(all.toString()).as("each kind of message was made, in three languages").contains("New complaint", "नई शिकायत", "नवीन तक्रार", "marked as solved", "हल हो गई", "सोडवली", "New comment", "withdrawn")
                .doesNotContain(MARKED).doesNotContain(labels.toArray(String[]::new)).doesNotContain(codes.toArray(String[]::new));
        assertThat(output.getAll()).as("the log was watched").isNotBlank().doesNotContain(MARKED);
        for (LoggedIn p : people) {
            assertThat(pushes(p)).as("a push for everybody").isNotEmpty();
        }
    }
}
