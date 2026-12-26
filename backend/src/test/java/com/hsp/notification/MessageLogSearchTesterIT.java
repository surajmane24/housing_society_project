package com.hsp.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.security.Role;
import com.hsp.common.testsupport.ResidentApiSupport;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** F-009, tests of the tester: the search by name of the message log (F-010 AC-13.1), whose shared query was written anew in slice 2 of F-009. */
class MessageLogSearchTesterIT extends ResidentApiSupport {

    private static final String LOG = "/api/v1/notifications";

    @Autowired NotificationTestSupport nts;

    /** The names of the people whose messages the search shows. */
    private Set<String> found(LoggedIn admin, String search, Object... filters) throws Exception {
        String[] query = new String[filters.length + 4];
        query[0] = "search";
        query[1] = search;
        query[2] = "size";
        query[3] = "100";
        for (int i = 0; i < filters.length; i++) {
            query[i + 4] = filters[i].toString();
        }
        List<String> names = read(fetch(admin, LOG, query).andExpect(status().isOk()), "$.items[*].recipientName");
        return new TreeSet<>(names);
    }

    private void raise(LoggedIn who) throws Exception {
        send(who, org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/api/v1/my-complaints").header("Idempotency-Key", UUID.randomUUID())
                .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                .content(body(Map.of("category", "LIFT", "about", "COMMON_AREA", "title", "Lift stops", "description", "It stops between two floors.")))).andExpect(status().isCreated());
    }

    @Test
    void everyWayToWriteAName() throws Exception {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        db.update("update person set name = 'Quentin Admin' where id = ?", admin.person().getId());
        for (String name : List.of("Asha Rao", "asha patil", "Ashank_Rao", "50% Rao", "Back\\slash Rao", "मीरा जोशी", "O'Brien Dsouza")) {
            person(admin, name, Role.COMMITTEE_MEMBER);
        }
        LoggedIn gone = person(admin, "Gone Raot", Role.COMMITTEE_MEMBER);
        LoggedIn elsewhere = login.active(Set.of(Role.SOCIETY_ADMIN));
        person(elsewhere, "Asha Rao", Role.COMMITTEE_MEMBER);
        for (LoggedIn society : List.of(admin, elsewhere)) {
            raise(owner(society, "Ramesh Raiser"));
            nts.process(society.society().getId());
        }
        db.update("update society_member set status = 'DEACTIVATED' where id = ?", gone.member().getId());

        assertThat(found(admin, "asha")).containsExactlyInAnyOrder("Asha Rao", "asha patil", "Ashank_Rao");
        assertThat(found(admin, "ASHA R")).containsExactly("Asha Rao");
        assertThat(found(admin, "rao")).as("also who is deactivated now").containsExactlyInAnyOrder("Asha Rao", "Ashank_Rao", "50% Rao", "Back\\slash Rao", "Gone Raot");
        assertThat(found(admin, "_")).containsExactly("Ashank_Rao");
        assertThat(found(admin, "%")).containsExactly("50% Rao");
        assertThat(found(admin, "\\")).containsExactly("Back\\slash Rao");
        assertThat(found(admin, "मीरा")).containsExactly("मीरा जोशी");
        assertThat(found(admin, "o'b")).containsExactly("O'Brien Dsouza");
        assertThat(found(admin, "Ramesh")).as("the raiser got no message").isEmpty();
        assertThat(found(admin, "nobody of this name")).isEmpty();
        // together with the other filters
        assertThat(found(admin, "asha", "category", "COMPLAINTS", "type", "COMPLAINT_RAISED")).hasSize(3);
        assertThat(found(admin, "asha", "category", "COMPLAINTS", "type", "COMPLAINT_ASSIGNED")).isEmpty();
        // exactly one line per message, and only of the own society
        int lines = read(fetch(admin, LOG, "search", "Asha Rao"), "$.totalItems");
        assertThat(lines).isEqualTo(1);
        int there = read(fetch(elsewhere, LOG, "search", "Asha Rao"), "$.totalItems");
        assertThat(there).isEqualTo(1);
    }
}
