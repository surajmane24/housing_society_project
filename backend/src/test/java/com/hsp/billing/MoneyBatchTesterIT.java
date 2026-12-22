package com.hsp.billing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.money.InrFormat;
import com.hsp.common.security.Role;
import com.hsp.common.tenancy.SocietyContext;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.flat.entity.LinkRelation;
import com.hsp.notification.NotificationTestSupport;
import com.hsp.notification.NotificationTestTypes;
import com.hsp.notification.api.NotificationRequest;
import com.hsp.notification.api.NotificationService;
import com.hsp.notification.api.NotificationService.PreviewRecipient;
import com.hsp.notification.api.RecipientRule;
import com.hsp.notification.api.Source;
import com.hsp.notification.api.SourceKinds;
import com.hsp.notification.api.Value;
import com.hsp.people.entity.Member;
import com.hsp.people.entity.MemberStatus;
import com.jayway.jsonpath.JsonPath;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * TESTER (F-010 BUG-7 re-check): one worker batch with every kind of request the BUG-7 change touches, checked against what each
 * person's own screens show. The batch holds two months of {@code BILL_ISSUED} for three flats, a {@code PAYMENT_RECORDED}, dues
 * reminders of three flats, an overdue reminder and a notice (no audience) of a flat, so {@code BillingNotificationAudience.refineAll}
 * reads six bills, one payment and the viewer links of every candidate at once, and the one-table link reads
 * ({@code FlatRecipients.currentLinks}, {@code FlatBillingFacts.billViewerLinks(Collection)}) answer for all flats together.
 * <ul>
 * <li>Pia is the owner (since 30-Nov) of flat 1 and the tenant (from 10-Dec) of flat 2, and reads Hindi;</li>
 * <li>Raj owns flat 2; Sia owns flat 3 since 15-Dec (the still-open December bill is hers to see, US-15); Tej is the tenant of flat 3 whose link has no own date (the tenancy's
 * 10-Dec counts); Eli's owner link of flat 3 ended on 20-Dec; Fay is family of flat 1;</li>
 * <li>a second society has its own notice pending at the same time.</li>
 * </ul>
 * Every money item a person gets is exactly a bill or payment his own "My bills" / "My payments" opens (and every one it opens for
 * the batch's Sources is there), every reminder carries his own "My dues" total for that flat, each request has the Recipients and
 * relations it has alone (preview), the notice reaches its own Recipients without a money figure, and nothing crosses societies.
 */
@ExtendWith(OutputCaptureExtension.class)
class MoneyBatchTesterIT extends ResidentWorldSupport {

    @Autowired NotificationTestSupport nts;
    @Autowired NotificationService notifications;
    @Autowired TransactionTemplate tx;

    private UUID society() {
        return admin.society().getId();
    }

    private void owns(Member m, String flatId, String since) throws Exception {
        flat = flatId;
        addOwnerSince(m, since);
    }

    private String myTotal(Member m, String flatId) throws Exception {
        String json = api.get(as(m), "/api/v1/my-dues").andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        List<Object> t = JsonPath.read(json, "$.flats[?(@.flatId == '" + flatId + "')].totalDues");
        assertThat(t).as("my-dues of " + m.getId() + " for " + flatId).hasSize(1);
        return InrFormat.format(new BigDecimal(t.get(0).toString()));
    }

    private boolean opens(Member m, String path) throws Exception {
        return api.get(as(m), path).andReturn().getResponse().getStatus() == 200;
    }

    private List<Map<String, Object>> items(Member m, String type, String sourceId) {
        return owner.queryForList("select title, body, audience_relations, flat_id::text as flat from inbox_item where recipient_member_id = ? and type = ? and source_id = ?::uuid",
                m.getId(), type, sourceId);
    }

    private String body(Member m, String requestKey) {
        return owner.queryForObject("select i.body from inbox_item i join notification n on n.id = i.notification_id join notification_request q on q.id = n.request_id "
                + "where i.recipient_member_id = ? and q.request_key = ? and q.society_id = ?", String.class, m.getId(), requestKey, society());
    }

    @Test
    void oneMixedBatchGivesEachPersonExactlyHisOwnBillsPaymentsFiguresAndLanguage(CapturedOutput output) throws Exception {
        society("MB", 3, "1000.00", LocalDate.of(2026, 11, 30), YearMonth.of(2026, 12), OFF);
        String f1 = flats.get(0);
        String f2 = flats.get(1);
        String f3 = flats.get(2);
        Member pia = login.member(admin.society(), TestLogin.randomMobile(), "Pia OwnerTenant", Set.of(Role.OWNER, Role.TENANT), MemberStatus.ACTIVE);
        Member raj = BillsApiSupport.person(login, admin, "Raj Owner", Role.OWNER);
        Member sia = BillsApiSupport.person(login, admin, "Sia Owner", Role.OWNER);
        Member tej = BillsApiSupport.person(login, admin, "Tej Tenant", Role.TENANT);
        Member eli = BillsApiSupport.person(login, admin, "Eli Ended", Role.OWNER);
        Member fay = BillsApiSupport.person(login, admin, "Fay Family", Role.FAMILY_MEMBER);
        owns(pia, f1, "2026-11-30");
        owns(raj, f2, "2026-11-30");
        owns(eli, f3, "2026-11-30");
        api.post(admin, "/api/v1/flats/" + f1 + "/family", "{\"household\":\"OWNER\",\"person\":" + BillingApi.existing(fay.getId()) + ",\"familyRelation\":\"SPOUSE\"}")
                .andExpect(status().isCreated());
        api.put(admin, "/api/v1/opening-balances", OpeningBalancesIT.body("2026-11-30", null, OpeningBalancesIT.row(f1, "500.00", null, null),
                OpeningBalancesIT.row(f2, "700.00", null, null))).andExpect(status().isOk());
        day(LocalDate.of(2026, 12, 1));
        run(YearMonth.of(2026, 12)); // three December BILL_ISSUED requests stay PENDING: they join the batch
        day(LocalDate.of(2026, 12, 10));
        BillsApiSupport.addTenant(api, admin, f2, pia, "2026-12-10");
        BillsApiSupport.addTenant(api, admin, f3, tej, "2026-12-10");
        owner.update("update flat_link set moved_in_on = null where member_id = ? and flat_id = ?::uuid", tej.getId(), f3); // the tenancy's date counts
        day(LocalDate.of(2026, 12, 15));
        owns(sia, f3, "2026-12-15");
        owner.update("update flat_link set moved_out_on = date '2026-12-20', end_reason = 'TRANSFER' where member_id = ? and flat_id = ?::uuid", eli.getId(), f3);
        day(LocalDate.of(2027, 1, 1));
        run(YearMonth.of(2027, 1));
        day(LocalDate.of(2027, 1, 5));
        String payment = pay(f2, "1234.00", "UPI00MBT01");
        day(LocalDate.of(2027, 1, 20));
        owner.update("update person set language = 'hi' where id = (select person_id from society_member where id = ?)", pia.getId());

        Map<String, NotificationRequest> mine = new LinkedHashMap<>();
        for (String f : List.of(f1, f2, f3)) {
            mine.put("mbt:rem:" + f, NotificationRequest.of("DUES_REMINDER").key("mbt:rem:" + f).flat(UUID.fromString(f)).source(Source.of(SourceKinds.FLAT_DUES, UUID.fromString(f)))
                    .recipients(RecipientRule.flatResidents(UUID.fromString(f), LinkRelation.OWNER, LinkRelation.TENANT, LinkRelation.FAMILY))
                    .value("society", Value.text("MB Society")).build());
        }
        mine.put("mbt:over:" + f2, NotificationRequest.of("DUES_OVERDUE").key("mbt:over:" + f2).flat(UUID.fromString(f2)).source(Source.of(SourceKinds.FLAT_DUES, UUID.fromString(f2)))
                .recipients(RecipientRule.flatResidents(UUID.fromString(f2), LinkRelation.OWNER, LinkRelation.TENANT)).value("society", Value.text("MB Society")).build());
        mine.put("mbt:notice:" + f1, NotificationRequest.of(NotificationTestTypes.NOTICE).key("mbt:notice:" + f1).flat(UUID.fromString(f1))
                .recipients(RecipientRule.flatResidents(UUID.fromString(f1), LinkRelation.OWNER, LinkRelation.TENANT, LinkRelation.FAMILY))
                .value("flat", Value.text("MB lift notice")).value("amount", Value.omit()).value("when", Value.omit()).value("month", Value.omit())
                .value("note", Value.omit()).value("kind", Value.omit()).build());
        // what each of these requests gets alone (single-request preview path), before anything is processed
        Map<String, Map<UUID, String>> alone = new HashMap<>();
        SocietyContext.runAs(society(), () -> tx.execute(st -> {
            mine.forEach((k, req) -> alone.put(k, notifications.preview(req).stream().collect(Collectors.toMap(PreviewRecipient::memberId,
                    x -> new TreeSet<>(x.relations().stream().map(Enum::name).toList()).toString()))));
            mine.values().forEach(notifications::request);
            return null;
        }));
        // a second society's notice waits at the same time
        LoggedIn other = login.active(Set.of(Role.SOCIETY_ADMIN));
        String otherFlat = api.flat(other, api.wing(other, "OZ"), "9");
        Member olu = login.member(other.society(), TestLogin.randomMobile(), "Olu Other", Set.of(Role.OWNER), MemberStatus.ACTIVE);
        api.post(other, "/api/v1/flats/" + otherFlat + "/owners", "{\"person\":" + BillingApi.existing(olu.getId()) + ",\"ownerSince\":\"2026-01-01\",\"flatVersion\":"
                + api.flatVersion(other, otherFlat) + "}").andExpect(status().isCreated());
        SocietyContext.runAs(other.society().getId(), () -> tx.execute(st -> notifications.request(NotificationRequest.of(NotificationTestTypes.NOTICE).key("mbt:other")
                .flat(UUID.fromString(otherFlat)).recipients(RecipientRule.flatResidents(UUID.fromString(otherFlat), LinkRelation.OWNER))
                .value("flat", Value.text("OZ only")).value("amount", Value.omit()).value("when", Value.omit()).value("month", Value.omit())
                .value("note", Value.omit()).value("kind", Value.omit()).build())));

        assertThat(owner.queryForObject("select count(*) from notification_request where society_id = ? and status = 'PENDING'", Integer.class, society()))
                .as("6 BILL_ISSUED + 1 PAYMENT_RECORDED + 5 of mine wait for one batch").isEqualTo(12);
        nts.expandOnly(society());
        assertThat(output.getAll()).doesNotContain("processing them one by one");
        assertThat(owner.queryForObject("select count(*) from notification_request where society_id = ? and status <> 'DONE'", Integer.class, society())).isZero();
        assertThat(owner.queryForObject("select status from notification_request where society_id = ? and request_key = 'mbt:other'", String.class, other.society().getId()))
                .as("the other society's request is not part of this batch").isEqualTo("PENDING");

        // Recipients and relations per own request = alone
        for (String k : mine.keySet()) {
            Map<UUID, String> rows = new HashMap<>();
            owner.queryForList("select n.recipient_member_id, n.audience_relations, n.flat_id::text as flat from notification n join notification_request q on q.id = n.request_id "
                    + "where q.society_id = ? and q.request_key = ?", society(), k).forEach(row -> {
                        assertThat(row.get("flat")).isEqualTo(mine.get(k).flatId().toString());
                        rows.put((UUID) row.get("recipient_member_id"), "[" + String.valueOf(row.get("audience_relations")).replace(",", ", ") + "]");
                    });
            if (!k.startsWith("mbt:notice")) {
                assertThat(rows).as(k).isEqualTo(alone.get(k));
            } else {
                assertThat(rows.keySet()).as(k).isEqualTo(alone.get(k).keySet());
            }
        }
        assertThat(alone.get("mbt:rem:" + f1)).containsOnlyKeys(pia.getId());
        assertThat(alone.get("mbt:rem:" + f2)).containsOnlyKeys(raj.getId(), pia.getId()).containsEntry(pia.getId(), "[TENANT]");
        assertThat(alone.get("mbt:rem:" + f3)).containsOnlyKeys(sia.getId(), tej.getId());
        assertThat(alone.get("mbt:notice:" + f1)).containsOnlyKeys(pia.getId(), fay.getId());

        // money items: exactly the bills and the payment each person's own screens open, with the relation of that flat
        List<String> bills = List.of(billId(f1, YearMonth.of(2026, 12)), billId(f2, YearMonth.of(2026, 12)), billId(f3, YearMonth.of(2026, 12)),
                billId(f1, YearMonth.of(2027, 1)), billId(f2, YearMonth.of(2027, 1)), billId(f3, YearMonth.of(2027, 1)));
        Map<String, String> flatOfBill = Map.of(bills.get(0), f1, bills.get(1), f2, bills.get(2), f3, bills.get(3), f1, bills.get(4), f2, bills.get(5), f3);
        int moneyItems = 0;
        for (Member m : List.of(pia, raj, sia, tej, eli, fay)) {
            for (String b : bills) {
                boolean sees = opens(m, "/api/v1/my-bills/" + b);
                List<Map<String, Object>> got = items(m, "BILL_ISSUED", b);
                assertThat(got).as(m.getId() + " bill " + b).hasSize(sees ? 1 : 0);
                got.forEach(i -> assertThat(i.get("flat")).isEqualTo(flatOfBill.get(b)));
                moneyItems += got.size();
            }
            boolean seesPayment = opens(m, "/api/v1/my-payments/" + payment);
            assertThat(items(m, "PAYMENT_RECORDED", payment)).as(m.getId() + " payment").hasSize(seesPayment ? 1 : 0);
            moneyItems += seesPayment ? 1 : 0;
        }
        // the cases the link reads must answer like before
        assertThat(items(pia, "BILL_ISSUED", bills.get(1))).as("Pia is tenant of flat 2 only from 10-Dec: not its December bill").isEmpty();
        assertThat(items(pia, "BILL_ISSUED", bills.get(4))).extracting(i -> i.get("audience_relations")).containsExactly("TENANT");
        assertThat(items(pia, "BILL_ISSUED", bills.get(0))).extracting(i -> i.get("audience_relations")).containsExactly("OWNER");
        assertThat(items(pia, "PAYMENT_RECORDED", payment)).extracting(i -> i.get("audience_relations")).containsExactly("TENANT");
        assertThat(items(sia, "BILL_ISSUED", bills.get(2))).as("Sia owns flat 3 since 15-Dec: the still-open December bill is hers to see (US-15)").hasSize(1);
        assertThat(items(sia, "BILL_ISSUED", bills.get(5))).hasSize(1);
        assertThat(items(tej, "BILL_ISSUED", bills.get(5))).as("the tenancy's date counts").hasSize(1);
        assertThat(items(tej, "BILL_ISSUED", bills.get(2))).isEmpty();
        assertThat(nts.inboxOf(eli.getId())).as("ended link: nothing").isEmpty();
        assertThat(moneyItems).as("pia 3 bills + payment, raj 2 bills + payment, sia 2, tej 1").isEqualTo(10);

        // figures: each reminder carries the person's own "My dues" total for that flat; Pia's in Hindi
        String piaF1 = myTotal(pia, f1);
        String piaF2 = myTotal(pia, f2);
        String rajF2 = myTotal(raj, f2);
        assertThat(piaF2).isNotEqualTo(rajF2);
        assertThat(body(pia, "mbt:rem:" + f1)).contains(piaF1).matches("(?s).*[\\u0900-\\u097F].*");
        assertThat(body(pia, "mbt:rem:" + f2)).contains(piaF2).doesNotContain(rajF2).matches("(?s).*[\\u0900-\\u097F].*");
        assertThat(body(raj, "mbt:rem:" + f2)).contains("are " + rajF2 + ".").doesNotContain(piaF2).doesNotContain("700.00");
        assertThat(body(sia, "mbt:rem:" + f3)).contains("are " + myTotal(sia, f3) + ".");
        assertThat(body(tej, "mbt:rem:" + f3)).contains("are " + myTotal(tej, f3) + ".");
        assertThat(body(raj, "mbt:over:" + f2)).doesNotContain(piaF2);
        // the notice: its own Recipients, its own Value, never a money figure
        for (Member m : List.of(pia, fay)) {
            Map<String, Object> n = owner.queryForMap("select i.title, i.body from inbox_item i where i.recipient_member_id = ? and i.type = ?", m.getId(), NotificationTestTypes.NOTICE);
            assertThat(n.get("title") + " " + n.get("body")).contains("MB lift notice").doesNotContain("₹").doesNotContain("OZ only");
        }
        assertThat(nts.inboxOf(fay.getId())).as("family: the notice only").hasSize(1);

        // the second society: its own batch, its own person and text only
        nts.expandOnly(other.society().getId());
        assertThat(nts.inboxOf(olu.getId())).singleElement().satisfies(i -> assertThat(i.get("title").toString()).contains("OZ only"));
        assertThat(owner.queryForObject("select count(*) from inbox_item where society_id = ? and recipient_member_id <> ?", Integer.class, other.society().getId(), olu.getId()))
                .isZero();
        assertThat(owner.queryForObject("select count(*) from inbox_item where society_id = ? and (title like '%OZ only%' or body like '%OZ only%')", Integer.class, society()))
                .isZero();
    }
}
