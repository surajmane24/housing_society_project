package com.hsp.billing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.security.Role;
import com.hsp.notification.NotificationTestSupport;
import com.hsp.notification.RecordingSender;
import com.hsp.people.entity.Member;
import com.jayway.jsonpath.JsonPath;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;

/**
 * SECURITY TESTER (F-010 short SEC-7 check): the NO_LONGER_LINKED skip cannot be bypassed by a second server or by a later round.
 * Otto owns flats 1 and 2 and gets a dues reminder for each (e-mail Queued); his owner link of flat 1 ends (he stays Active through
 * flat 2). Two "servers" (two threads on the same database, each looping the Delivery worker until it finds no work, as
 * {@code DeliveryWorkerTwoServersIT}) then run at the same time: the flat 1 e-mail is Skipped NO_LONGER_LINKED with exactly one attempt
 * and never reaches the sender; the flat 2 e-mail is sent exactly once. A further round on either server changes nothing (a Skipped
 * Delivery is final: no retry, no requeue).
 */
class MoneyDeliveryLinkSecurityTesterIT extends ResidentWorldSupport {

    @Autowired NotificationTestSupport nts;
    @Autowired @Qualifier("recordingEmailSender") RecordingSender email;

    @BeforeEach
    void cleanSenders() {
        email.reset();
        email.setUp(true);
    }

    @AfterEach
    void resetSenders() {
        email.reset();
    }

    private UUID society() {
        return admin.society().getId();
    }

    private Map<String, Object> mail(Member m, String flatId) {
        return owner.queryForMap("select d.id, d.status, d.reason from delivery d join notification n on n.id = d.notification_id where d.recipient_member_id = ? "
                + "and n.type = 'DUES_REMINDER' and n.flat_id = ?::uuid and d.channel = 'EMAIL'", m.getId(), flatId);
    }

    @Test
    void twoServersAtOnceAndALaterRoundNeverSendTheMailOfTheSoldFlat() throws Exception {
        society("SV", 2, "1000.00", LocalDate.of(2026, 11, 30), YearMonth.of(2026, 12), OFF);
        Member otto = BillsApiSupport.person(login, admin, "Otto TwoServers", Role.OWNER);
        flat = flats.get(1);
        addOwnerSince(otto, "2026-11-30");
        flat = flats.get(0);
        addOwnerSince(otto, "2026-11-30");
        day(LocalDate.of(2026, 12, 1));
        run(YearMonth.of(2026, 12));
        nts.process(society());
        day(LocalDate.of(2026, 12, 20));
        owner.update("update person set email = 'otto.sv@example.com', email_confirmed_at = now() where id = (select person_id from society_member where id = ?)",
                otto.getId());
        email.reset();
        email.setUp(true);
        for (String f : flats) {
            api.post(admin, "/api/v1/flat-accounts/" + f + "/reminder", "{\"requestKey\":\"" + UUID.randomUUID() + "\"}").andExpect(status().isOk());
        }
        Map<String, Object> sold = mail(otto, flats.get(0));
        Map<String, Object> kept = mail(otto, flats.get(1));
        assertThat(sold.get("status")).isEqualTo("QUEUED");
        assertThat(kept.get("status")).isEqualTo("QUEUED");

        String details = api.get(admin, "/api/v1/flats/" + flats.get(0)).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String link = JsonPath.<List<String>>read(details, "$.ownerHousehold.members[?(@.memberId == '" + otto.getId() + "')].linkId").get(0);
        Object version = JsonPath.<List<Object>>read(details, "$.ownerHousehold.members[?(@.memberId == '" + otto.getId() + "')].version").get(0);
        api.post(admin, "/api/v1/flats/" + flats.get(0) + "/links/" + link + "/end", "{\"date\":\"2026-12-20\",\"version\":" + version + "}").andExpect(status().isOk());
        assertThat(owner.queryForObject("select status from society_member where id = ?", String.class, otto.getId())).isEqualTo("ACTIVE");

        ExecutorService servers = Executors.newFixedThreadPool(2);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<?>> done = new ArrayList<>();
        for (int s = 0; s < 2; s++) {
            done.add(servers.submit(() -> {
                start.await();
                while (nts.sendOnly(society()) > 0) {
                    // keep going until no work is left, as the worker loop does
                }
                return null;
            }));
        }
        start.countDown();
        for (Future<?> f : done) {
            f.get(5, TimeUnit.MINUTES);
        }
        servers.shutdown();

        assertThat(owner.queryForMap("select status, reason from delivery where id = ?", sold.get("id"))).containsEntry("status", "SKIPPED")
                .containsEntry("reason", "NO_LONGER_LINKED");
        assertThat(nts.attemptsOf((UUID) sold.get("id"))).singleElement().satisfies(a -> assertThat(a).containsEntry("result", "NOT_SENT"));
        assertThat(owner.queryForObject("select status from delivery where id = ?", String.class, kept.get("id"))).isEqualTo("SENT");
        assertThat(email.callsFor(otto.getId())).as("only the flat 2 mail, once").singleElement().satisfies(c -> assertThat(c.body()).contains("SV-2")
                .doesNotContain("SV-1"));

        // a later round on either server: nothing changes
        nts.sendOnly(society());
        nts.sendOnly(society());
        assertThat(owner.queryForMap("select status, reason from delivery where id = ?", sold.get("id"))).containsEntry("status", "SKIPPED");
        assertThat(nts.attemptsOf((UUID) sold.get("id"))).hasSize(1);
        assertThat(email.callsFor(otto.getId())).hasSize(1);
    }
}
