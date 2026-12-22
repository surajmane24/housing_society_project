package com.hsp.notification.email;

import static org.assertj.core.api.Assertions.assertThat;

import com.hsp.notification.config.NotificationChannelGuard;
import java.util.List;
import org.junit.jupiter.api.Test;

/** AC-19.3: a strict start (staging, production, no profile) with the local mail catcher is refused; the host is never named. */
class NotificationChannelGuardTest {

    @Test
    void strictStartWithTheMailCatcherIsRefused() {
        for (String host : List.of("localhost", "LOCALHOST", " localhost ", "127.0.0.1", "::1", "[::1]", "mailpit")) {
            assertThat(NotificationChannelGuard.problems(true, host)).as(host).hasSize(1);
        }
    }

    @Test
    void aRealHostOrNoHostIsFine() {
        assertThat(NotificationChannelGuard.problems(true, "smtp.example.com")).isEmpty();
        assertThat(NotificationChannelGuard.problems(true, "")).isEmpty();
        assertThat(NotificationChannelGuard.problems(true, null)).isEmpty();
    }

    @Test
    void localTestAndDevMayUseTheCatcher() {
        assertThat(NotificationChannelGuard.problems(false, "localhost")).isEmpty();
        assertThat(NotificationChannelGuard.problems(false, "mailpit")).isEmpty();
    }

    @Test
    void theMessageDoesNotRepeatTheHost() {
        assertThat(NotificationChannelGuard.problems(true, "mailpit").get(0)).doesNotContain("mailpit ").doesNotContain("127.0.0.1");
    }
}
