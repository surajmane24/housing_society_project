package com.hsp.billing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.pdf.PdfText;
import com.hsp.common.security.Role;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.notification.NotificationTestSupport;
import com.hsp.people.entity.Member;
import com.hsp.people.entity.MemberStatus;
import com.jayway.jsonpath.JsonPath;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * Tester, final run of the Phase 1 fix round, B-048 and B-052 together: a flat with six months of bills, one-time charges and random part payments, and readers with
 * random dates. For EVERY bill and EVERY reader the expected answer is worked out here from the tables and the rule of F-005 US-16, not from the application:
 * which bills he sees, which rows of the late fee, that rows and sum are the "Late fee" line, and that no other bill is named anywhere he can look.
 */
class LateFeeReadersTesterIT extends OneTimeSupport {

    @Autowired NotificationTestSupport nts;

    /** @param from null: an owner without a date; {@code ownerRule}: he also sees older bills that are open or were paid since his date */
    private record Reader(String who, Member member, LocalDate from, boolean ownerRule, boolean nothing) {}

    private String flat;

    private String text(LoggedIn who, String path) throws Exception {
        return api.get(who, path).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    }

    private String pdf(LoggedIn who, String path) throws Exception {
        return withoutReceipts(PdfText.of(api.get(who, path).andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray()));
    }

    private static String withoutReceipts(String text) {
        return text.replaceAll("\\s+", " ").replaceAll("R/[0-9]{4}-[0-9]{2}/[0-9]{6}", "receipt");
    }

    /** The rule of F-005 US-16 in SQL, written for this test. */
    private Set<UUID> expected(Reader r) {
        if (r.nothing()) {
            return Set.of();
        }
        String sql = "select b.id from bill b where b.flat_id = ?::uuid and (?::date is null or b.bill_date >= ?::date or (? and ("
                + "exists (select from flat_due d where d.bill_id = b.id and d.voided_at is null and d.outstanding > 0) or exists (select from money_allocation a join payment p on p.id = a.payment_id"
                + " where a.bill_id = b.id and a.released_at is null and p.status = 'RECORDED' and p.received_on >= ?::date))))";
        return Set.copyOf(owner.queryForList(sql, UUID.class, flat, r.from(), r.from(), r.ownerRule(), r.from()));
    }

    private Member person(String name, Role... roles) {
        return login.member(admin.society(), TestLogin.randomMobile(), name, Set.of(roles), MemberStatus.ACTIVE);
    }

    private void owns(Member m, LocalDate since) throws Exception {
        api.post(admin, "/api/v1/flats/" + flat + "/owners", "{\"person\":" + BillingApi.existing(m.getId()) + ",\"ownerSince\":\"" + since + "\",\"flatVersion\":" + api.flatVersion(admin, flat) + "}")
                .andExpect(status().isCreated());
    }

    @Test
    void everyBillForEveryReader() throws Exception {
        for (long seed : new long[] {1, 7}) {
            check(new Random(seed));
        }
    }

    private void check(Random random) throws Exception {
        LocalDate first = LocalDate.of(2026, 7, 1);
        society("LR", 1, "1000.00", first.minusDays(1), YearMonth.from(first), interest("12.00", 0));
        useCharges();
        flat = flats.get(0);
        Member old = person("Olga Owner", Role.OWNER);
        owns(old, LocalDate.of(2020, 1, 1));
        owner.update("update flat_link set moved_in_on = null where member_id = ?", old.getId());

        for (int m = 0; m < 6; m++) {
            LocalDate month = first.plusMonths(m);
            day(month);
            run(YearMonth.from(month));
            day(month.plusDays(3 + random.nextInt(5)));
            if (random.nextInt(3) > 0) {
                charges.issue(admin, ChargesApi.fixed("Levy number " + m, 200 + random.nextInt(300) + ".00", clock.instant().atZone(java.time.ZoneId.of("Asia/Kolkata")).toLocalDate().plusDays(3)));
            }
            if (m > 0 && random.nextInt(4) > 0) {
                day(month.plusDays(12 + random.nextInt(10)));
                pay(flat, 300 + random.nextInt(1500) + ".00", "UPILR" + String.format("%07d", m));
            }
        }
        LocalDate end = first.plusMonths(6);
        day(end);
        run(YearMonth.from(end));

        List<Reader> readers = new ArrayList<>();
        readers.add(new Reader("owner without a date", old, null, false, false));
        for (int i = 0; i < 2; i++) {
            LocalDate since = first.plusDays(20 + random.nextInt(150));
            Member m = person("Nina Owner", Role.OWNER);
            owns(m, since);
            readers.add(new Reader("owner since " + since, m, since, true, false));
        }
        // one tenancy: a tenant, one who is also a committee member, and one with an own date; the date of the tenancy counts for whoever has none
        LocalDate movedIn = first.plusDays(40 + random.nextInt(60));
        LocalDate later = movedIn.plusDays(1 + random.nextInt(60));
        Member tenant = person("Tara Tenant", Role.TENANT);
        Member onCommittee = person("Mina Member", Role.TENANT, Role.COMMITTEE_MEMBER);
        Member joined = person("Jaya Tenant", Role.TENANT);
        api.post(admin, "/api/v1/flats/" + flat + "/tenancy", "{\"tenants\":[" + BillingApi.existing(tenant.getId()) + "," + BillingApi.existing(onCommittee.getId()) + "," + BillingApi.existing(joined.getId())
                + "],\"primaryIndex\":0,\"movedInOn\":\"" + movedIn + "\",\"flatVersion\":" + api.flatVersion(admin, flat) + "}").andExpect(status().isCreated());
        owner.update("update flat_link set moved_in_on = null where member_id = ?", onCommittee.getId());
        owner.update("update flat_link set moved_in_on = ? where member_id = ?", later, joined.getId());
        readers.add(new Reader("tenant since " + movedIn, tenant, movedIn, false, false));
        readers.add(new Reader("tenant on the committee", onCommittee, movedIn, false, false));
        readers.add(new Reader("tenant who joined on " + later, joined, later, false, false));
        nts.process(societyId());
        look(readers);

        // the tenancy is deleted: whoever has no date of his own sees nothing any more (B-048), the one with a date what he saw
        owner.update("update tenancy set deleted_at = now(), deleted_by = 'test' where flat_id = ?::uuid", flat);
        look(List.of(readers.get(0), readers.get(1), new Reader("tenant without any date", onCommittee, null, false, true), readers.get(5)));
        owner.update("update tenancy set deleted_at = null, deleted_by = null where flat_id = ?::uuid", flat);
        // a former tenant, a family member and people of another society
        owner.update("update flat_link set moved_out_on = ?, end_reason = 'MOVED_OUT' where member_id = ?", end, tenant.getId());
        look(List.of(new Reader("former tenant", tenant, null, false, true)));
        LoggedIn family = login.login(person("Fay Family", Role.FAMILY_MEMBER), "WEB");
        LoggedIn elsewhere = login.active(Set.of(Role.SOCIETY_ADMIN, Role.OWNER));
        for (UUID b : owner.queryForList("select id from bill where flat_id = ?::uuid", UUID.class, flat)) {
            for (String end2 : List.of("", "/pdf")) {
                api.get(family, "/api/v1/my-bills/" + b + end2).andExpect(status().isForbidden());
                api.get(elsewhere, "/api/v1/my-bills/" + b + end2).andExpect(status().isNotFound());
                api.get(elsewhere, "/api/v1/bills/" + b + end2).andExpect(status().isNotFound());
            }
        }
    }

    private void look(List<Reader> readers) throws Exception {
        Map<UUID, String> numbers = new LinkedHashMap<>();
        owner.queryForList("select id, bill_number from bill where flat_id = ?::uuid order by number_in_year", flat).forEach(r -> numbers.put((UUID) r.get("id"), (String) r.get("bill_number")));
        int folded = 0;
        for (Reader r : readers) {
            LoggedIn who = login.login(r.member(), "WEB");
            Set<UUID> sees = expected(r);
            StringBuilder all = new StringBuilder();
            String list = text(who, "/api/v1/my-bills?size=100");
            assertThat(JsonPath.<List<String>>read(list, "$.items[*].id")).as(r.who()).containsExactlyInAnyOrderElementsOf(sees.stream().map(UUID::toString).toList());
            all.append(list);
            for (UUID b : numbers.keySet()) {
                String path = "/api/v1/my-bills/" + b;
                if (!sees.contains(b)) {
                    api.get(who, path).andExpect(status().isNotFound());
                    api.get(who, path + "/pdf").andExpect(status().isNotFound());
                    continue;
                }
                String bill = text(who, path);
                String pdf = pdf(who, path + "/pdf");
                all.append(bill).append(pdf);
                List<Map<String, Object>> fees = owner.queryForList("select late_bill_id, amount from bill_late_fee where bill_id = ?", b);
                List<String> rows = new ArrayList<>();
                BigDecimal rest = BigDecimal.ZERO;
                BigDecimal sum = BigDecimal.ZERO;
                for (Map<String, Object> f : fees) {
                    if (sees.contains((UUID) f.get("late_bill_id"))) {
                        rows.add(numbers.get((UUID) f.get("late_bill_id")) + " " + f.get("amount"));
                    } else {
                        rest = rest.add((BigDecimal) f.get("amount"));
                    }
                }
                List<String> shown = new ArrayList<>();
                for (Map<String, Object> item : JsonPath.<List<Map<String, Object>>>read(bill, "$.lateFeeItems")) {
                    shown.add(item.get("billNumber") + " " + item.get("amount"));
                    sum = sum.add(new BigDecimal(item.get("amount").toString()));
                    assertThat(pdf).as(r.who()).contains(item.get("billNumber").toString());
                }
                assertThat(shown).as(r.who() + ", rows of " + numbers.get(b)).containsExactlyInAnyOrderElementsOf(rows);
                Object earlier = JsonPath.read(bill, "$.earlierDuesAmount");
                assertThat(earlier).as(r.who() + ", the sum of " + numbers.get(b)).isEqualTo(rest.signum() == 0 ? null : rest.toPlainString());
                assertThat(pdf.contains("Earlier dues of the flat")).as(r.who() + ", the PDF").isEqualTo(earlier != null);
                List<Object> line = JsonPath.read(bill, "$.lines[?(@.source=='PENALTY')].amount");
                assertThat(line).hasSize(fees.isEmpty() ? 0 : 1);
                if (!fees.isEmpty()) {
                    assertThat(sum.add(rest)).as("the late fee line").isEqualByComparingTo(line.get(0).toString());
                }
                folded += earlier == null ? 0 : 1;
            }
            // every other place that speaks of a bill
            String payments = text(who, "/api/v1/my-payments?size=100");
            all.append(text(who, "/api/v1/my-dues")).append(payments).append(text(who, "/api/v1/me/inbox-items?size=100"));
            for (String p : JsonPath.<List<String>>read(payments, "$.items[*].id")) {
                all.append(text(who, "/api/v1/my-payments/" + p)).append(pdf(who, "/api/v1/my-payments/" + p + "/receipt"));
            }
            nts.deliveriesOf(r.member().getId()).forEach(all::append);
            String words = withoutReceipts(all.toString());
            numbers.forEach((id, number) -> {
                if (!sees.contains(id)) {
                    assertThat(words).as(r.who() + " and the bill " + number).doesNotContain(number).doesNotContain(id.toString());
                }
            });
        }
        if (readers.size() > 4) {
            assertThat(folded).as("this world has bills with earlier dues, else it proves nothing").isGreaterThan(3);
        }
    }
}
