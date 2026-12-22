package com.hsp.billing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.security.Role;
import com.hsp.common.tenancy.SocietyContext;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.flat.entity.LinkRelation;
import com.hsp.notification.NotificationTestSupport;
import com.hsp.notification.NotificationTestTypes;
import com.hsp.notification.PushTest;
import com.hsp.notification.RecordingSender;
import com.hsp.notification.api.ChannelSender.SendResult;
import com.hsp.notification.api.DeliveryReason;
import com.hsp.notification.api.NotificationRequest;
import com.hsp.notification.api.NotificationService;
import com.hsp.notification.api.RecipientRule;
import com.hsp.notification.api.Value;
import com.hsp.notification.delivery.RecordingPushSender;
import com.hsp.people.entity.Member;
import com.jayway.jsonpath.JsonPath;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.MediaType;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * SEC-7 (Manager slice E review E4 a, T-END): a push or e-mail Delivery of a money Notification (relation-bound Category with a flat) is
 * sent only while its person still holds a current link to that flat with one of the Notification's stored relations, the same rule as
 * the inbox (R-6a). Covered: an e-mail Queued before a sale, a push Held in quiet hours over the night of the sale (quiet hours on in
 * this class only, {@link PushTest}), a retry after a temporary failure, and a former owner who is now a tenant of the same flat. In
 * every case a person still linked, in the same batch, still gets his own; notices of a flat and messages without a flat keep today's
 * behaviour; the log shows the reason.
 */
@PushTest
class MoneyDeliveryLinkIT extends ResidentWorldSupport {

    private static final ZoneId IST = ZoneId.of("Asia/Kolkata");

    @Autowired NotificationTestSupport nts;
    @Autowired NotificationService notifications;
    @Autowired TransactionTemplate tx;
    @Autowired RecordingPushSender phones;
    @Autowired @Qualifier("recordingEmailSender") RecordingSender email;

    @BeforeEach
    void cleanSenders() {
        phones.reset();
        email.reset();
        email.setUp(true);
    }

    @AfterEach
    void resetSenders() {
        phones.reset();
        email.reset();
    }

    private UUID society() {
        return admin.society().getId();
    }

    private void relogin() {
        LoggedIn in = login.login(admin.member(), "WEB");
        admin = new LoggedIn(admin.society(), in.person(), in.member(), in.sessionId(), in.bearer());
    }

    /** The clock on this day at this time in India; the admin logs in again. */
    private void at(LocalDate day, LocalTime time) {
        clock.advance(Duration.between(clock.instant(), day.atTime(time).atZone(IST).toInstant()));
        relogin();
    }

    private void contactable(Member m, String address) {
        owner.update("update person set email = ?, email_confirmed_at = now() where id = (select person_id from society_member where id = ?)", address, m.getId());
    }

    private void phone(Member m) throws Exception {
        LoggedIn session = login.login(m, "MOBILE");
        mvc.perform(put("/api/v1/me/devices/" + UUID.randomUUID()).header("Authorization", session.bearer()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"platform\":\"ANDROID\",\"pushToken\":\"tok-" + UUID.randomUUID() + "\",\"appLanguage\":\"en\"}")).andExpect(status().isNoContent());
    }

    private void owns(Member m, String flatId, String since) throws Exception {
        flat = flatId;
        addOwnerSince(m, since);
    }

    /** Ends the current link of this member to this flat through the API (a sale or a move-out). */
    private void endLink(Member m, String flatId, String date) throws Exception {
        String details = api.get(admin, "/api/v1/flats/" + flatId).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        List<String> links = JsonPath.read(details, "$..members[?(@.memberId == '" + m.getId() + "')].linkId");
        List<Object> versions = JsonPath.read(details, "$..members[?(@.memberId == '" + m.getId() + "')].version");
        assertThat(links).as("one current link of " + m.getId()).hasSize(1);
        api.post(admin, "/api/v1/flats/" + flatId + "/links/" + links.get(0) + "/end", "{\"date\":\"" + date + "\",\"version\":" + versions.get(0) + "}")
                .andExpect(status().isOk());
    }

    private void remind(String flatId) throws Exception {
        api.post(admin, "/api/v1/flat-accounts/" + flatId + "/reminder", "{\"requestKey\":\"" + UUID.randomUUID() + "\"}").andExpect(status().isOk());
    }

    /** The one Delivery of this member, type, flat and Channel: id, status, reason. */
    private Map<String, Object> delivery(Member m, String type, String flatId, String channel) {
        return owner.queryForMap("select d.id, d.status, d.reason from delivery d join notification n on n.id = d.notification_id where d.recipient_member_id = ? "
                + "and n.type = ? and n.flat_id is not distinct from ?::uuid and d.channel = ?", m.getId(), type, flatId, channel);
    }

    private static void skipped(Map<String, Object> d) {
        assertThat(d).as(d.toString()).containsEntry("status", "SKIPPED").containsEntry("reason", "NO_LONGER_LINKED");
    }

    private static void sent(Map<String, Object> d) {
        assertThat(d).as(d.toString()).containsEntry("status", "SENT");
    }

    private void notice(Member m, String key, String flatId) {
        SocietyContext.runAs(society(), () -> tx.execute(s -> notifications.request(NotificationRequest.of(NotificationTestTypes.NOTICE).key(key)
                .flat(flatId == null ? null : UUID.fromString(flatId))
                .recipients(flatId == null ? RecipientRule.persons(m.getId()) : RecipientRule.flatResidents(UUID.fromString(flatId), LinkRelation.OWNER))
                .value("flat", Value.text("notice")).value("amount", Value.omit()).value("when", Value.omit()).value("month", Value.omit())
                .value("note", Value.omit()).value("kind", Value.omit()).build())));
    }

    /**
     * Otto owns flats 1 and 2, Tia rents flat 1. Reminders for both flats, a notice to the owners of flat 1 and a notice to Otto without
     * a flat are Queued; then Otto sells flat 1. In one sending round: his flat 1 reminder is Skipped NO_LONGER_LINKED (nothing reaches
     * the e-mail sender), his flat 2 reminder, Tia's flat 1 reminder and both notices are sent. The log shows the reason to the admin.
     */
    @Test
    void anEmailQueuedBeforeTheSaleIsSkippedAndEveryoneStillLinkedGetsHisInTheSameRound() throws Exception {
        society("LA", 2, "1000.00", LocalDate.of(2026, 11, 30), YearMonth.of(2026, 12), OFF);
        Member otto = BillsApiSupport.person(login, admin, "Otto Seller", Role.OWNER);
        Member tia = BillsApiSupport.person(login, admin, "Tia Tenant", Role.TENANT);
        owns(otto, flats.get(0), "2026-11-30");
        owns(otto, flats.get(1), "2026-11-30");
        BillsApiSupport.addTenant(api, admin, flats.get(0), tia, "2026-11-30");
        day(LocalDate.of(2026, 12, 1));
        run(YearMonth.of(2026, 12));
        nts.process(society());
        day(LocalDate.of(2026, 12, 20));
        contactable(otto, "otto.la@example.com");
        contactable(tia, "tia.la@example.com");
        remind(flats.get(0));
        remind(flats.get(1));
        notice(otto, "test:sec7:flat", flats.get(0));
        notice(otto, "test:sec7:noflat", null);
        nts.expandOnly(society());
        assertThat(delivery(otto, "DUES_REMINDER", flats.get(0), "EMAIL")).containsEntry("status", "QUEUED");
        assertThat(delivery(otto, NotificationTestTypes.NOTICE, flats.get(0), "EMAIL")).containsEntry("status", "QUEUED");
        assertThat(delivery(otto, NotificationTestTypes.NOTICE, null, "EMAIL")).containsEntry("status", "QUEUED");
        email.reset();
        email.setUp(true);

        endLink(otto, flats.get(0), "2026-12-20");
        nts.sendOnly(society());

        skipped(delivery(otto, "DUES_REMINDER", flats.get(0), "EMAIL"));
        sent(delivery(otto, "DUES_REMINDER", flats.get(1), "EMAIL"));
        sent(delivery(tia, "DUES_REMINDER", flats.get(0), "EMAIL"));
        sent(delivery(otto, NotificationTestTypes.NOTICE, flats.get(0), "EMAIL"));
        sent(delivery(otto, NotificationTestTypes.NOTICE, null, "EMAIL"));
        assertThat(email.callsFor(otto.getId())).extracting(c -> c.type() + "|" + c.body()).filteredOn(s -> s.startsWith("DUES_REMINDER"))
                .singleElement().asString().contains("LA-2").doesNotContain("LA-1");
        assertThat(email.callsFor(tia.getId())).extracting(c -> c.type() + "|" + c.body()).singleElement().asString().contains("LA-1");
        // the attempt of the skipped Delivery holds the reason, no text
        UUID skippedId = (UUID) delivery(otto, "DUES_REMINDER", flats.get(0), "EMAIL").get("id");
        assertThat(nts.attemptsOf(skippedId)).singleElement().satisfies(a -> assertThat(a).containsEntry("result", "NOT_SENT").containsEntry("reason", "NO_LONGER_LINKED"));

        // the log (S-39) shows the Delivery as Skipped with the new reason
        String log = api.get(admin, "/api/v1/notifications?type=DUES_REMINDER&flatId=" + flats.get(0)).andExpect(status().isOk()).andReturn().getResponse()
                .getContentAsString();
        List<String> reasons = JsonPath.read(log, "$.items[?(@.recipientName == 'Otto Seller')].deliveries[?(@.channel == 'EMAIL')].reason");
        assertThat(reasons).containsExactly("NO_LONGER_LINKED");
        List<String> statuses = JsonPath.read(log, "$.items[?(@.recipientName == 'Otto Seller')].deliveries[?(@.channel == 'EMAIL')].status");
        assertThat(statuses).containsExactly("SKIPPED");
    }

    /**
     * R-6a with push and e-mail: Omar owns flats 1 and 2 and gets a reminder for flat 1 with owner figures (Queued); he sells flat 1 and
     * rents it from the buyer (all through the API; flat 2 keeps him Active). His owner-time e-mail is Skipped NO_LONGER_LINKED (he holds
     * a tenant link, the Notification was for the owner). In January, as a tenant, his reminder is made for TENANT and is sent.
     */
    @Test
    void aFormerOwnerNowTenantOfTheSameFlatGetsNoOwnerTimeMailButHisTenantReminder() throws Exception {
        society("LB", 2, "1000.00", LocalDate.of(2026, 11, 30), YearMonth.of(2026, 12), OFF);
        Member omar = BillsApiSupport.person(login, admin, "Omar Owner", Role.OWNER);
        Member nina = BillsApiSupport.person(login, admin, "Nina Buyer", Role.OWNER);
        owns(omar, flats.get(0), "2026-11-30");
        owns(omar, flats.get(1), "2026-11-30");
        day(LocalDate.of(2026, 12, 1));
        run(YearMonth.of(2026, 12));
        nts.process(society());
        day(LocalDate.of(2026, 12, 20));
        contactable(omar, "omar.lb@example.com");
        remind(flats.get(0));
        Map<String, Object> ownerTime = delivery(omar, "DUES_REMINDER", flats.get(0), "EMAIL");
        assertThat(ownerTime).containsEntry("status", "QUEUED");

        endLink(omar, flats.get(0), "2026-12-20");
        owns(nina, flats.get(0), "2026-12-20");
        BillsApiSupport.addTenant(api, admin, flats.get(0), omar, "2026-12-20");
        nts.sendOnly(society());

        assertThat(owner.queryForMap("select status, reason from delivery where id = ?", ownerTime.get("id"))).containsEntry("status", "SKIPPED")
                .containsEntry("reason", "NO_LONGER_LINKED");
        assertThat(email.callsFor(omar.getId())).isEmpty();

        day(LocalDate.of(2027, 1, 1));
        run(YearMonth.of(2027, 1));
        nts.process(society());
        day(LocalDate.of(2027, 1, 20));
        email.reset();
        email.setUp(true);
        remind(flats.get(0));
        nts.processAndSettle(society(), omar.getId());
        Map<String, Object> tenantTime = owner.queryForMap("select d.status, n.audience_relations from delivery d join notification n on n.id = d.notification_id "
                + "where d.recipient_member_id = ? and n.type = 'DUES_REMINDER' and d.channel = 'EMAIL' and d.id <> ?", omar.getId(), ownerTime.get("id"));
        assertThat(tenantTime).containsEntry("status", "SENT").containsEntry("audience_relations", "TENANT");
        assertThat(email.callsFor(omar.getId())).hasSize(1);
    }


    /**
     * The 9-hour window of SEC-7: a bill run at 22:30 makes BILL_ISSUED pushes that quiet hours hold till 07:00. Overnight Otto sells flat
     * 1 (he keeps flat 3, so he stays Active) and Fred, the owner of flat 4, leaves (no link left, so he is no longer Active). At 07:01:
     * Otto's held push of flat 1 is Skipped NO_LONGER_LINKED, his push of flat 3 goes; Fred's is Skipped (E-17, PERSON_NOT_ACTIVE comes
     * first); Pia, still the owner of flat 2, gets hers. No phone of Otto gets the flat 1 text, Fred's phone gets nothing.
     */
    @Test
    void aPushHeldInQuietHoursIsSkippedInTheMorningWhenTheLinkEndedOvernight() throws Exception {
        society("LC", 4, "1000.00", LocalDate.of(2026, 11, 30), YearMonth.of(2026, 12), OFF);
        Member otto = BillsApiSupport.person(login, admin, "Otto Night", Role.OWNER);
        Member pia = BillsApiSupport.person(login, admin, "Pia Stays", Role.OWNER);
        Member fred = BillsApiSupport.person(login, admin, "Fred Leaves", Role.OWNER);
        owns(otto, flats.get(0), "2026-11-30");
        owns(pia, flats.get(1), "2026-11-30");
        owns(otto, flats.get(2), "2026-11-30");
        owns(fred, flats.get(3), "2026-11-30");
        phone(otto);
        phone(pia);
        phone(fred);

        at(LocalDate.of(2026, 12, 1), LocalTime.of(22, 30));
        run(YearMonth.of(2026, 12));
        nts.process(society());
        for (Member m : List.of(otto, pia, fred)) {
            assertThat(owner.queryForList("select d.status from delivery d join notification n on n.id = d.notification_id where d.recipient_member_id = ? "
                    + "and n.type = 'BILL_ISSUED' and d.channel = 'PUSH'", String.class, m.getId())).as("held at night").isNotEmpty().containsOnly("HELD");
        }

        at(LocalDate.of(2026, 12, 1), LocalTime.of(23, 0));
        endLink(otto, flats.get(0), "2026-12-01");
        endLink(fred, flats.get(3), "2026-12-01");
        assertThat(owner.queryForObject("select status from society_member where id = ?", String.class, otto.getId())).isEqualTo("ACTIVE");

        at(LocalDate.of(2026, 12, 2), LocalTime.of(7, 1));
        nts.sendOnly(society());
        skipped(delivery(otto, "BILL_ISSUED", flats.get(0), "PUSH"));
        sent(delivery(otto, "BILL_ISSUED", flats.get(2), "PUSH"));
        sent(delivery(pia, "BILL_ISSUED", flats.get(1), "PUSH"));
        assertThat(delivery(fred, "BILL_ISSUED", flats.get(3), "PUSH")).containsEntry("status", "SKIPPED");
        assertThat(phones.sentTo(otto.getId())).isNotEmpty().allSatisfy(p -> assertThat(p.body()).contains("LC-3").doesNotContain("LC-1"));
        assertThat(phones.sentTo(pia.getId())).isNotEmpty().allSatisfy(p -> assertThat(p.body()).contains("LC-2"));
        assertThat(phones.sentTo(fred.getId())).isEmpty();
    }

    /**
     * The retry window: the first try of Otto's flat 1 reminder e-mail meets a busy provider (Queued for a retry in a minute); Otto sells
     * flat 1 (flat 2 keeps him Active); the retry is Skipped NO_LONGER_LINKED, so the e-mail sender saw exactly one call.
     */
    @Test
    void aRetryAfterATemporaryFailureIsSkippedWhenTheLinkEndedMeanwhile() throws Exception {
        society("LD", 2, "1000.00", LocalDate.of(2026, 11, 30), YearMonth.of(2026, 12), OFF);
        Member otto = BillsApiSupport.person(login, admin, "Otto Retry", Role.OWNER);
        owns(otto, flats.get(0), "2026-11-30");
        owns(otto, flats.get(1), "2026-11-30");
        day(LocalDate.of(2026, 12, 1));
        run(YearMonth.of(2026, 12));
        nts.process(society());
        day(LocalDate.of(2026, 12, 20));
        contactable(otto, "otto.ld@example.com");
        remind(flats.get(0));
        email.reset();
        email.setUp(true);
        email.answer(SendResult.temporary(DeliveryReason.PROVIDER_BUSY));
        nts.sendOnly(society());
        Map<String, Object> mail = delivery(otto, "DUES_REMINDER", flats.get(0), "EMAIL");
        assertThat(mail).containsEntry("status", "QUEUED");
        assertThat(email.callsFor(otto.getId())).hasSize(1);

        endLink(otto, flats.get(0), "2026-12-20");
        clock.advance(Duration.ofMinutes(2));
        relogin();
        nts.sendOnly(society());
        skipped(delivery(otto, "DUES_REMINDER", flats.get(0), "EMAIL"));
        assertThat(email.callsFor(otto.getId())).as("only the first try reached the sender").hasSize(1);
        assertThat(nts.attemptsOf((UUID) mail.get("id"))).extracting(a -> a.get("reason")).containsExactly("PROVIDER_BUSY", "NO_LONGER_LINKED");
    }
}
