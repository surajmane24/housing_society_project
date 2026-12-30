package com.hsp.account;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.account.service.PersonLoginEmailService;
import com.hsp.common.contact.EmailAddress;
import com.hsp.common.security.Role;
import com.hsp.common.tenancy.SocietyContext;
import com.hsp.common.testsupport.OwnerJdbc;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.common.time.BusinessTime;
import com.hsp.common.time.DateText;
import com.hsp.notification.api.ChannelSender;
import com.hsp.notification.api.ChannelSender.OutgoingMessage;
import com.hsp.notification.api.DeliveryReason;
import com.hsp.notification.api.NotificationTypeDefinition;
import com.hsp.notification.email.MailBudget;
import com.hsp.notification.service.NotificationCatalogue;
import java.sql.Connection;
import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.test.web.servlet.ResultActions;

/**
 * B-113 (AC-B113.1 to .6): a login address is changed only when the message to the former mailbox has its place, today or on one of the next two days. The
 * sender counts like the real one, with the real counters.
 */
@ExtendWith(OutputCaptureExtension.class)
class FormerMailboxPlaceIT extends AccountTestBase {

    private static final String TYPE = "LOGIN_EMAIL_CHANGED_OLD";
    private static final UUID ALL = new UUID(0, 0);
    private static final LocalDate DAY = LocalDate.of(2027, 8, 9);
    private static final int LIMIT = 40;
    private static final int SHARE = 5;

    @Autowired PersonLoginEmailService byOperator;
    @Autowired MailBudget budget;
    @Autowired NotificationCatalogue catalogue;
    @Autowired com.hsp.common.limit.SocietyWaits waits;

    /** Enough societies that the share of one is the smallest, 5 a day, and the sender takes its places as the real one does. */
    @BeforeEach
    void realCounters() {
        at(DAY, 9, 0);
        for (int i = 0; i < 9; i++) {
            login.society();
        }
        email.placesFrom(this::placeOf);
    }

    private Optional<DeliveryReason> placeOf(OutgoingMessage m) {
        NotificationTypeDefinition type = catalogue.type(m.type());
        return type.placeTakenByRequest() || budget.take(type.mailClass(), m.societyId()) == MailBudget.Place.TAKEN ? Optional.empty() : Optional.of(DeliveryReason.SOCIETY_EMAIL_LIMIT);
    }

    private void at(LocalDate day, int hour, int minute) {
        clock.setToday(day);
        clock.advance(Duration.ofMinutes((hour - 12) * 60L + minute));
    }

    private void used(LocalDate day, UUID scope, int places) {
        owner.update("insert into mail_daily_count (day, mail_class, scope_id, sent) values (?, 'CHANGED', ?, ?) on conflict (day, mail_class, scope_id) do update set sent = excluded.sent",
                day, scope, places);
    }

    private void noPlaceOnThreeDays(UUID scope, int places) {
        for (int d = 0; d < 3; d++) {
            used(DAY.plusDays(d), scope, places);
        }
    }

    private int places(LocalDate day, UUID scope) {
        return owner.queryForObject("select coalesce(sum(sent), 0) from mail_daily_count where mail_class = 'CHANGED' and day = ? and scope_id = ?", Integer.class, day, scope);
    }

    private Map<String, Object> message(LoggedIn person) {
        return owner.queryForMap("select d.id, d.status, d.next_attempt_at, d.attempt_count from delivery d join notification n on n.id = d.notification_id"
                + " where d.recipient_member_id = ? and n.type = ?", person.member().getId(), TYPE);
    }

    private LoggedIn owner(LoggedIn admin) {
        return login.active(admin.society(), Set.of(Role.OWNER));
    }

    private static void noPlace(ResultActions answer, long seconds) throws Exception {
        answer.andExpect(status().isTooManyRequests()).andExpect(jsonPath("$.code").value("RATE_LIMITED")).andExpect(jsonPath("$.limit").value("account-mail"))
                // the clock of the tests goes on while the test runs
                .andExpect(jsonPath("$.retryAfterSeconds").value(org.hamcrest.Matchers.allOf(org.hamcrest.Matchers.greaterThan((int) seconds - 30),
                        org.hamcrest.Matchers.greaterThanOrEqualTo(1), org.hamcrest.Matchers.lessThanOrEqualTo((int) seconds)))).andExpect(jsonPath("$.detail").value(org.hamcrest.Matchers.containsString("Nothing was changed")));
    }

    /** Everything a change writes, of this society, and every counter. The access record is left out: the refusal is in it. */
    private Map<String, List<Map<String, Object>>> all(UUID society) {
        Map<String, List<Map<String, Object>>> out = new LinkedHashMap<>();
        for (String table : List.of("society_member", "email_confirmation", "notification_request", "notification", "delivery", "delivery_attempt", "inbox_item", "held_mail", "action_attempt")) {
            out.put(table, owner.queryForList("select t::text from " + table + " t where society_id = ? order by id", society));
        }
        out.put("person", owner.queryForList("select p::text from person p join society_member m on m.person_id = p.id where m.society_id = ? order by p.id", society));
        out.put("login_session", owner.queryForList("select s.id, s.ended_at from login_session s join society_member m on m.person_id = s.person_id where m.society_id = ? order by s.id", society));
        out.put("login_code", owner.queryForList("select t::text from login_code t order by id"));
        out.put("counters", owner.queryForList("select t::text from mail_daily_count t order by day, mail_class, scope_id"));
        return out;
    }

    /** AC-B113.1: the first day with a place for the installation and for the society; later days wait for 00:05, once, with the real time of the change. */
    @ParameterizedTest
    @CsvSource({"self,0", "self,1", "self,2", "admin,0", "admin,1", "admin,2"})
    void theMessageHasItsPlaceOnTheFirstDayThatHasOne(String way, int day, CapturedOutput output) throws Exception {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        LoggedIn person = owner(admin);
        UUID society = admin.society().getId();
        String old = addressOf(person);
        String next = fresh("next");
        String code = way.equals("self") ? upToTheNewCode(person, next) : null;
        for (int d = 0; d < day; d++) {
            used(DAY.plusDays(d), d == 0 ? society : ALL, d == 0 ? SHARE : LIMIT); // once the share, once the installation
        }
        String when = DateText.dateTime(clock.instant());
        (code == null ? adminSets(admin, person, next) : finish(person, next, code)).andExpect(status().isOk());

        LocalDate its = DAY.plusDays(day);
        assertThat(places(its, society)).isEqualTo(1);
        assertThat(places(its, ALL)).isEqualTo(1);
        if (day == 1) {
            assertThat(places(DAY, ALL)).as("the day the share refused gave its place of the installation back").isZero();
        }
        if (day == 2) {
            assertThat(places(DAY.plusDays(1), society)).isZero();
        }
        if (day > 0) {
            assertThat(mailsTo(old, TYPE)).isEmpty();
            assertThat(message(person)).containsEntry("status", "QUEUED").containsEntry("attempt_count", 0);
            assertThat(((java.sql.Timestamp) message(person).get("next_attempt_at")).toInstant()).isEqualTo(BusinessTime.startOfDay(its).plus(Duration.ofMinutes(5)));
            assertThat(nts.attemptsOf((UUID) message(person).get("id"))).singleElement()
                    .satisfies(a -> assertThat(a).containsEntry("result", "NOT_SENT").containsEntry("reason", "HELD_FOR_NEXT_DAY"));
            at(its, 0, 4);
            nts.sendOnly(society);
            assertThat(mailsTo(old, TYPE)).as("not before 00:05").isEmpty();
            at(its, 0, 5);
        }
        nts.sendOnly(society);
        nts.sendOnly(society);
        assertThat(mailsTo(old, TYPE)).singleElement().satisfies(m -> assertThat(m.body()).contains(when).doesNotContain(next));
        assertThat(message(person)).containsEntry("status", "SENT").containsEntry("attempt_count", 1);
        assertThat(places(its, society)).as("the sender takes no second place").isEqualTo(1);
        assertThat(owner.queryForObject("select count(*) from held_mail where society_id = ?", Integer.class, society)).isZero();
        assertThat(output.getAll()).doesNotContain(old);
    }

    /** What an accepted change promised: this mailbox, on this day. */
    private record Promise(String mailbox, LocalDate day) {}

    /**
     * AC-B113.3, .4: a society changes addresses until it is refused, on three days in a row: many persons, one person again and again, by a Society Admin and by the
     * person himself. Every accepted change has exactly one mail at its former mailbox on the day it had from the beginning; every refused one changed nothing.
     */
    @Test
    void everyAcceptedChangeHasItsMailWhateverIsChangedAfterwards() throws Exception {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        LoggedIn other = login.active(Set.of(Role.SOCIETY_ADMIN));
        UUID society = admin.society().getId();
        List<LoggedIn> people = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            people.add(owner(admin));
        }
        List<Promise> promises = new ArrayList<>();
        List<Integer> acceptedPerDay = new ArrayList<>();
        for (int d = 0; d < 6; d++) {
            LocalDate today = DAY.plusDays(d);
            at(today, 0, 6);
            nts.sendOnly(society);
            assertThat(places(today, society)).as("the share of day " + d).isLessThanOrEqualTo(SHARE);
            assertEachPromiseIsKept(promises, today);
            if (d >= 3) {
                continue; // nobody changes anything any more
            }
            at(today, 9, 0);
            int accepted = 0;
            int refused = 0;
            for (int i = 0; i < 24 && refused < 4; i++) {
                LoggedIn person = people.get(i % 2 == 0 ? 0 : 1 + i % 5); // every second time the same person
                String old = storedAddress(person);
                String next = fresh("n" + i);
                boolean self = (i == 3 || i == 13) && d == 0; // few, because the codes have limits of their own
                person = self ? anotherSession(person, "WEB") : person; // a change by somebody else ended his sessions
                String code = self ? upToTheNewCode(person, next) : null;
                int status = (self ? finish(person, next, code) : adminSets(sameSession(admin), person, next)).andReturn().getResponse().getStatus();
                if (status == 200) {
                    assertThat(refused).as("no place comes back on the same day").isZero();
                    accepted++;
                    promises.add(new Promise(old, dayOf(old, today)));
                    assertThat(storedAddress(person)).isEqualTo(next);
                } else {
                    assertThat(status).isEqualTo(429);
                    refused++;
                    assertThat(storedAddress(person)).as("nothing was changed").isEqualTo(old);
                }
                clock.advance(Duration.ofMinutes(4));
                nts.sendOnly(society);
            }
            acceptedPerDay.add(accepted);
            // AC-B113.4: the other society is not touched
            LoggedIn there = owner(other);
            adminSets(sameSession(other), there, fresh("there")).andExpect(status().isOk());
            assertThat(mailsTo(addressOf(there), TYPE)).as("at once").hasSize(1);
        }
        assertThat(acceptedPerDay).as("the places of three days, then those of one more each day").containsExactly(3 * SHARE, SHARE, SHARE);
        assertThat(promises).extracting(Promise::mailbox).allSatisfy(mailbox -> assertThat(mailsTo(mailbox, TYPE)).hasSize(1));
        assertThat(owner.queryForList("select distinct d.status from delivery d join notification n on n.id = d.notification_id where n.type = ? and d.society_id = ?", String.class, TYPE, society))
                .containsExactly("SENT");
    }

    private LocalDate dayOf(String mailbox, LocalDate today) {
        return owner.queryForList("select d.next_attempt_at from delivery d join held_mail h on h.delivery_id = d.id where h.to_address = ?", java.sql.Timestamp.class, mailbox).stream()
                .findFirst().map(t -> t.toInstant().atZone(BusinessTime.ASIA_KOLKATA).toLocalDate()).orElse(today);
    }

    private void assertEachPromiseIsKept(List<Promise> promises, LocalDate today) {
        for (Promise p : promises) {
            assertThat(mailsTo(p.mailbox(), TYPE)).as("a change with its place on " + p.day() + ", on " + today).hasSize(p.day().isAfter(today) ? 0 : 1);
        }
    }

    /**
     * AC-B113.2: the refused change leaves nothing behind, in no table and in no counter, and a second after midnight in India a change is accepted. B-121 (AC-B121.1 to .3):
     * for a Society Admin it counts as one of his actions, and the own change is ended, so its code is refused next and a new start is needed.
     */
    @ParameterizedTest
    @CsvSource({"self,society", "self,installation", "admin,society", "admin,installation"})
    void aRefusedChangeLeavesNothingBehind(String way, String full, CapturedOutput output) throws Exception {
        at(DAY, 23, 50);
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        LoggedIn person = owner(admin);
        login.login(person.member(), "MOBILE"); // another session, which a change ends
        auth.requestCode(person.person().getMobile(), com.hsp.common.testsupport.TestLogin.randomAddress()).andExpect(status().isAccepted());
        UUID society = admin.society().getId();
        String old = addressOf(person);
        String next = fresh("next");
        String code = way.equals("self") ? upToTheNewCode(person, next) : null;
        long version = version(person);
        noPlaceOnThreeDays(full.equals("society") ? society : ALL, full.equals("society") ? SHARE : LIMIT);
        nts.process(society);
        int mails = email.calls().size();
        Map<String, List<Map<String, Object>>> before = all(society);

        for (int i = 0; i < 2; i++) { // again and again
            if (code != null && i > 0) {
                refused(finish(person, next, code), 409, "EMAIL_CHANGE_NOT_PROVED");
            } else {
                noPlace(code == null ? adminSets(admin, person.member().getId(), next, version) : finish(person, next, code), 600);
            }
            Map<String, List<Map<String, Object>>> after = all(society);
            assertThat(after.remove("action_attempt")).as("the actions of the admin").hasSize(before.get("action_attempt").size() + (code == null ? i + 1 : 0));
            if (code != null) {
                assertThat(after.remove("email_confirmation")).as("the same rows, ended").hasSameSizeAs(before.get("email_confirmation"));
                assertThat(owner.queryForObject("select count(*) from email_confirmation where society_id = ? and used_at is null", Integer.class, society)).isZero();
            }
            assertThat(before).containsAllEntriesOf(after);
        }
        nts.process(society);
        assertThat(email.calls()).hasSize(mails);
        assertThat(audits(admin, "ADMIN_ACTION_REFUSED")).hasSize(code == null ? 2 : 0);
        assertThat(audits(person, "EMAIL_CHANGE_REFUSED")).hasSize(code == null ? 2 : 1).allSatisfy(a -> {
            assertThat(a).containsEntry("path", way.equals("self") ? "SELF" : "ADMIN").containsEntry("reason", "RATE_LIMITED");
            assertThat(a.get("text").toString()).doesNotContain("@");
        });
        assertThat(audits(person, "EMAIL_CHANGED")).isEmpty();
        assertThat(output.getAll().lines().filter(l -> l.contains(society.toString()) && l.contains("changes of a login address are refused until tomorrow"))).as("one line a day").hasSize(1);
        assertThat(output.getAll()).doesNotContain(old).doesNotContain(next);

        clock.advance(Duration.between(clock.instant(), BusinessTime.startOfDay(DAY.plusDays(1))).minusSeconds(5));
        if (code == null) {
            noPlace(adminSets(sameSession(admin), person.member().getId(), next, version), 5);
        }
        clock.advance(Duration.between(clock.instant(), BusinessTime.startOfDay(DAY.plusDays(1))).plusSeconds(1));
        LoggedIn again = sameSession(person);
        (code == null ? adminSets(sameSession(admin), person.member().getId(), next, version) : finish(again, next, upToTheNewCode(again, next))).andExpect(status().isOk());
        assertThat(storedAddress(person)).isEqualTo(next);
        assertThat(message(person)).as("on the third day from the new day").containsEntry("status", "QUEUED");
        assertThat(places(DAY.plusDays(3), society)).isEqualTo(1);
    }

    /** A wrong code is counted as before, also without a place, and is not the refusal for a place. */
    @Test
    void aWrongCodeIsCountedAsBefore() throws Exception {
        LoggedIn person = login.active(Set.of(Role.OWNER));
        String next = fresh("next");
        String code = upToTheNewCode(person, next);
        noPlaceOnThreeDays(ALL, LIMIT);
        for (int left = 4; left >= 3; left--) {
            finish(person, next, wrongOf(code)).andExpect(status().is4xxClientError()).andExpect(jsonPath("$.code").value("EMAIL_CODE_WRONG")).andExpect(jsonPath("$.triesLeft").value(left));
        }
        noPlace(finish(person, next, code), Duration.ofHours(15).toSeconds());
        refused(finish(person, next, wrongOf(code)), 409, "EMAIL_CHANGE_NOT_PROVED"); // B-121: the change is ended
    }

    /** AC-B121.1: refusals without a place reach the limit of the admin like any other refused action; the hour has 50 records and the one of the limit. */
    @Test
    void refusalsWithoutAPlaceReachTheLimitOfTheAdmin() throws Exception {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        LoggedIn person = owner(admin);
        long version = version(person);
        noPlaceOnThreeDays(admin.society().getId(), SHARE);
        for (int i = 0; i < 50; i++) {
            noPlace(adminSets(admin, person.member().getId(), fresh("next"), version), Duration.ofHours(15).toSeconds());
        }
        for (int i = 0; i < 3; i++) {
            adminSets(admin, person.member().getId(), fresh("next"), version).andExpect(status().isTooManyRequests()).andExpect(jsonPath("$.limit").value("ADMIN_ACTIONS"));
        }
        assertThat(audits(admin, "ADMIN_ACTION_REFUSED")).hasSize(50).allSatisfy(a -> assertThat(a.get("text").toString()).contains("ADDRESS"));
        assertThat(audits(person, "EMAIL_CHANGE_REFUSED")).hasSize(50);
        assertThat(audits(admin, "ADMIN_LIMIT_REACHED")).hasSize(1);
        assertThat(storedAddress(person)).isEqualTo(addressOf(person));
    }

    /** AC-B121.2: a day has no more records of an own change without a place than starts, also when the last step is sent several times at once. */
    @Test
    void anOwnChangeWithoutAPlaceNeedsANewStart() throws Exception {
        LoggedIn first = login.active(Set.of(Role.OWNER));
        noPlaceOnThreeDays(ALL, LIMIT);
        for (int start = 1; start <= 3; start++) {
            LoggedIn person = sameSession(first);
            String next = fresh("next");
            String code = upToTheNewCode(person, next);
            try (var pool = Executors.newFixedThreadPool(4)) {
                List<Callable<Integer>> calls = java.util.stream.IntStream.range(0, 4).<Callable<Integer>>mapToObj(i -> () -> finish(person, next, code).andReturn().getResponse().getStatus()).toList();
                List<Integer> answers = new ArrayList<>();
                for (Future<Integer> f : pool.invokeAll(calls)) {
                    answers.add(f.get());
                }
                assertThat(answers).contains(429).allMatch(s -> s == 429 || s == 400 || s == 409);
            }
            assertThat(audits(person, "EMAIL_CHANGE_REFUSED")).as("start " + start).hasSize(start);
            clock.advance(Duration.ofMinutes(61)); // the codes of an hour have a limit too
        }
        start(sameSession(first)).andExpect(status().isTooManyRequests()).andExpect(jsonPath("$.limit").value("EMAIL_CHANGE"));
        assertThat(storedAddress(first)).isEqualTo(addressOf(first));
    }

    /** B-120: refused because too many of the society wait, the code was not looked at. "Nothing was changed, try again" is true: the same code works at the next press. */
    @Test
    void aCodeIsNotUsedUpWhileTheSocietyIsBusy() throws Exception {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        LoggedIn person = owner(admin);
        String next = fresh("next");
        String code = upToTheNewCode(person, next);
        UUID society = admin.society().getId();
        List<Future<Integer>> waiting = new ArrayList<>();
        try (var pool = Executors.newFixedThreadPool(3); var held = com.hsp.common.testsupport.OwnerJdbc.dataSource().getConnection()) {
            List<LoggedIn> others = List.of(owner(admin), owner(admin), owner(admin));
            held.setAutoCommit(false);
            held.createStatement().execute("select id from society where id = '" + society + "' for no key update");
            for (LoggedIn other : others) {
                waiting.add(pool.submit(() -> adminSets(admin, other, fresh("other")).andReturn().getResponse().getStatus()));
            }
            for (int i = 0; waits.waiting(society) != 3; i++) {
                assertThat(i).isLessThan(3000);
                Thread.sleep(10);
            }
            finish(person, next, code).andExpect(status().isTooManyRequests()).andExpect(jsonPath("$.limit").value("society-busy"));
            held.rollback();
            for (Future<Integer> f : waiting) {
                assertThat(f.get()).isEqualTo(200);
            }
        }
        assertThat(audits(person, "EMAIL_CHANGE_REFUSED")).isEmpty();
        finish(person, next, code).andExpect(status().isOk());
        assertThat(storedAddress(person)).isEqualTo(next);
    }

    /** Every other refusal of the last step uses the code up, as before. */
    @Test
    void anotherRefusalStillUsesTheCodeUp() throws Exception {
        LoggedIn person = login.active(Set.of(Role.OWNER));
        LoggedIn treasurer = login.active(person.society(), Set.of(Role.TREASURER));
        String taken = addressOf(treasurer);
        String code = upToTheNewCode(person, taken);
        refused(finish(person, taken, code), 409, "EMAIL_COMMITTEE_SHARED");
        refused(finish(person, taken, code), 400, "EMAIL_CODE_NOT_VALID");
        assertThat(places(DAY, person.society().getId())).as("its place was given back").isZero();
    }

    /** AC-B113.2, .4: two changes of two societies ask for the last place of the three days at the same moment: one gets it, the other leaves nothing behind. */
    @Test
    void theLastPlaceIsTakenOnce() throws Exception {
        for (int round = 0; round < 5; round++) {
            noPlaceOnThreeDays(ALL, LIMIT);
            used(DAY.plusDays(round % 3), ALL, LIMIT - 1);
            List<LoggedIn> admins = List.of(login.active(Set.of(Role.SOCIETY_ADMIN)), login.active(Set.of(Role.SOCIETY_ADMIN)));
            List<LoggedIn> people = admins.stream().map(this::owner).toList();
            List<Integer> answers = new ArrayList<>();
            try (var pool = Executors.newFixedThreadPool(2)) {
                var go = new java.util.concurrent.CyclicBarrier(2);
                List<Callable<Integer>> calls = java.util.stream.IntStream.range(0, 2).<Callable<Integer>>mapToObj(i -> () -> {
                    go.await();
                    return adminSets(admins.get(i), people.get(i), fresh("last")).andReturn().getResponse().getStatus();
                }).toList();
                for (Future<Integer> f : pool.invokeAll(calls)) {
                    answers.add(f.get());
                }
            }
            assertThat(answers).containsExactlyInAnyOrder(200, 429);
            LoggedIn loser = people.get(answers.indexOf(429));
            UUID lost = loser.society().getId();
            assertThat(storedAddress(loser)).isEqualTo(addressOf(loser));
            assertThat(owner.queryForObject("select count(*) from notification_request where society_id = ?", Integer.class, lost)).isZero();
            assertThat(owner.queryForObject("select count(*) from held_mail where society_id = ?", Integer.class, lost)).isZero();
            assertThat(owner.queryForObject("select count(*) from login_session where person_id = ? and ended_at is not null", Integer.class, loser.person().getId())).isZero();
            for (int d = 0; d < 3; d++) {
                assertThat(places(DAY.plusDays(d), ALL)).isEqualTo(LIMIT);
                assertThat(places(DAY.plusDays(d), lost)).isZero();
            }
        }
    }

    /** The change waits for the counter while midnight passes in India: it is one whole change with one mail, or nothing at all. */
    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void midnightPassesDuringTheChange(boolean place) throws Exception {
        at(DAY, 23, 59);
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        LoggedIn person = owner(admin);
        UUID society = admin.society().getId();
        noPlaceOnThreeDays(ALL, LIMIT);
        used(DAY.plusDays(1), ALL, place ? LIMIT - 1 : LIMIT);
        try (Connection busy = OwnerJdbc.template().getDataSource().getConnection(); var pool = Executors.newSingleThreadExecutor()) {
            busy.setAutoCommit(false);
            try (var lock = busy.createStatement()) {
                lock.execute("select 1 from mail_daily_count where mail_class = 'CHANGED' and day = '" + DAY + "' for update");
            }
            Future<ResultActions> answer = pool.submit(() -> adminSets(admin, person, fresh("night")));
            org.awaitility.Awaitility.await().until(() -> owner.queryForObject("select count(*) from pg_stat_activity where wait_event_type = 'Lock' and query like '%mail_daily_count%'"
                    + " and datname = current_database()", Integer.class) > 0);
            clock.advance(Duration.ofMinutes(10));
            busy.rollback();
            if (place) {
                answer.get().andExpect(status().isOk());
                assertThat(mailsTo(addressOf(person), TYPE)).as("its day has begun, so it goes out at once").hasSize(1);
                nts.sendOnly(society);
                assertThat(mailsTo(addressOf(person), TYPE)).hasSize(1);
                assertThat(places(DAY.plusDays(1), society)).isEqualTo(1);
            } else {
                noPlace(answer.get(), 1);
                assertThat(storedAddress(person)).isEqualTo(addressOf(person));
                assertThat(places(DAY.plusDays(1), society)).isZero();
                assertThat(owner.queryForObject("select count(*) from notification_request where society_id = ?", Integer.class, society)).isZero();
            }
        }
    }

    /** AC-B113.2: nobody learns from this refusal whether the address he typed could be used. */
    @Test
    void theRefusalSaysNothingAboutTheNewAddress() throws Exception {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        LoggedIn person = owner(admin);
        LoggedIn treasurer = login.active(admin.society(), Set.of(Role.TREASURER));
        noPlaceOnThreeDays(admin.society().getId(), SHARE);
        for (String address : List.of(addressOf(treasurer), fresh("free"))) {
            noPlace(adminSets(admin, person, address), Duration.ofHours(15).toSeconds());
        }
    }

    /** AC-B113.5: the operator is the way back; nothing stops his message, and it uses no place. */
    @Test
    void theOperatorNeedsNoPlace() {
        LoggedIn person = login.active(Set.of(Role.OWNER));
        UUID society = person.society().getId();
        noPlaceOnThreeDays(ALL, LIMIT);
        noPlaceOnThreeDays(society, SHARE);
        SocietyContext.runAs(society, () -> byOperator.changeByOperator(person.person().getMobile(), EmailAddress.of(fresh("operator"))));
        assertThat(mailsTo(addressOf(person), TYPE)).as("at once").hasSize(1);
        for (int d = 0; d < 3; d++) {
            assertThat(places(DAY.plusDays(d), ALL)).isEqualTo(LIMIT);
            assertThat(places(DAY.plusDays(d), society)).isEqualTo(SHARE);
        }
    }

    /** AC-B113.6: there is no former mailbox, so no place is needed; the same for a stored text that is no address. */
    @ParameterizedTest
    @CsvSource({"self,", "admin,", "operator,", "admin,not an address"})
    void withoutAFormerMailboxNoPlaceIsNeeded(String way, String stored) throws Exception {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        LoggedIn person = owner(admin);
        owner.update("update person set email = ?, email_confirmed_at = null, email_exempt = ? where id = ?", stored, stored == null, person.person().getId());
        noPlaceOnThreeDays(ALL, LIMIT);
        String next = fresh("first");
        switch (way) {
            case "self" -> {
                enter(person, next).andExpect(status().isOk());
                finish(person, next, codeTo(next, NEW)).andExpect(status().isOk());
            }
            case "admin" -> adminSets(admin, person, next).andExpect(status().isOk());
            default -> SocietyContext.runAs(admin.society().getId(), () -> byOperator.changeByOperator(person.person().getMobile(), EmailAddress.of(next)));
        }
        assertThat(storedAddress(person)).isEqualTo(next);
        assertThat(places(DAY, admin.society().getId())).isZero();
    }

    /** B-114 (AC-B114.1): the mail server is off, several addresses are changed and every try fails; it is on again and one more is changed: that message goes out at once. */
    @Test
    void triesThatFailTakeNoPlaceFromTheOthers() throws Exception {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        UUID society = admin.society().getId();
        List<LoggedIn> people = List.of(owner(admin), owner(admin), owner(admin), owner(admin));
        email.answerAll(ChannelSender.SendResult.temporary(DeliveryReason.NO_CONNECTION));
        for (LoggedIn person : people) {
            adminSets(sameSession(admin), person, fresh("off")).andExpect(status().isOk());
        }
        for (int minutes : new int[] {1, 5, 30}) {
            clock.advance(Duration.ofMinutes(minutes).plusSeconds(20));
            nts.sendOnly(society);
        }
        assertThat(places(DAY, society)).as("a place belongs to a message, not to a try").isEqualTo(people.size());
        email.answerAll(null);
        LoggedIn last = owner(admin);
        adminSets(sameSession(admin), last, fresh("on")).andExpect(status().isOk());
        assertThat(mailsTo(addressOf(last), TYPE)).as("at once").hasSize(1);
        assertThat(message(last)).containsEntry("status", "SENT");
        assertThat(places(DAY, society)).isEqualTo(SHARE);
        clock.advance(Duration.ofMinutes(121));
        nts.sendOnly(society);
        assertThat(people).allSatisfy(p -> assertThat(message(p)).containsEntry("status", "SENT").containsEntry("attempt_count", 5));
        assertThat(places(DAY, society)).isEqualTo(SHARE);
    }
}
