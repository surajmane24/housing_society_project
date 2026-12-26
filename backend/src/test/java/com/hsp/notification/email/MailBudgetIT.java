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

/**
 * F-025 US-2 (AC-2.1 to AC-2.4, 2.6 to 2.8; B-045) on the real counters: three mail classes that never use each other's places, the share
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

    /** Limits: login 10, account 4, other 6; the floor of a share is 2. */
    private MailBudget server(int activeSocieties) {
        MailBudgetStore counted = spy(store);
        doReturn(activeSocieties).when(counted).activeSocieties();
        return new MailBudget(counted, new NotificationEmailProperties(true, "", new Limits(10, 4, 6, 2, null, null)), locks, clock, transactions);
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
        assertThat(take(budget, MailClass.ACCOUNT, a, 4)).as("account mails have no share (N-7)").containsOnly(Place.TAKEN);
        assertThat(sent(MailClass.ACCOUNT, a)).isZero();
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
        store.addAddressAttempt(hash, MailBudget.Purpose.PROOF, now.minus(Duration.ofHours(49)));
        store.addAddressAttempt(hash, MailBudget.Purpose.PROOF, now.minus(Duration.ofHours(47)));
        cleanup.run();
        assertThat(owner.queryForList("select sent from mail_daily_count where scope_id = ?", Integer.class, a)).containsExactly(2);
        assertThat(owner.queryForObject("select count(*) from mail_address_attempt where address_hash = ?", Integer.class, hash)).isEqualTo(1);
        owner.update("delete from mail_address_attempt where address_hash = ?", hash);
    }
}
