package com.hsp.notification.email;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.hsp.common.db.AdvisoryLock;
import com.hsp.common.testsupport.MutableClock;
import com.hsp.notification.api.MailClass;
import com.hsp.notification.config.NotificationEmailProperties;
import com.hsp.notification.config.NotificationEmailProperties.Limits;
import com.hsp.notification.email.MailBudget.Place;
import java.time.Duration;
import java.util.OptionalInt;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.PlatformTransactionManager;

/** F-025 US-2: the arithmetic of the shares, the defaults, and how long the number of societies is kept. The counting itself: {@code MailBudgetIT}. */
class MailBudgetTest {

    /** AC-2.6: limit divided by the active societies, never less than the floor, never more than the limit; one society has it all. */
    @Test
    void shareOfOneSociety() {
        assertThat(MailBudget.share(2000, 200, 1)).isEqualTo(2000);
        assertThat(MailBudget.share(2000, 200, 0)).as("no society yet").isEqualTo(2000);
        assertThat(MailBudget.share(2000, 200, 2)).isEqualTo(1000);
        assertThat(MailBudget.share(1000, 200, 3)).as("rounded down").isEqualTo(333);
        assertThat(MailBudget.share(2000, 200, 10)).isEqualTo(200);
        assertThat(MailBudget.share(2000, 200, 5000)).as("the floor").isEqualTo(200);
        assertThat(MailBudget.share(150, 200, 3)).as("never above the limit").isEqualTo(150);
    }

    /** AC-2.1, AC-2.5: the defaults of the requirements; a value that is not positive is refused, never taken as "no limit". */
    @Test
    void defaults() {
        assertThat(new NotificationEmailProperties(null, null, null).limits()).isEqualTo(new Limits(1000, 160, 40, 2000, 200, 20, 5, 10, 2, 3));
        assertThatThrownBy(() -> new Limits(0, null, null, null, null, null, null, null, null, null)).isInstanceOf(IllegalArgumentException.class).hasMessageContaining("login-per-day");
        assertThatThrownBy(() -> new Limits(null, null, null, null, null, null, null, 2, null, null)).as("B-095: not every place is kept").isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("login-codes-kept-for-known");
        assertThatThrownBy(() -> new Limits(null, null, null, null, null, null, null, null, null, -1)).isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("proof-codes-per-address-hour");
    }

    @Test
    void theNumberOfSocietiesIsKeptForTenMinutes() {
        MailBudgetStore store = mock(MailBudgetStore.class);
        MutableClock clock = new MutableClock();
        UUID society = UUID.randomUUID();
        when(store.activeSocieties()).thenReturn(1, 4);
        when(store.take(any(), any(), any(), anyInt())).thenReturn(OptionalInt.of(1));
        MailBudget budget = new MailBudget(store, new NotificationEmailProperties(true, "", null), mock(AdvisoryLock.class), clock, mock(PlatformTransactionManager.class));

        assertThat(budget.take(MailClass.OTHER, society)).isEqualTo(Place.TAKEN);
        clock.advance(Duration.ofMinutes(9));
        budget.take(MailClass.OTHER, society);
        verify(store, times(1)).activeSocieties();
        verify(store, times(2)).take(any(), eq(MailClass.OTHER), eq(society), eq(2000));

        clock.advance(Duration.ofMinutes(1));
        budget.take(MailClass.OTHER, society);
        verify(store).take(any(), eq(MailClass.OTHER), eq(society), eq(500));
    }

    /** B-091 (D-7): the account mails had no share before, so one society could use up those of all others. Now only the warnings to the operator have none. */
    @Test
    void everyClassOfTheSocietiesHasAShare() {
        MailBudgetStore store = mock(MailBudgetStore.class);
        when(store.activeSocieties()).thenReturn(100);
        when(store.take(any(), any(), any(), anyInt())).thenReturn(OptionalInt.of(1));
        MailBudget budget = new MailBudget(store, new NotificationEmailProperties(true, "", null), mock(AdvisoryLock.class), new MutableClock(),
                mock(PlatformTransactionManager.class));
        UUID society = UUID.randomUUID();
        for (MailClass mailClass : MailClass.values()) {
            assertThat(budget.take(mailClass, mailClass == MailClass.OPERATOR ? MailBudgetStore.INSTALLATION : society)).isEqualTo(Place.TAKEN);
        }
        verify(store).take(any(), eq(MailClass.ACCOUNT), eq(MailBudgetStore.INSTALLATION), eq(160));
        verify(store).take(any(), eq(MailClass.ACCOUNT), eq(society), eq(20));
        verify(store).take(any(), eq(MailClass.CHANGED), eq(MailBudgetStore.INSTALLATION), eq(40));
        verify(store).take(any(), eq(MailClass.CHANGED), eq(society), eq(5));
        verify(store, times(1)).take(any(), eq(MailClass.OPERATOR), any(), eq(20));
    }
}
