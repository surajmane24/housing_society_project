package com.hsp.account;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.security.Role;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.jayway.jsonpath.JsonPath;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/** Gate G-2, B-092 (AC-B092.1, .2; design 14.4) and AC-B091.5: the borders of the three steps of 15 minutes, for a session of the web and of the phone. */
class ChangeStepsTesterIT extends AccountTestBase {

    private static final Duration JUST_BEFORE = Duration.ofMinutes(15).minusSeconds(6);
    private static final Duration JUST_AFTER = Duration.ofMinutes(15).plusSeconds(1);

    private LoggedIn person(String client) {
        return anotherSession(login.active(Set.of(Role.OWNER)), client);
    }

    private Instant until(LoggedIn in, String field) throws Exception {
        return Instant.parse(JsonPath.read(state(in).andExpect(status().isOk()).andReturn().getResponse().getContentAsString(), "$." + field));
    }

    private void namedIsRight(LoggedIn in, String field, Instant from, Instant to) throws Exception {
        assertThat(until(in, field)).as(field).isBetween(from.plus(Duration.ofMinutes(15)).minusMillis(1), to.plus(Duration.ofMinutes(15)));
    }

    /** Every step at its last moment: about 45 minutes in all, and each time that the server names is the one that holds. */
    @ParameterizedTest
    @ValueSource(strings = {"WEB", "MOBILE"})
    void theLongestChangeTakesThreeTimesFifteenMinutes(String client) throws Exception {
        LoggedIn me = person(client);
        String old = addressOf(me);
        String address = fresh("late");
        Instant a = clock.instant();
        start(me).andExpect(status().isOk());
        namedIsRight(me, "currentCodeValidUntil", a, clock.instant());
        assertThat(mailsTo(old, CURRENT).getLast().body()).contains("15 minutes");

        clock.advance(JUST_BEFORE);
        LoggedIn first = sameSession(me);
        Instant b = clock.instant();
        prove(first, codeTo(old, CURRENT)).andExpect(status().isOk()).andExpect(jsonPath("$.step").value("ENTER_NEW"));
        namedIsRight(first, "proofValidUntil", b, clock.instant());

        clock.advance(JUST_BEFORE);
        LoggedIn second = sameSession(me);
        Instant c = clock.instant();
        enter(second, address).andExpect(status().isOk());
        namedIsRight(second, "newCodeValidUntil", c, clock.instant());
        assertThat(mailsTo(address, NEW).getLast().body()).contains("15 minutes");

        clock.advance(JUST_BEFORE);
        LoggedIn third = sameSession(me);
        finish(third, address, codeTo(address, NEW)).andExpect(status().isOk());
        assertThat(storedAddress(me)).isEqualTo(address);
        assertThat(Duration.between(a, clock.instant())).isBetween(Duration.ofMinutes(44), Duration.ofMinutes(45));
    }

    /** One second after its 15 minutes each step is over, and nothing is changed. */
    @ParameterizedTest
    @CsvSource({"WEB,1", "MOBILE,1", "WEB,2", "MOBILE,2", "WEB,3", "MOBILE,3"})
    void aSecondLaterItIsOver(String client, int step) throws Exception {
        LoggedIn me = person(client);
        String old = addressOf(me);
        String address = fresh("over");
        if (step == 1) {
            start(me).andExpect(status().isOk());
            clock.advance(JUST_AFTER);
            refused(prove(sameSession(me), codeTo(old, CURRENT)), 400, "EMAIL_CODE_NOT_VALID");
        } else if (step == 2) {
            upToTheNewAddress(me);
            clock.advance(JUST_AFTER);
            refused(enter(sameSession(me), address), 409, "EMAIL_CHANGE_NOT_PROVED");
            assertThat(mailsTo(address, NEW)).isEmpty();
        } else {
            String code = upToTheNewCode(me, address);
            clock.advance(JUST_AFTER);
            LoggedIn late = sameSession(me);
            assertThat(finish(late, address, code).andReturn().getResponse().getStatus()).isIn(400, 409);
        }
        LoggedIn later = sameSession(me);
        state(later).andExpect(jsonPath("$.step").value("NONE"));
        assertThat(storedAddress(me)).isEqualTo(old);
        assertThat(audits(me, "EMAIL_CHANGED")).isEmpty();
    }

    /** Another address is named while the proof counts: the code of the first one is worth nothing any more, also within its own 15 minutes. */
    @Test
    void theCodeOfAnAddressThatWasReplacedDoesNotCount() throws Exception {
        LoggedIn me = person("WEB");
        String wrong = fresh("typo");
        String right = fresh("right");
        String first = upToTheNewCode(me, wrong);
        clock.advance(Duration.ofMinutes(14));
        LoggedIn later = sameSession(me);
        enter(later, right).andExpect(status().isOk());
        assertThat(finish(later, wrong, first).andReturn().getResponse().getStatus()).isIn(400, 409);
        assertThat(finish(later, right, first.equals(codeTo(right, NEW)) ? wrongOf(first) : first).andReturn().getResponse().getStatus()).isEqualTo(400);
        clock.advance(Duration.ofMinutes(14));
        finish(sameSession(me), right, codeTo(right, NEW)).andExpect(status().isOk());
        assertThat(storedAddress(me)).isEqualTo(right);
    }

    /** AC-B091.5, two at once: one place of the day is left, four people ask for the code of a change at the same moment. One gets it, the others read a time, and of theirs nothing is stored. */
    @Test
    void theLastPlaceForACodeIsGivenOnce() throws Exception {
        List<LoggedIn> people = java.util.stream.Stream.generate(() -> person("WEB")).limit(4).toList();
        owner.update("insert into mail_daily_count (day, mail_class, scope_id, sent) values (?, 'ACCOUNT', ?, 159)",
                com.hsp.common.time.BusinessTime.today(clock), new UUID(0, 0));
        List<Integer> answers = new java.util.ArrayList<>();
        try (var pool = Executors.newFixedThreadPool(4)) {
            for (Future<Integer> f : pool.invokeAll(people.stream().map(p -> (Callable<Integer>) () -> start(p).andReturn().getResponse().getStatus()).toList())) {
                answers.add(f.get());
            }
        }
        assertThat(answers).containsExactlyInAnyOrder(200, 429, 429, 429);
        assertThat(owner.queryForObject("select sent from mail_daily_count where mail_class = 'ACCOUNT' and scope_id = ?", Integer.class, new UUID(0, 0))).isEqualTo(160);
        for (int i = 0; i < 4; i++) {
            UUID member = people.get(i).member().getId();
            int codes = answers.get(i) == 200 ? 1 : 0;
            assertThat(owner.queryForObject("select count(*) from email_confirmation where member_id = ?", Integer.class, member)).isEqualTo(codes);
            assertThat(owner.queryForObject("select count(*) from action_attempt where member_id = ?", Integer.class, member)).as("the start is not counted").isEqualTo(codes);
        }
    }
}
