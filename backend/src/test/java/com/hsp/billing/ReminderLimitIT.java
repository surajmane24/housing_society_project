package com.hsp.billing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.db.AdvisoryLock;
import com.hsp.common.limit.LimitRows;
import com.hsp.common.security.Role;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import java.time.Duration;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.transaction.support.TransactionTemplate;

/** AC-B004.3: the bulk reminder. Six previews and six sends in a minute for one person, and one send of a society at a time. */
class ReminderLimitIT extends TimeTravelSupport {

    private static final String PREVIEW = "/api/v1/dues/reminders/preview";
    private static final String SEND = "/api/v1/dues/reminders";

    @Autowired TransactionTemplate tx;
    @Autowired AdvisoryLock locks;

    @BeforeEach
    void world() throws Exception {
        society("LR", 2, "1000.00", LocalDate.of(2026, 11, 30), YearMonth.of(2026, 12), null);
        BillsApiSupport.addOwner(api, admin, flats.get(0), BillsApiSupport.person(login, admin, "Owner One", Role.OWNER));
        day(LocalDate.of(2026, 12, 1));
        run(YearMonth.of(2026, 12));
    }

    private static String key() {
        return "{\"requestKey\":\"" + UUID.randomUUID() + "\"}";
    }

    private int reminders() {
        return owner.queryForObject("select count(*) from notification_request where society_id = ? and type = 'DUES_REMINDER' and recipient_count > 0", Integer.class, admin.society().getId());
    }

    @Test
    void theSeventhPreviewAndTheSeventhSendInAMinuteAreRefused() throws Exception {
        for (int i = 0; i < 6; i++) {
            api.post(admin, PREVIEW, "{}").andExpect(status().isOk());
        }
        api.post(admin, PREVIEW, "{}").andExpect(status().isTooManyRequests()).andExpect(jsonPath("$.limit").value("reminder-preview"));
        for (int i = 0; i < 6; i++) {
            api.post(admin, SEND, key()).andExpect(status().isOk());
        }
        api.post(admin, SEND, key()).andExpect(status().isTooManyRequests()).andExpect(jsonPath("$.limit").value("reminder-send"));
        LoggedIn treasurer = login.active(admin.society(), Set.of(Role.TREASURER));
        api.post(treasurer, PREVIEW, "{}").andExpect(status().isOk());
        api.post(treasurer, SEND, key()).andExpect(status().isOk());
        assertThat(LimitRows.recorded(admin.society().getId())).containsExactly("reminder-preview", "reminder-send");
        clock.advance(Duration.ofSeconds(61));
        api.post(admin, PREVIEW, "{}").andExpect(status().isOk());
        api.post(admin, SEND, key()).andExpect(status().isOk());
        assertThat(reminders()).isEqualTo(1);
    }

    @Test
    void aSecondSendOfTheSocietyIsAnsweredAtOnce() throws Exception {
        CountDownLatch sending = new CountDownLatch(1);
        CountDownLatch done = new CountDownLatch(1);
        CompletableFuture<Void> running = CompletableFuture.runAsync(() -> tx.executeWithoutResult(s -> {
            // the lock of a send that is still running, here or on another server
            locks.lock("dues-reminder:" + admin.society().getId());
            sending.countDown();
            await(done);
        }));
        try {
            assertThat(sending.await(20, TimeUnit.SECONDS)).isTrue();
            Map<String, String> texts = Map.of("en", "Reminders are being sent, try again in a minute.", "hi", "रिमाइंडर भेजे जा रहे हैं, एक मिनट बाद फिर कोशिश करें।", "mr",
                    "स्मरणपत्रे पाठवली जात आहेत, एका मिनिटानंतर पुन्हा प्रयत्न करा.");
            for (var text : texts.entrySet()) {
                long start = System.nanoTime();
                mvc.perform(post(SEND).header("Authorization", admin.bearer()).header("Accept-Language", text.getKey()).contentType(MediaType.APPLICATION_JSON).content(key()))
                        .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("REMINDERS_BUSY")).andExpect(jsonPath("$.detail").value(text.getValue()));
                assertThat(Duration.ofNanos(System.nanoTime() - start)).isLessThan(Duration.ofSeconds(1));
            }
            assertThat(reminders()).isZero();
            api.post(login.active(Set.of(Role.SOCIETY_ADMIN)), SEND, key()).andExpect(status().isOk()); // another society
        } finally {
            done.countDown();
        }
        running.get(20, TimeUnit.SECONDS);
        api.post(admin, SEND, key()).andExpect(status().isOk()).andExpect(jsonPath("$.flatsReminded").value(1));
    }

    private static void await(CountDownLatch latch) {
        try {
            latch.await(30, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
