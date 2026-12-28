package com.hsp.common.ops;

import static org.assertj.core.api.Assertions.assertThat;

import com.hsp.common.ops.OperatorWarnings.Kind;
import com.hsp.common.testsupport.AbstractIntegrationTest;
import com.hsp.common.testsupport.MutableClock;
import com.hsp.common.testsupport.OwnerJdbc;
import java.time.Duration;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** Gate G-1, AC-B073.5: the borders of "once in 24 hours", and a cause that comes and goes. */
class OperatorWarningsTesterIT extends AbstractIntegrationTest {

    @Autowired OperatorWarningStore store;
    @Autowired MutableClock clock;
    private final List<String> sent = new CopyOnWriteArrayList<>();
    private OperatorWarnings warnings;

    @BeforeEach
    void setUp() {
        clean();
        OperatorMail mail = new OperatorMail() {
            @Override
            public boolean takePlace() {
                return true;
            }

            @Override
            public Result send(String to, String subject, String text) {
                sent.add(subject);
                return Result.ACCEPTED;
            }
        };
        warnings = new OperatorWarnings(store, mail, new OpsProperties("operator@hsp.test", "server-g1", 12, false, 0, List.of(Duration.ZERO)), clock);
    }

    @AfterEach
    void clean() {
        OwnerJdbc.template().update("delete from operator_warning");
        clock.reset();
    }

    private void high() {
        warnings.memory(Kind.MEMORY_HIGH, 1600, 1712, "Invented.");
    }

    private List<String> mails(int expected) throws InterruptedException {
        for (int i = 0; i < 100 && sent.size() < expected; i++) {
            Thread.sleep(20);
        }
        Thread.sleep(100);
        return List.copyOf(sent);
    }

    @Test
    void aLastingCauseIsToldAgainAtTwentyFourHoursAndNotASecondEarlier() throws Exception {
        high();
        clock.advance(Duration.ofHours(24).minusSeconds(1));
        high();
        assertThat(mails(1)).hasSize(1);
        clock.advance(Duration.ofSeconds(1));
        high();
        assertThat(mails(2)).containsExactly("HSP warning: the memory is almost full", "HSP warning: the memory is almost full");
    }

    /** A cause that comes and goes 20 times in a day: one warning and one "ended", not forty mails; it is told again after 24 hours, with its end. */
    @Test
    void aCauseThatComesAndGoesIsToldOnceADay() throws Exception {
        for (int i = 0; i < 20; i++) {
            high();
            clock.advance(Duration.ofMinutes(30));
            warnings.memoryEnded(Kind.MEMORY_HIGH, 900, 1712);
            clock.advance(Duration.ofMinutes(30));
        }
        assertThat(mails(2)).containsExactly("HSP warning: the memory is almost full", "HSP warning: ended: the memory is almost full");
        clock.advance(Duration.ofHours(4));
        high();
        warnings.memoryEnded(Kind.MEMORY_HIGH, 900, 1712);
        assertThat(mails(4)).hasSize(4);
    }

    /** 11 runs, a good one, 11 runs: never 12 in a row, so nobody is told. Another complaint has a count of its own. */
    @Test
    void theRunsMustBeInARow() throws Exception {
        UUID society = UUID.randomUUID();
        UUID complaint = UUID.randomUUID();
        for (int round = 0; round < 2; round++) {
            for (int i = 0; i < 11; i++) {
                warnings.complaintFailed(society, complaint);
                warnings.complaintFailed(society, UUID.randomUUID());
                warnings.complaintRunDone(Set.of());
                clock.advance(Duration.ofMinutes(5));
            }
            clock.advance(Duration.ofMinutes(10));
            warnings.complaintRunDone(Set.of());
        }
        assertThat(mails(0)).isEmpty();
    }
}
