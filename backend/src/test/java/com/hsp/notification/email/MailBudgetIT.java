package com.hsp.notification.email;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.spy;

import com.hsp.common.db.AdvisoryLock;
import com.hsp.common.security.Role;
import com.hsp.common.testsupport.AbstractIntegrationTest;
import com.hsp.common.testsupport.MutableClock;
import com.hsp.common.testsupport.OwnerJdbc;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.common.time.BusinessTime;
import com.hsp.notification.api.MailClass;
import com.hsp.notification.config.NotificationEmailProperties;
import com.hsp.notification.config.NotificationEmailProperties.Limits;
import com.hsp.notification.email.MailBudget.Booking;
import com.hsp.notification.email.MailBudget.LoginPlace;
import com.hsp.notification.email.MailBudget.Place;
import com.hsp.notification.service.NotificationCleanupJob;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * F-025 US-2 (AC-2.1 to AC-2.4, 2.6 to 2.8; B-045) on the real counters: the mail classes that never use each other's places, the share
 * of a society, two servers, a restart and the change of the day. Small limits, so every place is really taken. A "server" is a
 * {@link MailBudget} of its own on the same database. The way through the sender: {@code EmailDeliveryIT}.
 */
@ExtendWith(OutputCaptureExtension.class)
class MailBudgetIT extends AbstractIntegrationTest {

    @Autowired MailBudgetStore store;
    @Autowired AdvisoryLock locks;
    @Autowired MutableClock clock;
    @Autowired PlatformTransactionManager transactions;
    @Autowired NotificationCleanupJob cleanup;
    @Autowired TestLogin login;
    @Autowired JdbcTemplate app;
    final JdbcTemplate owner = OwnerJdbc.template();
    final UUID a = UUID.randomUUID();
    final UUID b = UUID.randomUUID();

    @BeforeEach
    @AfterEach
    void freshDay() {
        clock.reset();
        owner.update("delete from mail_daily_count");
    }

    /** Limits: login 10, account 4, changed 3, other 6; the floor of a share is 2, for account and changed 1. */
    private MailBudget server(int activeSocieties) {
        MailBudgetStore counted = spy(store);
        doReturn(activeSocieties).when(counted).activeSocieties();
        return new MailBudget(counted, new NotificationEmailProperties(true, "", new Limits(10, 4, 3, 6, 2, 1, 1, null, null, null)), locks, clock, transactions);
    }

    /** The same with two login codes an hour for one mailbox, one of them kept for known requests (which ask here). */
    private MailBudget serverWithSmallMailboxes(int activeSocieties) {
        MailBudgetStore counted = spy(store);
        doReturn(activeSocieties).when(counted).activeSocieties();
        return new MailBudget(counted, new NotificationEmailProperties(true, "", new Limits(10, 4, 3, 6, 2, 1, 1, 2, 1, null)), locks, clock, transactions);
    }

    private static String mailbox() {
        return UUID.randomUUID().toString().replace("-", "").repeat(2);
    }

    private int codesTo(String mailbox) {
        return owner.queryForObject("select count(*) from mail_address_attempt where address_hash = ?", Integer.class, mailbox);
    }

    private static List<Place> take(MailBudget budget, MailClass mailClass, UUID society, int times) {
        List<Place> out = new ArrayList<>();
        for (int i = 0; i < times; i++) {
            out.add(budget.take(mailClass, society));
        }
        return out;
    }

    private int sent(MailClass mailClass, UUID scope) {
        return owner.queryForObject("select coalesce(sum(sent), 0) from mail_daily_count where mail_class = ? and scope_id = ? and day = ?", Integer.class,
                mailClass.name(), scope, BusinessTime.today(clock));
    }

    /** AC-2.1 to AC-2.4: each class ends at its own limit, whatever the other two have used. */
    @Test
    void aFullClassStopsNoOtherClass() {
        for (MailClass full : MailClass.values()) {
            owner.update("delete from mail_daily_count");
            MailBudget budget = server(1);
            int limit = switch (full) {
                case LOGIN -> 10;
                case ACCOUNT -> 4;
                case OTHER -> 6;
                case CHANGED -> 3; // B-091
                case OPERATOR -> 20; // B-073: warnings to the operator, a fixed figure
            };
            assertThat(take(budget, full, a, limit)).as(full + " up to its limit").containsOnly(Place.TAKEN);
            assertThat(take(budget, full, a, 2)).as(full + " over its limit").containsOnly(Place.INSTALLATION_LIMIT);
            for (MailClass other : MailClass.values()) {
                if (other != full) {
                    assertThat(budget.take(other, a)).as(other + " while " + full + " is used up").isEqualTo(Place.TAKEN);
                    assertThat(sent(other, MailBudgetStore.INSTALLATION)).isEqualTo(1);
                }
            }
            assertThat(sent(full, MailBudgetStore.INSTALLATION)).as("a refused mail is not counted").isEqualTo(limit);
        }
    }

    /** AC-2.6: a society that used its share stops alone, and its refused mails take nothing from the others. */
    @Test
    void aSocietyUsesOnlyItsShare() {
        MailBudget budget = server(2);
        assertThat(take(budget, MailClass.OTHER, a, 3)).containsOnly(Place.TAKEN);
        assertThat(take(budget, MailClass.OTHER, a, 20)).containsOnly(Place.SOCIETY_LIMIT);
        assertThat(sent(MailClass.OTHER, MailBudgetStore.INSTALLATION)).as("the places of refused mails were given back").isEqualTo(3);
        assertThat(sent(MailClass.OTHER, a)).isEqualTo(3);
        assertThat(take(budget, MailClass.OTHER, b, 3)).as("the other society").containsOnly(Place.TAKEN);
        assertThat(take(budget, MailClass.LOGIN, a, 5)).as("login codes have a share of their own").containsOnly(Place.TAKEN);
        assertThat(budget.take(MailClass.LOGIN, a)).isEqualTo(Place.SOCIETY_LIMIT);
        assertThat(take(budget, MailClass.LOGIN, b, 5)).containsOnly(Place.TAKEN);
        // B-091 (D-7): these two had no share before, so one society could use up the account mails of all
        for (MailClass own : List.of(MailClass.ACCOUNT, MailClass.CHANGED)) {
            int share = own == MailClass.ACCOUNT ? 2 : 1;
            assertThat(take(budget, own, a, share)).as(own.name()).containsOnly(Place.TAKEN);
            assertThat(take(budget, own, a, 20)).as(own.name()).containsOnly(Place.SOCIETY_LIMIT);
            assertThat(take(budget, own, b, share)).as(own + " of the other society").containsOnly(Place.TAKEN);
        }
        // the warnings to the operator belong to no society
        assertThat(take(budget, MailClass.OPERATOR, MailBudgetStore.INSTALLATION, 20)).containsOnly(Place.TAKEN);
        assertThat(sent(MailClass.OPERATOR, MailBudgetStore.INSTALLATION)).isEqualTo(20);
    }

    /** B-091: a place that is taken in the transaction of the request is given back when that request fails, and there is no place twice. */
    @Test
    void aPlaceTakenInTheRequestIsGivenBackWithIt() {
        MailBudget budget = server(2);
        TransactionTemplate request = new TransactionTemplate(transactions);
        request.executeWithoutResult(s -> {
            assertThat(budget.takeInRequest(MailClass.ACCOUNT, a)).isEmpty();
            s.setRollbackOnly();
        });
        assertThat(sent(MailClass.ACCOUNT, MailBudgetStore.INSTALLATION)).isZero();
        for (int i = 0; i < 2; i++) {
            request.executeWithoutResult(s -> assertThat(budget.takeInRequest(MailClass.ACCOUNT, a)).isEmpty());
        }
        request.executeWithoutResult(s -> {
            assertThat(budget.takeInRequest(MailClass.ACCOUNT, a)).as("the next day in India").contains(BusinessTime.startOfDay(BusinessTime.today(clock).plusDays(1)));
            s.setRollbackOnly();
        });
        assertThat(sent(MailClass.ACCOUNT, MailBudgetStore.INSTALLATION)).isEqualTo(2);
        assertThat(budget.take(MailClass.ACCOUNT, b)).as("the other society").isEqualTo(Place.TAKEN);
    }

    private Booking book(MailBudget budget, UUID society) {
        return new TransactionTemplate(transactions).execute(s -> budget.bookInRequest(society));
    }

    private int booked(int ahead, UUID scope) {
        return owner.queryForObject("select coalesce(sum(sent), 0) from mail_daily_count where mail_class = 'CHANGED' and scope_id = ? and day = ?", Integer.class, scope,
                BusinessTime.today(clock).plusDays(ahead));
    }

    private Instant fiveMinutesInto(int ahead) {
        return BusinessTime.startOfDay(BusinessTime.today(clock).plusDays(ahead)).plus(Duration.ofMinutes(5));
    }

    /** B-113: three days in order, each all or none: a day the share refuses keeps no place of the installation. After them the refusal, until the next day in India. */
    @Test
    void aMessageToAFormerMailboxIsBookedOnTheFirstOfThreeDaysWithAPlace() {
        MailBudget budget = server(3); // 3 a day, 1 for each society
        assertThat(book(budget, a)).isEqualTo(new Booking(null, null));
        assertThat(book(budget, a)).isEqualTo(new Booking(fiveMinutesInto(1), null));
        assertThat(book(budget, a)).isEqualTo(new Booking(fiveMinutesInto(2), null));
        for (int i = 0; i < 3; i++) {
            assertThat(book(budget, a)).isEqualTo(new Booking(null, BusinessTime.startOfDay(BusinessTime.today(clock).plusDays(1))));
        }
        for (int day = 0; day < 3; day++) {
            assertThat(booked(day, a)).isEqualTo(1);
            assertThat(booked(day, MailBudgetStore.INSTALLATION)).as("places of refused days were given back").isEqualTo(1);
        }
        assertThat(booked(3, a)).as("never a fourth day").isZero();
        assertThat(book(budget, b)).as("the other society").isEqualTo(new Booking(null, null));

        // the installation is full today and tomorrow
        owner.update("update mail_daily_count set sent = 3 where scope_id = ? and day <> ?", MailBudgetStore.INSTALLATION, BusinessTime.today(clock).plusDays(2));
        assertThat(book(budget, UUID.randomUUID())).isEqualTo(new Booking(fiveMinutesInto(2), null));
        clock.advance(Duration.ofDays(1));
        assertThat(book(budget, a)).as("the next day, one more third day").isEqualTo(new Booking(fiveMinutesInto(2), null));
        assertThat(book(budget, a).retryAt()).isNotNull();
    }

    /** B-113: the place belongs to the change: when that is rolled back, the place is free again, also one of a later day. */
    @Test
    void aBookedPlaceIsGivenBackWithTheChange() {
        MailBudget budget = server(3);
        book(budget, a);
        new TransactionTemplate(transactions).executeWithoutResult(s -> {
            assertThat(budget.bookInRequest(a).sendAfter()).isEqualTo(fiveMinutesInto(1));
            s.setRollbackOnly();
        });
        assertThat(booked(1, a) + booked(1, MailBudgetStore.INSTALLATION)).isZero();
        assertThat(book(budget, a).sendAfter()).isEqualTo(fiveMinutesInto(1));
    }

    /** B-113, AC-2.7: many changes on two servers at the same moment take each place of the three days once. */
    @Test
    void twoServersBookEachPlaceOnce() throws Exception {
        List<MailBudget> servers = List.of(server(1), server(1));
        CountDownLatch go = new CountDownLatch(1);
        List<Booking> all = new ArrayList<>();
        try (ExecutorService threads = Executors.newFixedThreadPool(8)) {
            List<Future<Booking>> calls = new ArrayList<>();
            for (int i = 0; i < 16; i++) {
                MailBudget budget = servers.get(i % 2);
                UUID society = i % 4 < 2 ? a : b;
                calls.add(threads.submit(() -> {
                    go.await();
                    return book(budget, society);
                }));
            }
            go.countDown();
            for (Future<Booking> call : calls) {
                all.add(call.get());
            }
        }
        assertThat(all.stream().filter(x -> x.retryAt() == null)).as("3 a day on 3 days").hasSize(9);
        for (int day = 0; day < 3; day++) {
            Instant at = day == 0 ? null : fiveMinutesInto(day);
            assertThat(all.stream().filter(x -> x.retryAt() == null && java.util.Objects.equals(x.sendAfter(), at))).hasSize(3);
            assertThat(booked(day, MailBudgetStore.INSTALLATION)).isEqualTo(3);
        }
    }

    /** B-091, B-113: the lines for the operator say what happens now: a full day of the installation, once each; and once a day that changes of a society are refused. */
    @Test
    void theLinesOfTheMessagesToAFormerAddress(CapturedOutput output) {
        LocalDate day = BusinessTime.today(clock);
        MailBudget budget = server(1);
        for (int i = 0; i < 11; i++) {
            book(budget, a);
        }
        assertThat(lines(output)).hasSize(3);
        for (int i = 0; i < 3; i++) {
            assertThat(lines(output).get(i)).endsWith("The daily e-mail limit of 3 is reached for the class CHANGED" + (i == 0 ? "" : " on " + day.plusDays(i))
                    + ": further e-mails of this class go out on the next day that has a place");
        }
        assertThat(output.getAll().lines().filter(l -> l.contains("are refused until tomorrow"))).singleElement().asString().contains("WARN")
                .endsWith("The society " + a + " has no place for a message to a former mailbox on 3 days: changes of a login address are refused until tomorrow");
        assertThat(shareLines(output)).isEmpty();
        clock.advance(Duration.ofDays(1));
        for (int i = 0; i < 5; i++) {
            book(budget, a);
        }
        assertThat(lines(output)).as("the new third day").hasSize(4);
        assertThat(output.getAll().lines().filter(l -> l.contains("are refused until tomorrow"))).hasSize(2);
    }

    /** AC-2.6: with one society the share is the whole limit; with many it is the floor, and the installation limit still holds. */
    @Test
    void oneSocietyHasTheWholeLimitAndManyHaveTheFloor() {
        assertThat(take(server(1), MailClass.OTHER, a, 6)).containsOnly(Place.TAKEN);
        owner.update("delete from mail_daily_count");
        MailBudget many = server(50);
        for (UUID society : List.of(a, b)) {
            assertThat(take(many, MailClass.OTHER, society, 3)).containsExactly(Place.TAKEN, Place.TAKEN, Place.SOCIETY_LIMIT);
        }
        assertThat(take(many, MailClass.OTHER, UUID.randomUUID(), 2)).containsOnly(Place.TAKEN);
        assertThat(many.take(MailClass.OTHER, UUID.randomUUID())).as("a society with its whole share left").isEqualTo(Place.INSTALLATION_LIMIT);
    }

    /**
     * F-025 design 5.3, AC-2.4 to 2.6: a login code takes the place of the mailbox, of the installation and of the society, or none of them. A
     * full mailbox uses nothing of the society, and a refused share or class uses nothing of the mailbox.
     */
    @Test
    void aLoginCodeTakesAllItsPlacesOrNone() {
        MailBudget budget = serverWithSmallMailboxes(2);
        String mailbox = mailbox();
        assertThat(budget.takeForLoginCode(mailbox, a, true)).isEqualTo(LoginPlace.TAKEN);
        assertThat(budget.takeForLoginCode(mailbox, a, true)).isEqualTo(LoginPlace.TAKEN);
        assertThat(budget.takeForLoginCode(mailbox, a, true)).isEqualTo(LoginPlace.ADDRESS_LIMIT);
        assertThat(sent(MailClass.LOGIN, a)).as("a full mailbox takes nothing from the society").isEqualTo(2);
        assertThat(sent(MailClass.LOGIN, MailBudgetStore.INSTALLATION)).isEqualTo(2);

        assertThat(take(budget, MailClass.LOGIN, a, 3)).as("the rest of the share of society a").containsOnly(Place.TAKEN);
        String second = mailbox();
        assertThat(budget.takeForLoginCode(second, a, true)).isEqualTo(LoginPlace.SOCIETY_LIMIT);
        assertThat(codesTo(second)).as("the place of the mailbox was given back").isZero();
        assertThat(sent(MailClass.LOGIN, MailBudgetStore.INSTALLATION)).as("the place of the installation was given back").isEqualTo(5);

        assertThat(take(budget, MailClass.LOGIN, b, 5)).containsOnly(Place.TAKEN);
        UUID third = UUID.randomUUID();
        assertThat(budget.takeForLoginCode(second, third, true)).isEqualTo(LoginPlace.INSTALLATION_LIMIT);
        assertThat(codesTo(second)).isZero();
        assertThat(sent(MailClass.LOGIN, third)).isZero();
        assertThat(budget.take(MailClass.OTHER, a)).as("bills go on (AC-2.4)").isEqualTo(Place.TAKEN);
    }

    /** AC-2.7: the last place of the class, asked for by two servers at the same moment, is taken once; the loser takes nothing. */
    @Test
    void twoServersTakeTheLastLoginPlaceOnce() throws Exception {
        List<MailBudget> servers = List.of(server(1), server(1));
        for (int round = 0; round < 10; round++) {
            owner.update("delete from mail_daily_count");
            assertThat(take(servers.get(0), MailClass.LOGIN, a, 9)).containsOnly(Place.TAKEN);
            List<String> mailboxes = List.of(mailbox(), mailbox());
            CountDownLatch go = new CountDownLatch(1);
            List<LoginPlace> places = new ArrayList<>();
            try (ExecutorService threads = Executors.newFixedThreadPool(2)) {
                List<Future<LoginPlace>> calls = new ArrayList<>();
                for (int i = 0; i < 2; i++) {
                    MailBudget budget = servers.get(i);
                    String mailbox = mailboxes.get(i);
                    calls.add(threads.submit(() -> {
                        go.await();
                        return budget.takeForLoginCode(mailbox, a, true);
                    }));
                }
                go.countDown();
                for (Future<LoginPlace> call : calls) {
                    places.add(call.get());
                }
            }
            assertThat(places).containsExactlyInAnyOrder(LoginPlace.TAKEN, LoginPlace.INSTALLATION_LIMIT);
            assertThat(sent(MailClass.LOGIN, MailBudgetStore.INSTALLATION)).isEqualTo(10);
            assertThat(codesTo(mailboxes.get(0)) + codesTo(mailboxes.get(1))).isEqualTo(1);
        }
    }

    /** Design 5.3 (N-10): the operator learns once a day, per class and society, that a society has used its share. */
    @Test
    void oneLineWhenASocietyHasUsedItsShare(CapturedOutput output) {
        MailBudget budget = server(2);
        String mailbox = mailbox();
        take(budget, MailClass.LOGIN, a, 5);
        assertThat(shareLines(output)).as("the share is used, nothing was refused yet").isEmpty();
        budget.takeForLoginCode(mailbox, a, true);
        budget.takeForLoginCode(mailbox, a, true);
        budget.take(MailClass.LOGIN, a);
        assertThat(shareLines(output)).singleElement().asString().endsWith("The society " + a + " has used its share of 5 e-mails of the class LOGIN for "
                + "today: its further e-mails of this class are skipped until midnight").doesNotContain(mailbox).contains("WARN");
        // the other shared class of the same society, and another society
        take(budget, MailClass.OTHER, a, 5);
        assertThat(shareLines(output)).hasSize(2).last().asString().contains(a + " has used its share of 3 e-mails of the class OTHER");
        take(budget, MailClass.OTHER, b, 3);
        assertThat(shareLines(output)).hasSize(2);
        // another server writes its own line; the next day has a new one
        server(2).takeForLoginCode(mailbox, a, true);
        assertThat(shareLines(output)).hasSize(3);
        clock.advance(Duration.ofDays(1));
        take(budget, MailClass.LOGIN, a, 7);
        assertThat(shareLines(output)).hasSize(4);
    }

    /** A mailbox that has had its login codes leaves no line: it would be a trace of when codes were asked for one person (AC-14.3). */
    @Test
    void aFullMailboxLeavesNoLine(CapturedOutput output) {
        int start = output.getAll().length(); // the start of the application names this class when the test is the first one
        MailBudget budget = serverWithSmallMailboxes(1);
        String mailbox = mailbox();
        for (int i = 0; i < 5; i++) {
            budget.takeForLoginCode(mailbox, a, true);
        }
        assertThat(budget.takeForLoginCode(mailbox, a, true)).isEqualTo(LoginPlace.ADDRESS_LIMIT);
        assertThat(output.getAll().substring(start)).doesNotContain("MailBudget").doesNotContain(mailbox);
    }

    private static List<String> shareLines(CapturedOutput output) {
        return output.getAll().lines().filter(l -> l.contains("has used its share")).toList();
    }

    /** AC-2.7: two servers with four threads each take every place once; a restarted server goes on with the same count. */
    @Test
    void twoServersAndARestartCountEveryPlaceOnce() throws Exception {
        List<MailBudget> servers = List.of(server(2), server(2));
        CountDownLatch go = new CountDownLatch(1);
        List<Place> places = new ArrayList<>();
        try (ExecutorService threads = Executors.newFixedThreadPool(8)) {
            List<Future<List<Place>>> calls = new ArrayList<>();
            for (int i = 0; i < 8; i++) {
                MailBudget budget = servers.get(i % 2);
                UUID society = i < 4 ? a : b;
                calls.add(threads.submit(() -> {
                    go.await();
                    return take(budget, MailClass.LOGIN, society, 10);
                }));
            }
            go.countDown();
            for (Future<List<Place>> call : calls) {
                places.addAll(call.get());
            }
        }
        assertThat(places).hasSize(80);
        assertThat(places.stream().filter(Place.TAKEN::equals)).hasSize(10);
        assertThat(sent(MailClass.LOGIN, MailBudgetStore.INSTALLATION)).isEqualTo(10);
        assertThat(sent(MailClass.LOGIN, a)).isEqualTo(5);
        assertThat(sent(MailClass.LOGIN, b)).isEqualTo(5);

        assertThat(server(2).take(MailClass.LOGIN, a)).as("after a restart").isEqualTo(Place.INSTALLATION_LIMIT);
    }

    /** AC-2.8: the day ends at midnight in India (18:30 in UTC), not at midnight in UTC. */
    @Test
    void theCountersStartAgainAtMidnightInIndia() {
        MailBudget budget = server(1);
        LocalDate day = LocalDate.of(2027, 3, 10);
        clock.setToday(day);
        clock.advance(Duration.between(LocalTime.NOON, LocalTime.of(23, 50)));
        assertThat(take(budget, MailClass.OTHER, a, 7)).endsWith(Place.TAKEN, Place.INSTALLATION_LIMIT);
        clock.advance(Duration.ofMinutes(20));
        assertThat(BusinessTime.today(clock)).isEqualTo(day.plusDays(1));
        assertThat(take(budget, MailClass.OTHER, a, 6)).as("ten past midnight in India").containsOnly(Place.TAKEN);
        clock.advance(Duration.ofHours(6));
        assertThat(budget.take(MailClass.OTHER, a)).as("midnight in UTC changes nothing").isEqualTo(Place.INSTALLATION_LIMIT);
        assertThat(owner.queryForObject("select count(*) from mail_daily_count where scope_id = ?", Integer.class, MailBudgetStore.INSTALLATION)).isEqualTo(2);
    }

    /** AC-2.4: one line at 80 % and one at the limit, per class and day; they name the class and the limit, no society. */
    @Test
    void oneLineAt80PercentAndOneAtTheLimit(CapturedOutput output) {
        MailBudget budget = server(1);
        take(budget, MailClass.LOGIN, a, 7);
        assertThat(lines(output)).isEmpty();
        take(budget, MailClass.LOGIN, a, 2);
        assertThat(lines(output)).singleElement().asString().endsWith("80 % of the daily e-mail limit of 10 is used for the class LOGIN");
        take(budget, MailClass.LOGIN, a, 6);
        assertThat(lines(output)).hasSize(2).last().asString()
                .endsWith("The daily e-mail limit of 10 is reached for the class LOGIN: further e-mails of this class are skipped today");
        assertThat(lines(output)).noneMatch(l -> l.contains(a.toString()));

        // another class (its 4 places go from 75 % to the limit, so it has one line), and the next day
        take(budget, MailClass.ACCOUNT, a, 9);
        assertThat(lines(output)).hasSize(3).last().asString().contains("limit of 4 is reached for the class ACCOUNT");
        clock.advance(Duration.ofDays(1));
        take(budget, MailClass.LOGIN, a, 12);
        assertThat(lines(output)).hasSize(5);
    }

    private static List<String> lines(CapturedOutput output) {
        return output.getAll().lines().filter(l -> l.contains("daily e-mail limit")).toList();
    }

    /** AC-2.6: only societies that are not deleted share the day, and the function gives nothing but the number. */
    @Test
    void theNumberOfActiveSocieties() {
        UUID society = login.active(Set.of(Role.OWNER)).society().getId();
        int before = store.activeSocieties();
        assertThat(before).isEqualTo(owner.queryForObject("select count(*) from society where deleted_at is null", Integer.class));
        owner.update("update society set deleted_at = now(), deleted_by = 'test' where id = ?", society);
        assertThat(store.activeSocieties()).isEqualTo(before - 1);
        assertThat(owner.queryForObject("select pg_get_function_result('hsp_rls.active_society_count()'::regprocedure)", String.class)).isEqualTo("integer");
    }

    /** AC-2.7: the application cannot make a used place free again; the clean-up removes only what no longer counts. */
    @Test
    void usedPlacesCannotBeRemovedAndTheCleanUpKeepsWhatCounts() {
        for (String sql : List.of("delete from mail_daily_count", "truncate mail_daily_count", "delete from mail_address_attempt",
                "update mail_address_attempt set created_at = now() - interval '2 hours'", "truncate mail_address_attempt")) {
            assertThatThrownBy(() -> app.update(sql)).as(sql).rootCause().hasMessageContaining("permission denied");
        }
        String hash = "c".repeat(64);
        owner.update("delete from mail_address_attempt where address_hash = ?", hash);
        owner.update("insert into mail_daily_count (day, mail_class, scope_id, sent) values (current_date - 8, 'OTHER', ?, 1), (current_date - 6, 'OTHER', ?, 2)", a, a);
        Instant now = Instant.now();
        store.addAddressAttempt(hash, MailBudget.Purpose.PROOF, now.minus(Duration.ofHours(49)), false);
        store.addAddressAttempt(hash, MailBudget.Purpose.PROOF, now.minus(Duration.ofHours(47)), false);
        cleanup.run();
        assertThat(owner.queryForList("select sent from mail_daily_count where scope_id = ?", Integer.class, a)).containsExactly(2);
        assertThat(owner.queryForObject("select count(*) from mail_address_attempt where address_hash = ?", Integer.class, hash)).isEqualTo(1);
        owner.update("delete from mail_address_attempt where address_hash = ?", hash);
    }
}
