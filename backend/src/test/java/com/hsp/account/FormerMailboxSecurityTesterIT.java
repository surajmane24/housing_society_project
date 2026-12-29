package com.hsp.account;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.security.Role;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.flat.FlatApi;
import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Security tester, B-113: a message to a former mailbox that waits for its day goes out, whatever is done inside the society with the person, his number and his
 * address in the meantime, and the places of another society are its own.
 */
class FormerMailboxSecurityTesterIT extends AccountTestBase {

    private static final String TYPE = "LOGIN_EMAIL_CHANGED_OLD";
    private static final LocalDate DAY = LocalDate.of(2027, 10, 4);

    @BeforeEach
    void theShareOfASocietyIsTheSmallest() {
        for (int i = 0; i < 9; i++) {
            login.society();
        }
        at(DAY, 9, 0);
    }

    private void at(LocalDate day, int hour, int minute) {
        clock.setToday(day);
        clock.advance(Duration.ofMinutes((hour - 12) * 60L + minute));
    }

    private int refusedChanges(LoggedIn admin, LoggedIn person) throws Exception {
        int refused = 0;
        for (int i = 0; i < 20; i++) {
            refused += adminSets(admin, person, fresh("more" + i)).andReturn().getResponse().getStatus() == 429 ? 1 : 0;
        }
        return refused;
    }

    @Test
    void whateverHappensInsideTheSocietyAWaitingMessageGoesOutOnItsDay() throws Exception {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        LoggedIn second = login.active(admin.society(), Set.of(Role.SOCIETY_ADMIN));
        LoggedIn elsewhere = login.active(Set.of(Role.SOCIETY_ADMIN));
        UUID society = admin.society().getId();
        FlatApi api = new FlatApi(mvc);
        // no place of today is left for this society
        owner.update("insert into mail_daily_count (day, mail_class, scope_id, sent) values (?, 'CHANGED', ?, 5)", DAY, society);

        LoggedIn left = login.active(admin.society(), Set.of(Role.OWNER));
        LoggedIn renumbered = login.active(admin.society(), Set.of(Role.OWNER));
        LoggedIn putBack = login.active(admin.society(), Set.of(Role.OWNER));
        List<LoggedIn> people = List.of(left, renumbered, putBack);
        List<String> former = people.stream().map(AccountTestBase::addressOf).toList();
        for (LoggedIn person : people) {
            adminSets(admin, person, fresh("next")).andExpect(status().isOk());
        }
        String between = storedAddress(putBack);
        assertThat(email.calls()).noneMatch(m -> m.type().equals(TYPE));

        api.post(second, "/api/v1/people/" + left.member().getId() + "/deactivate", "{\"version\":" + version(left) + "}").andExpect(status().isOk());
        api.put(second, "/api/v1/people/" + renumbered.member().getId() + "/mobile", "{\"mobile\":\"" + TestLogin.randomMobile().e164() + "\",\"version\":" + version(renumbered) + "}")
                .andExpect(status().isOk());
        adminSets(second, putBack, addressOf(putBack)).andExpect(status().isOk());
        LoggedIn victim = login.active(admin.society(), Set.of(Role.OWNER));
        assertThat(refusedChanges(second, victim)).as("the three days are full in the end").isPositive();

        // the other society has places of its own, today
        LoggedIn neighbour = login.active(elsewhere.society(), Set.of(Role.OWNER));
        adminSets(elsewhere, neighbour, fresh("next")).andExpect(status().isOk());
        nts.sendOnly(elsewhere.society().getId());
        assertThat(mailsTo(addressOf(neighbour), TYPE)).hasSize(1);

        at(DAY.plusDays(1), 0, 6);
        nts.sendOnly(society);
        nts.sendOnly(society);
        for (int i = 0; i < people.size(); i++) {
            assertThat(mailsTo(former.get(i), TYPE)).as("person " + i).hasSize(1);
        }
        assertThat(mailsTo(between, TYPE)).as("the address he had in between is told, too").hasSize(1);
    }
}
