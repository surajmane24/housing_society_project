package com.hsp.notice;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.security.Role;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** F-008 US-11 on the server (N15, N16, "Read by" of N3): the committee sees who has read a notice, nobody else sees anything about others. */
class NoticeReadReceiptIT extends NoticeApiSupport {

    private String reads(String id) {
        return API + "/" + id + "/reads";
    }

    private void summary(LoggedIn who, String id, int read, int readers, int before, int flatsRead, int flats) throws Exception {
        Map<String, Object> s = read(fetch(who, reads(id) + "/summary").andExpect(status().isOk()), "$");
        assertThat(s).isEqualTo(Map.of("read", read, "readers", readers, "readBeforeUpdate", before, "flatsRead", flatsRead, "flats", flats));
    }

    private List<String> names(LoggedIn who, String id, String... query) throws Exception {
        return read(fetch(who, reads(id), query).andExpect(status().isOk()), "$.items[*].name");
    }

    private Map<String, Object> row(LoggedIn who, String id, String name) throws Exception {
        List<Map<String, Object>> rows = read(fetch(who, reads(id), "q", name).andExpect(status().isOk()), "$.items");
        assertThat(rows).as(name).hasSize(1);
        return rows.getFirst();
    }

    private String label(UUID flat) {
        return db.queryForObject("select w.code || '-' || f.number from flat f join wing w on w.id = f.wing_id where f.id = ?", String.class, flat);
    }

    /** The order of AC-B043.1, written out here: 2 before 10, so every run of digits is filled up to the same length. The wings of this test have codes by chance. */
    private static String natural(String label) {
        return java.util.regex.Pattern.compile("[0-9]+").matcher(label.toLowerCase(java.util.Locale.ROOT)).replaceAll(m -> "0".repeat(30 - m.group().length()) + m.group());
    }

    private LoggedIn linked(LoggedIn of, String name, Role role, String relation, UUID flat) {
        LoggedIn p = person(of, name, role);
        link(p, flat, relation, null);
        return p;
    }

    /** AC-11.1, 11.2, 11.4: people and flats; one row for a person with two flats; "—" (no flat) for a committee person; filters, search, pages. */
    @Test
    void peopleAndFlats() throws Exception {
        LoggedIn a = person(manager(), "Zubin Manager", Role.COMMITTEE_MEMBER);
        UUID first = flat(a);
        UUID second = flat(a);
        UUID third = flat(a);
        LoggedIn two = linked(a, "asha rao", Role.OWNER, "OWNER", first);
        link(two, second, "OWNER", null);
        LoggedIn family = linked(a, "Binu Rao", Role.FAMILY_MEMBER, "FAMILY", first);
        LoggedIn tenant = linked(a, "Chitra Nair", Role.TENANT, "TENANT", third);
        LoggedIn both = person(a, "Dev Shah", Role.TREASURER, Role.OWNER);
        link(both, third, "OWNER", null);
        String id = published(a);
        // the readers: the made-up first manager of the society, Zubin, and the four with flats
        summary(a, id, 0, 6, 0, 0, 3);
        Instant now = clock.instant().truncatedTo(ChronoUnit.MICROS);
        open(two, id).andExpect(status().isOk());
        open(two, id).andExpect(status().isOk());
        summary(a, id, 1, 6, 0, 2, 3);
        open(family, id).andExpect(status().isOk());
        summary(a, id, 2, 6, 0, 2, 3);
        open(a, id).andExpect(status().isOk());
        summary(a, id, 3, 6, 0, 2, 3);
        open(tenant, id).andExpect(status().isOk());
        summary(a, id, 4, 6, 0, 3, 3);

        assertThat(names(a, id)).hasSize(6).startsWith("asha rao", "Binu Rao", "Chitra Nair", "Dev Shah").endsWith("Zubin Manager");
        assertThat(names(a, id, "show", "READ")).containsExactly("asha rao", "Binu Rao", "Chitra Nair", "Zubin Manager");
        assertThat(names(a, id, "show", "NOT_READ")).hasSize(2).contains("Dev Shah");
        assertThat(names(a, id, "show", "READ_BEFORE_UPDATE")).isEmpty();
        assertThat(names(a, id, "q", "RAO")).containsExactly("asha rao", "Binu Rao");
        assertThat(names(a, id, "q", label(third).toLowerCase())).containsExactly("Chitra Nair", "Dev Shah");
        assertThat(names(a, id, "q", label(third), "show", "READ")).containsExactly("Chitra Nair");
        assertThat(names(a, id, "q", "%%")).isEmpty();
        fetch(a, reads(id), "size", "2", "page", "1").andExpect(jsonPath("$.totalItems").value(6)).andExpect(jsonPath("$.page").value(1)).andExpect(jsonPath("$.size").value(2))
                .andExpect(jsonPath("$.items[*].name", org.hamcrest.Matchers.contains("Chitra Nair", "Dev Shah")));
        fetch(a, reads(id), "page", "9").andExpect(jsonPath("$.items").isEmpty()).andExpect(jsonPath("$.totalItems").value(6));

        Map<String, Object> asha = row(a, id, "asha");
        assertThat(asha.keySet()).as("no mobile number, no e-mail").containsExactlyInAnyOrder("memberId", "name", "flats", "relations", "readAt", "beforeLastUpdate");
        assertThat(asha).containsEntry("flats", java.util.stream.Stream.of(label(first), label(second)).sorted(java.util.Comparator.comparing(NoticeReadReceiptIT::natural)).toList()).containsEntry("relations", List.of("OWNER"))
                .containsEntry("beforeLastUpdate", false);
        assertThat(Instant.parse((String) asha.get("readAt"))).isBetween(now.minusSeconds(1), now.plusSeconds(60));
        assertThat(row(a, id, "Binu")).containsEntry("relations", List.of("FAMILY_MEMBER"));
        assertThat(row(a, id, "Chitra")).containsEntry("relations", List.of("TENANT"));
        assertThat(row(a, id, "Dev")).containsEntry("relations", List.of("OWNER", "COMMITTEE")).containsEntry("readAt", null);
        assertThat(row(a, id, "Zubin")).containsEntry("relations", List.of("COMMITTEE")).containsEntry("flats", List.of());
    }

    /** AC-11.3: a change of the content, not a pin or a new last day, makes "before the last update"; the first time is kept. */
    @Test
    void beforeTheLastUpdate() throws Exception {
        LoggedIn a = manager();
        LoggedIn o = owner(a, "Asha Rao");
        LoggedIn late = owner(a, "Binu Rao");
        String id = published(a);
        open(o, id).andExpect(status().isOk());
        Object first = row(a, id, "Asha").get("readAt");
        clock.advance(Duration.ofMinutes(1));
        pin(a, id, 0).andExpect(status().isOk());
        change(a, id, 1, "showUntil", today().plusDays(5).toString(), "category", "MEETINGS").andExpect(status().isOk());
        summary(a, id, 1, 3, 0, 1, 2);
        change(a, id, 2, "text", "Another time", "showUntil", today().plusDays(5).toString()).andExpect(status().isOk());
        clock.advance(Duration.ofMinutes(1));
        open(late, id).andExpect(status().isOk());
        summary(a, id, 2, 3, 1, 2, 2);
        assertThat(row(a, id, "Asha")).containsEntry("readAt", first).containsEntry("beforeLastUpdate", true);
        assertThat(names(a, id, "show", "READ_BEFORE_UPDATE")).containsExactly("Asha Rao");
        assertThat(names(a, id, "show", "READ")).containsExactly("Asha Rao", "Binu Rao");
        open(o, id).andExpect(status().isOk());
        summary(a, id, 2, 3, 0, 2, 2);
        assertThat(row(a, id, "Asha")).containsEntry("readAt", first).containsEntry("beforeLastUpdate", false);
    }

    /** AC-11.5, 11.7: the readers of now; after the end of a notice the receipts stay as they are. */
    @Test
    void peopleWhoComeAndGoAndTheEndOfTheNotice() throws Exception {
        LoggedIn a = manager();
        LoggedIn left = person(a, "Left Person", Role.OWNER);
        UUID sold = flat(a);
        link(left, sold, "OWNER", null);
        LoggedIn gone = owner(a, "Gone Person");
        LoggedIn stays = owner(a, "Stays Person");
        String id = published(a);
        for (LoggedIn who : List.of(left, gone, stays)) {
            open(who, id).andExpect(status().isOk());
        }
        summary(a, id, 3, 4, 0, 3, 3);
        moveOut(left, sold);
        db.update("update society_member set status = 'DEACTIVATED' where id = ?", gone.member().getId());
        owner(a, "New Person");
        summary(a, id, 1, 3, 0, 1, 2);
        assertThat(names(a, id)).contains("Stays Person", "New Person").doesNotContain("Left Person", "Gone Person").hasSize(3);
        assertThat(row(a, id, "New Person")).containsEntry("readAt", null);
        assertThat(receipts(id)).as("nothing is deleted").hasSize(3);
        withdraw(a, id, 0, "Wrong date").andExpect(status().isOk());
        open(a, id).andExpect(status().isOk());
        summary(a, id, 1, 3, 0, 1, 2);

        String expired = published(a, "showUntil", today().toString());
        open(stays, expired).andExpect(status().isOk());
        clock.advance(Duration.ofDays(1));
        LoggedIn next = again(a);
        open(next, expired).andExpect(status().isOk());
        summary(next, expired, 1, 3, 0, 1, 2);

        String draft = draft(next);
        refused(fetch(next, reads(draft) + "/summary"), 409, "NOTICE_NOT_PUBLISHED");
        refused(fetch(next, reads(draft)), 409, "NOTICE_NOT_PUBLISHED");
        fetch(next, reads(UUID.randomUUID().toString()) + "/summary").andExpect(status().isNotFound());
        fetch(next, reads(UUID.randomUUID().toString())).andExpect(status().isNotFound());
        LoggedIn other = manager();
        fetch(other, reads(id) + "/summary").andExpect(status().isNotFound());
        fetch(other, reads(id)).andExpect(status().isNotFound());
    }

    /** AC-7.1: the column of the list; nothing for a draft. */
    @Test
    void theColumnInTheListOfAllNotices() throws Exception {
        LoggedIn a = manager();
        LoggedIn o = owner(a, "Asha Rao");
        LoggedIn gone = owner(a, "Gone Person");
        String one = published(a, "title", "One");
        published(a, "title", "Nobody yet");
        draft(a, "title", "Draft");
        open(o, one).andExpect(status().isOk());
        open(gone, one).andExpect(status().isOk());
        db.update("update society_member set status = 'DEACTIVATED' where id = ?", gone.member().getId());
        List<Map<String, Object>> items = read(fetch(a, ALL).andExpect(status().isOk()), "$.items");
        assertThat(items).filteredOn(i -> i.get("title").equals("One")).singleElement().satisfies(i -> assertThat(i).containsEntry("read", Map.of("read", 1, "readers", 2)));
        assertThat(items).filteredOn(i -> i.get("title").equals("Nobody yet")).singleElement().satisfies(i -> assertThat(i).containsEntry("read", Map.of("read", 0, "readers", 2)));
        assertThat(items).filteredOn(i -> i.get("title").equals("Draft")).singleElement().satisfies(i -> assertThat(i).containsEntry("read", null));
        fetch(a, ALL, "status", "DRAFT").andExpect(status().isOk());
    }

    /** AC-11.6: no count, no name and no list for the Treasurer and the residents, in any answer they can get. */
    @Test
    void nothingAboutOthersForAnybodyElse() throws Exception {
        LoggedIn a = manager();
        String id = published(a);
        LoggedIn reader = owner(a, "Quentin Zorander");
        open(reader, id).andExpect(status().isOk());
        List<LoggedIn> others = new ArrayList<>(List.of(person(a, "Tara Rao", Role.TREASURER), owner(a, "Om Rao"), linked(a, "Ten Rao", Role.TENANT, "TENANT", flat(a)),
                linked(a, "Fay Rao", Role.FAMILY_MEMBER, "FAMILY", flat(a))));
        others.add(person(a, "Both Rao", Role.TREASURER, Role.OWNER));
        for (LoggedIn who : others) {
            fetch(who, reads(id) + "/summary").andExpect(status().isForbidden());
            fetch(who, reads(id)).andExpect(status().isForbidden());
            fetch(who, ALL).andExpect(status().isForbidden());
            fetch(who, API + "/audience").andExpect(status().isForbidden());
            for (String path : List.of(API, API + "/" + id, "/api/v1/me/inbox-items", "/api/v1/me/inbox-items/unread-count")) {
                String answer = fetch(who, path).andExpect(status().isOk()).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
                assertThat(answer).as(path).doesNotContain("Zorander", "readers", "readAt\":", "flatsRead", "readBeforeUpdate", reader.member().getId().toString());
            }
        }
        fetch(null, reads(id)).andExpect(status().isUnauthorized());
        fetch(null, reads(id) + "/summary").andExpect(status().isUnauthorized());
    }

    @Test
    void wrongParameters() throws Exception {
        LoggedIn a = manager();
        String id = published(a);
        invalid(fetch(a, reads(id), "q", "a"), "q");
        invalid(fetch(a, reads(id), "q", "x".repeat(101)), "q");
        invalid(fetch(a, reads(id), "q", "a\u0000b"), "q");
        fetch(a, reads(id), "show", "SOME").andExpect(status().isBadRequest());
        fetch(a, reads(id), "size", "101").andExpect(status().isBadRequest());
        fetch(a, reads(id), "sort", "name,asc").andExpect(status().isBadRequest());
    }
}
