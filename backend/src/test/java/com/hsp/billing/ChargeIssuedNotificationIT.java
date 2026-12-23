package com.hsp.billing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.security.Role;
import com.hsp.notification.NotificationTestSupport;
import com.hsp.people.entity.Member;
import com.jayway.jsonpath.JsonPath;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** F-006 US-7: {@code CHARGE_ISSUED}, one per one-time bill, to the owners and tenants who may see it. */
class ChargeIssuedNotificationIT extends ResidentWorldSupport {

    private static final LocalDate TODAY = OneTimeSupport.TODAY;
    private static final LocalDate DUE = OneTimeSupport.DUE;

    @Autowired NotificationTestSupport nts;

    private ChargesApi charges;
    private Member dated;
    private Member undated;
    private Member family;

    private UUID societyId() {
        return admin.society().getId();
    }

    private void world(String wing) throws Exception {
        society(wing, 2, "500.00", TODAY, YearMonth.of(2027, 1), OFF);
        charges = new ChargesApi(mvc);
        flat = flats.get(0);
        dated = BillsApiSupport.person(login, admin, "Dina Dated", Role.OWNER);
        undated = BillsApiSupport.person(login, admin, "Uma Undated", Role.OWNER);
        tenant = BillsApiSupport.person(login, admin, "Tara Tenant", Role.TENANT);
        family = BillsApiSupport.person(login, admin, "Fay Family", Role.FAMILY_MEMBER);
        addOwnerSince(undated, "2026-12-01");
        ownerWithoutDate(undated);
        addOwnerSince(dated, "2026-12-10");
        BillsApiSupport.addTenant(api, admin, flat, tenant, "2026-12-20");
        api.post(admin, "/api/v1/flats/" + flat + "/family", "{\"household\":\"OWNER\",\"person\":" + BillingApi.existing(family.getId()) + ",\"familyRelation\":\"SPOUSE\"}").andExpect(status().isCreated());
    }

    private List<String> bodies(Member m) {
        return nts.inboxOf(m.getId()).stream().filter(i -> "CHARGE_ISSUED".equals(i.get("type"))).map(i -> (String) i.get("body")).toList();
    }

    private int requests(String type) {
        return owner.queryForObject("select count(*) from notification_request where society_id = ? and type = ?", Integer.class, societyId(), type);
    }

    private int all(String table) {
        return owner.queryForObject("select count(*) from " + table + " where society_id = ?", Integer.class, societyId());
    }

    private String billOf(String charge) {
        return owner.queryForObject("select id::text from bill where one_time_charge_id = ?::uuid and flat_id = ?::uuid", String.class, charge, flat);
    }

    private void language(Member m, String code) {
        owner.update("update person set language = ? where id = (select person_id from society_member where id = ?)", code, m.getId());
    }

    /** AC-7.1: once per bill, in the inbox, by push and by e-mail, each in his language. */
    @Test
    void oncePerBill() throws Exception {
        world("NA");
        language(undated, "hi");
        language(tenant, "mr");
        owner.update("update person set email = ?, email_confirmed_at = now() where id = (select person_id from society_member where id = ?)", "f006-" + UUID.randomUUID() + "@example.test", dated.getId());
        String charge = charges.issueId(admin, ChargesApi.fixed("Lift repair", "10000.00", DUE));
        assertThat(requests("CHARGE_ISSUED")).as("one request per bill").isEqualTo(2);
        Map<String, Object> request = owner.queryForMap("select flat_id::text as flat, source_kind, source_id::text as source from notification_request where society_id = ? and request_key = ?", societyId(), "bill:" + billOf(charge));
        assertThat(request).containsEntry("flat", flat).containsEntry("source_kind", "BILL").containsEntry("source", billOf(charge));
        nts.process(societyId());
        nts.process(societyId());
        assertThat(bodies(dated)).containsExactly("New charge for NA-1: Lift repair, ₹10,000.00, due 07-Jan-2027");
        assertThat(bodies(undated)).singleElement().asString().startsWith("फ्लैट NA-1 का नया शुल्क: Lift repair, ₹10,000.00, देय तिथि");
        assertThat(bodies(tenant)).singleElement().asString().startsWith("फ्लॅट NA-1 चे नवीन शुल्क: Lift repair, ₹10,000.00, देय तारीख");
        assertThat(nts.inboxOf(dated.getId()).get(0).get("title")).isEqualTo("New charge for NA-1");
        List<Map<String, Object>> sent = nts.deliveriesOf(dated.getId());
        assertThat(sent).extracting(d -> d.get("channel")).as("besides the inbox item above").containsExactlyInAnyOrder("PUSH", "EMAIL");
        assertThat(sent).filteredOn(d -> "EMAIL".equals(d.get("channel"))).singleElement().satisfies(d -> {
            assertThat(d.get("title")).isEqualTo("New charge for NA-1: Lift repair");
            assertThat((String) d.get("body")).contains("New charge for NA-1: Lift repair, ₹10,000.00, due 07-Jan-2027");
        });
    }

    /** AC-7.2: "Open" leads to the bill, also when it was cancelled in the meantime. */
    @Test
    void openAfterCancel() throws Exception {
        world("NB");
        String bill = billOf(charges.issueId(admin, ChargesApi.fixed("Lift repair", "1000.00", DUE)));
        nts.process(societyId());
        for (String state : List.of("ISSUED", "CANCELLED")) {
            if ("CANCELLED".equals(state)) {
                api.post(admin, "/api/v1/bills/" + bill + "/cancel", "{\"reason\":\"Issued by mistake\",\"version\":0}").andExpect(status().isOk());
            }
            for (Member m : List.of(dated, undated, tenant)) {
                String item = nts.inboxOf(m.getId()).get(0).get("id").toString();
                api.get(as(m), "/api/v1/me/inbox-items/" + item).andExpect(status().isOk()).andExpect(jsonPath("$.source.available").value(true)).andExpect(jsonPath("$.source.kind").value("BILL")).andExpect(jsonPath("$.source.id").value(bill));
                api.get(as(m), "/api/v1/my-bills/" + bill).andExpect(status().isOk()).andExpect(jsonPath("$.status").value(state)).andExpect(jsonPath("$.title").value("Lift repair"));
            }
        }
    }

    @Test
    void cancelSendsNothing() throws Exception {
        world("NC");
        String first = charges.issueId(admin, ChargesApi.fixed("Lift repair", "1000.00", DUE));
        String second = charges.issueId(admin, ChargesApi.fixed("Painting", "1000.00", DUE));
        int requests = all("notification_request");
        api.post(admin, "/api/v1/bills/" + billOf(first) + "/cancel", "{\"reason\":\"Issued by mistake\",\"version\":0}").andExpect(status().isOk());
        api.post(admin, ChargesApi.URL + "/" + second + "/cancel", "{\"reason\":\"Issued by mistake\",\"confirmLiveBills\":2}").andExpect(status().isOk());
        assertThat(all("notification_request")).isEqualTo(requests);
    }

    /** AC-7.3: owner since a date, owner without a date, tenant from move-in; never family, a former owner or a later owner; the society switches apply. */
    @Test
    void recipients() throws Exception {
        world("ND");
        Member former = BillsApiSupport.person(login, admin, "Fred Former", Role.OWNER);
        addOwnerSince(former, "2026-12-01");
        owner.update("update flat_link set moved_out_on = date '2026-12-22', end_reason = 'TRANSFER' where member_id = ?", former.getId());
        Member neighbour = BillsApiSupport.person(login, admin, "Nora Neighbour", Role.OWNER);
        BillsApiSupport.addOwner(api, admin, flats.get(1), neighbour);
        charges.issue(admin, ChargesApi.fixed("Only flat 1", "1000.00", DUE, flat));
        nts.process(societyId());
        for (Member m : List.of(dated, undated, tenant)) {
            assertThat(bodies(m)).as("%s", m.getId()).hasSize(1);
        }
        for (Member m : List.of(family, former, neighbour, admin.member())) {
            assertThat(nts.inboxOf(m.getId())).isEmpty();
            assertThat(nts.deliveriesOf(m.getId())).isEmpty();
        }
        // tenants not included
        owner.update("insert into society_notification_settings (id, society_id, created_at, created_by, updated_at, updated_by, tenants_included) values (?, ?, now(), 'test', now(), 'test', false)", UUID.randomUUID(), societyId());
        charges.issue(admin, ChargesApi.fixed("Second", "10.00", DUE, flat));
        nts.process(societyId());
        assertThat(bodies(tenant)).hasSize(1);
        assertThat(bodies(dated)).hasSize(2);
        // bill and payment notifications to residents are off
        owner.update("update society_notification_settings set tenants_included = true, resident_bill_payment = false where society_id = ?", societyId());
        charges.issue(admin, ChargesApi.fixed("Third", "10.00", DUE, flat));
        nts.process(societyId());
        assertThat(bodies(tenant)).hasSize(1);
        assertThat(bodies(dated)).hasSize(2);
        assertThat(bodies(undated)).hasSize(2);
    }

    /** AC-7.4: a one-time bill gets only CHARGE_ISSUED, a monthly bill only BILL_ISSUED. */
    @Test
    void exactlyOneType() throws Exception {
        world("NE");
        charges.issue(admin, ChargesApi.fixed("Lift repair", "1000.00", DUE));
        assertThat(requests("CHARGE_ISSUED")).isEqualTo(2);
        assertThat(requests("BILL_ISSUED")).isZero();
        day(LocalDate.of(2027, 1, 1));
        run(YearMonth.of(2027, 1));
        assertThat(requests("CHARGE_ISSUED")).isEqualTo(2);
        assertThat(requests("BILL_ISSUED")).isEqualTo(2);
        assertThat(owner.queryForList("select b.kind || ':' || r.type from notification_request r join bill b on b.id = r.source_id where r.society_id = ? order by 1", String.class, societyId()))
                .containsExactly("MONTHLY:BILL_ISSUED", "MONTHLY:BILL_ISSUED", "ONE_TIME:CHARGE_ISSUED", "ONE_TIME:CHARGE_ISSUED");
    }

    /** AC-7.5: nothing after a rollback; one per bill when the same form arrives twice. */
    @Test
    void rollbackAndRepeat() throws Exception {
        world("NF");
        String form = ChargesApi.fixed("Lift repair", "1000.00", DUE);
        String token = charges.token(admin, form);
        String key = UUID.randomUUID().toString();
        // the rollback comes after the requests were written: the audit row of the charge is refused
        String fn = "f006_audit_" + societyId().toString().replace('-', '_');
        owner.execute("create function " + fn + "() returns trigger language plpgsql as $$ begin raise exception 'boom for the test' using errcode = 'P0001'; end $$");
        owner.execute("create trigger " + fn + " before insert on audit_log for each row when (new.society_id = '" + societyId() + "' and new.action = 'ONE_TIME_CHARGE_ISSUED') execute function " + fn + "()");
        try {
            charges.issue(admin, key, form, token).andExpect(status().is5xxServerError());
        } finally {
            owner.execute("drop trigger if exists " + fn + " on audit_log");
            owner.execute("drop function if exists " + fn + "()");
        }
        nts.process(societyId());
        assertThat(all("notification_request")).isZero();
        assertThat(all("inbox_item")).isZero();
        charges.issue(admin, key, form, token).andExpect(status().isCreated());
        charges.issue(admin, key, form, token).andExpect(status().isOk());
        nts.process(societyId());
        assertThat(requests("CHARGE_ISSUED")).isEqualTo(2);
        assertThat(bodies(dated)).hasSize(1);
        assertThat(bodies(tenant)).hasSize(1);
    }

    @Test
    void titleAsTyped() throws Exception {
        world("NG");
        String typed = "<b>Lift</b> & pump {total}";
        charges.issue(admin, ChargesApi.fixed(typed, "1000.00", DUE));
        nts.process(societyId());
        assertThat(bodies(dated)).containsExactly("New charge for NG-1: " + typed + ", ₹1,000.00, due 07-Jan-2027");
        assertThat(nts.deliveriesOf(dated.getId())).filteredOn(d -> "PUSH".equals(d.get("channel"))).singleElement().satisfies(d -> assertThat((String) d.get("body")).contains(typed));
        assertThat((String) JsonPath.read(api.get(as(dated), "/api/v1/me/inbox-items").andReturn().getResponse().getContentAsString(), "$.items[0].bodyStart")).contains(typed);
    }
}
