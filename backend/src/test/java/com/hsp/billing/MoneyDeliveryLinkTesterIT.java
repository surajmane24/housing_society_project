package com.hsp.billing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.security.Role;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.notification.NotificationTestSupport;
import com.hsp.notification.PushTest;
import com.hsp.notification.RecordingSender;
import com.hsp.notification.delivery.RecordingPushSender;
import com.hsp.people.entity.Member;
import com.jayway.jsonpath.JsonPath;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.MediaType;

/**
 * TESTER (F-010 T-END re-check, SEC-7): cases the developer's {@code MoneyDeliveryLinkIT} does not hold. (1) Two co-owners of one flat get
 * the same money type (PAYMENT_RECORDED, not a reminder) on push and e-mail; one of them sells (he keeps another flat, so he stays
 * Active): both his Channels are Skipped NO_LONGER_LINKED in the same sending round in which the other co-owner gets both of hers.
 * (2) An owner who sells and buys the flat back before the sending round holds a current owner link again, so his Queued reminder is
 * sent, the same answer the inbox gives (the rule is "a current link of a stored relation", not "the link the Notification was made
 * with").
 */
@PushTest
class MoneyDeliveryLinkTesterIT extends ResidentWorldSupport {

    @Autowired NotificationTestSupport nts;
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

    private void endLink(Member m, String flatId, String date) throws Exception {
        String details = api.get(admin, "/api/v1/flats/" + flatId).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        List<String> links = JsonPath.read(details, "$..members[?(@.memberId == '" + m.getId() + "')].linkId");
        List<Object> versions = JsonPath.read(details, "$..members[?(@.memberId == '" + m.getId() + "')].version");
        assertThat(links).as("one current link of " + m.getId()).hasSize(1);
        api.post(admin, "/api/v1/flats/" + flatId + "/links/" + links.get(0) + "/end", "{\"date\":\"" + date + "\",\"version\":" + versions.get(0) + "}")
                .andExpect(status().isOk());
    }

    /** Every Delivery of this member, type and flat: channel → status/reason. */
    private List<Map<String, Object>> deliveries(Member m, String type, String flatId) {
        return owner.queryForList("select d.channel, d.status, d.reason from delivery d join notification n on n.id = d.notification_id "
                + "where d.recipient_member_id = ? and n.type = ? and n.flat_id = ?::uuid order by d.channel", m.getId(), type, flatId);
    }

    @Test
    void coOwnersOfOneFlat_theSellerIsSkippedOnPushAndEmail_theOtherCoOwnerGetsBothInTheSameRound() throws Exception {
        society("QA", 2, "1000.00", LocalDate.of(2026, 11, 30), YearMonth.of(2026, 12), OFF);
        Member ann = BillsApiSupport.person(login, admin, "Ann CoOwner", Role.OWNER);
        Member ben = BillsApiSupport.person(login, admin, "Ben CoOwner", Role.OWNER);
        owns(ann, flats.get(0), "2026-11-30");
        owns(ben, flats.get(0), "2026-11-30");
        owns(ben, flats.get(1), "2026-11-30");
        day(LocalDate.of(2026, 12, 1));
        run(YearMonth.of(2026, 12));
        nts.process(society());
        day(LocalDate.of(2026, 12, 10));
        contactable(ann, "ann.qa@example.com");
        contactable(ben, "ben.qa@example.com");
        phone(ann);
        phone(ben);
        phones.reset();
        email.reset();
        email.setUp(true);

        pay(flats.get(0), "500.00", "UPIQA00001");
        nts.expandOnly(society());
        for (Member m : List.of(ann, ben)) {
            assertThat(deliveries(m, "PAYMENT_RECORDED", flats.get(0))).as(m.getId().toString()).extracting(d -> d.get("channel") + ":" + d.get("status"))
                    .containsExactlyInAnyOrder("EMAIL:QUEUED", "PUSH:QUEUED");
        }

        endLink(ben, flats.get(0), "2026-12-10");
        assertThat(owner.queryForObject("select status from society_member where id = ?", String.class, ben.getId())).as("flat 2 keeps Ben Active")
                .isEqualTo("ACTIVE");
        nts.sendOnly(society());

        assertThat(deliveries(ben, "PAYMENT_RECORDED", flats.get(0))).extracting(d -> d.get("channel") + ":" + d.get("status") + ":" + d.get("reason"))
                .containsExactlyInAnyOrder("EMAIL:SKIPPED:NO_LONGER_LINKED", "PUSH:SKIPPED:NO_LONGER_LINKED");
        assertThat(deliveries(ann, "PAYMENT_RECORDED", flats.get(0))).extracting(d -> d.get("channel") + ":" + d.get("status"))
                .containsExactlyInAnyOrder("EMAIL:SENT", "PUSH:SENT");
        assertThat(email.callsFor(ben.getId())).as("nothing about flat 1 reached Ben's e-mail").isEmpty();
        assertThat(phones.sentTo(ben.getId())).as("nothing about flat 1 reached Ben's phone").isEmpty();
        assertThat(email.callsFor(ann.getId())).hasSize(1);
        assertThat(phones.sentTo(ann.getId())).hasSize(1);
    }

    @Test
    void anOwnerWhoSellsAndBuysTheFlatBackBeforeTheSendGetsHisQueuedReminder() throws Exception {
        society("QB", 2, "1000.00", LocalDate.of(2026, 11, 30), YearMonth.of(2026, 12), OFF);
        Member otto = BillsApiSupport.person(login, admin, "Otto Back", Role.OWNER);
        owns(otto, flats.get(0), "2026-11-30");
        owns(otto, flats.get(1), "2026-11-30");
        day(LocalDate.of(2026, 12, 1));
        run(YearMonth.of(2026, 12));
        nts.process(society());
        day(LocalDate.of(2026, 12, 20));
        contactable(otto, "otto.qb@example.com");
        api.post(admin, "/api/v1/flat-accounts/" + flats.get(0) + "/reminder", "{\"requestKey\":\"" + UUID.randomUUID() + "\"}").andExpect(status().isOk());
        assertThat(deliveries(otto, "DUES_REMINDER", flats.get(0))).extracting(d -> d.get("channel") + ":" + d.get("status")).contains("EMAIL:QUEUED");
        email.reset();
        email.setUp(true);

        endLink(otto, flats.get(0), "2026-12-20");
        day(LocalDate.of(2026, 12, 21));
        owns(otto, flats.get(0), "2026-12-21");
        nts.sendOnly(society());

        assertThat(deliveries(otto, "DUES_REMINDER", flats.get(0))).extracting(d -> d.get("channel") + ":" + d.get("status") + ":" + d.get("reason"))
                .as("e-mail Sent; no Delivery of his is NO_LONGER_LINKED (the push had no phone from the start)").contains("EMAIL:SENT:null")
                .noneMatch(s -> s.endsWith("NO_LONGER_LINKED"));
        assertThat(email.callsFor(otto.getId())).singleElement().satisfies(c -> assertThat(c.body()).contains("QB-1"));
    }
}
