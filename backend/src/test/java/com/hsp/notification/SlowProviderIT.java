package com.hsp.notification;

import static org.assertj.core.api.Assertions.assertThat;

import com.hsp.common.security.Role;
import com.hsp.common.tenancy.SocietyContext;
import com.hsp.common.testsupport.AbstractIntegrationTest;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.notification.api.NotificationRequest;
import com.hsp.notification.api.NotificationService;
import com.hsp.notification.api.RecipientRule;
import com.hsp.notification.api.Value;
import java.time.Duration;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * AC-8.6, design 5.4 step 3: a slow provider never slows the feature (the request is one insert; sending is the worker's) and the
 * worker calls the provider on 4 threads at once. The 10-second limit of one call belongs to each real sender (slice B, C).
 */
class SlowProviderIT extends AbstractIntegrationTest {

    @Autowired TestLogin login;
    @Autowired NotificationService notifications;
    @Autowired NotificationTestSupport nts;
    @Autowired TransactionTemplate tx;
    @Autowired @Qualifier("recordingPushSender") RecordingSender push;
    @Autowired @Qualifier("recordingEmailSender") RecordingSender email;

    @BeforeEach
    @AfterEach
    void clean() {
        push.reset();
        email.reset();
    }

    @Test
    void featureNotSlowerWithStuckProviderAndSendsInParallel() {
        var admin = login.active(java.util.Set.of(Role.SOCIETY_ADMIN));
        UUID society = admin.society().getId();
        push.delay(1500);
        long start = System.nanoTime();
        SocietyContext.runAs(society, () -> tx.execute(s -> {
            for (int i = 0; i < 4; i++) {
                notifications.request(NotificationRequest.of(NotificationTestTypes.NOTICE).key("slow:" + i)
                        .recipients(RecipientRule.persons(admin.member().getId())).value("flat", Value.text("S-" + i))
                        .value("amount", Value.omit()).value("when", Value.omit()).value("month", Value.omit()).value("note", Value.omit())
                        .value("kind", Value.omit()).build());
            }
            return null;
        }));
        assertThat(Duration.ofNanos(System.nanoTime() - start)).as("the feature's transaction").isLessThan(Duration.ofMillis(1000));
        long send = System.nanoTime();
        nts.process(society);
        assertThat(push.calls()).hasSize(4);
        assertThat(Duration.ofNanos(System.nanoTime() - send)).as("four calls of 1.5 s at once, not one after the other")
                .isLessThan(Duration.ofMillis(4500));
    }
}
