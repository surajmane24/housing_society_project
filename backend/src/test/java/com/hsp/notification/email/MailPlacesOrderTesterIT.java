package com.hsp.notification.email;

import static org.assertj.core.api.Assertions.assertThat;

import com.hsp.common.testsupport.AbstractIntegrationTest;
import com.hsp.common.testsupport.MutableClock;
import com.hsp.common.testsupport.OwnerJdbc;
import com.hsp.notification.email.MailBudget.LoginPlace;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Gate G-2, B-095 (AC-B095.1 to .3, design 14.2): known and other requests for one mailbox in a random order over many hours, compared with the rule written
 * down a second time: in every hour at most ten mails, at most eight of them for requests that are not known, and nobody is refused without that reason.
 */
class MailPlacesOrderTesterIT extends AbstractIntegrationTest {

    @Autowired MailBudget budget;
    @Autowired MutableClock clock;
    final JdbcTemplate owner = OwnerJdbc.template();
    private final String mailbox = UUID.randomUUID().toString().replace("-", "").repeat(2);

    @AfterEach
    void clean() {
        clock.reset();
        owner.update("delete from mail_address_attempt where address_hash = ?", mailbox);
        owner.update("delete from mail_daily_count");
    }

    private record Mail(Instant at, boolean known) {}

    @Test
    void anyOrderOverManyHours() {
        Random random = new Random(20261228);
        List<Mail> mails = new ArrayList<>();
        int keptPlaceUsed = 0;
        int[] refused = new int[2];
        for (int i = 0; i < 700; i++) {
            // busy times and quiet ones; every fourth step lands close to the end of the hour of the oldest mail that counts
            clock.advance(Duration.ofSeconds(random.nextInt(random.nextInt(5) == 0 ? 1500 : 240)));
            boolean known = random.nextInt(3) == 0;
            Instant from = clock.instant().minus(Duration.ofHours(1));
            List<Mail> hour = mails.stream().filter(m -> m.at().isAfter(from)).toList();
            long others = hour.stream().filter(m -> !m.known()).count();
            if (hour.stream().anyMatch(m -> Duration.between(from, m.at()).toMillis() < 2000)) {
                continue; // the border itself is tested below
            }
            boolean place = hour.size() < 10 && (known || others < 8);
            LoginPlace given = budget.takeForLoginCode(mailbox, UUID.randomUUID(), known);
            assertThat(given).as("%s, %d in the hour, %d of them not known", known ? "known" : "not known", hour.size(), others)
                    .isEqualTo(place ? LoginPlace.TAKEN : LoginPlace.ADDRESS_LIMIT);
            if (place) {
                mails.add(new Mail(clock.instant(), known));
                keptPlaceUsed += known && others >= 8 ? 1 : 0;
            } else {
                refused[known ? 1 : 0]++;
            }
        }
        assertThat(keptPlaceUsed).as("a known request got a kept place").isGreaterThan(5);
        assertThat(refused[0]).isGreaterThan(20);
        assertThat(refused[1]).isGreaterThan(5);
    }

    /** The place of a mail is free again when it is an hour old, not earlier: also the kept ones. */
    @Test
    void aPlaceIsFreeAfterExactlyAnHour() {
        for (int i = 0; i < 8; i++) {
            assertThat(budget.takeForLoginCode(mailbox, UUID.randomUUID(), false)).isEqualTo(LoginPlace.TAKEN);
        }
        clock.advance(Duration.ofMinutes(30));
        for (int i = 0; i < 2; i++) {
            assertThat(budget.takeForLoginCode(mailbox, UUID.randomUUID(), true)).isEqualTo(LoginPlace.TAKEN);
        }
        clock.advance(Duration.ofMinutes(30).minusSeconds(20));
        assertThat(budget.takeForLoginCode(mailbox, UUID.randomUUID(), true)).isEqualTo(LoginPlace.ADDRESS_LIMIT);
        clock.advance(Duration.ofSeconds(21));
        // the eight are over an hour old; the two known ones still count for the ten, but not for the eight
        for (int i = 0; i < 8; i++) {
            assertThat(budget.takeForLoginCode(mailbox, UUID.randomUUID(), false)).as("place " + i).isEqualTo(LoginPlace.TAKEN);
        }
        assertThat(budget.takeForLoginCode(mailbox, UUID.randomUUID(), false)).isEqualTo(LoginPlace.ADDRESS_LIMIT);
        assertThat(budget.takeForLoginCode(mailbox, UUID.randomUUID(), true)).as("ten in all").isEqualTo(LoginPlace.ADDRESS_LIMIT);
        clock.advance(Duration.ofMinutes(30));
        assertThat(budget.takeForLoginCode(mailbox, UUID.randomUUID(), true)).isEqualTo(LoginPlace.TAKEN);
    }
}
