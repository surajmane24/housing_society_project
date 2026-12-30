package com.hsp.billing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.billing.service.BillingSourceAccess;
import com.hsp.common.security.Role;
import com.hsp.common.tenancy.SocietyContext;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.flat.entity.LinkRelation;
import com.hsp.notification.NotificationTestSupport;
import com.hsp.notification.api.NotificationRequest;
import com.hsp.notification.api.NotificationService;
import com.hsp.notification.api.RecipientRule;
import com.hsp.notification.api.Source;
import com.hsp.notification.api.SourceKinds;
import com.hsp.notification.api.Value;
import com.hsp.people.entity.Member;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * B-048 (AC-B048.1, .2): a tenant's link without a date of its own, whose tenancy was deleted, gives nothing on every way that reads bills
 * and payments, and disturbs nobody else of the flat. Everybody with a normal link sees what he saw before.
 */
class LinkWithoutDateIT extends ResidentWorldSupport {

    private static final YearMonth JAN = YearMonth.of(2027, 1);
    private static final YearMonth FEB = YearMonth.of(2027, 2);

    @Autowired NotificationService notifications;
    @Autowired NotificationTestSupport nts;
    @Autowired BillingSourceAccess sourceAccess;
    @Autowired TransactionTemplate tx;

    private void theTenancyIsDeletedAndTheLinkHasNoDate() {
        owner.update("update flat_link set moved_in_on = null where member_id = ?", tenant.getId());
        owner.update("update tenancy set deleted_at = now(), deleted_by = 'test' where flat_id = ?::uuid", flat);
    }

    private void remind(String key) {
        UUID f = UUID.fromString(flat);
        SocietyContext.runAs(admin.society().getId(), () -> tx.execute(s -> notifications.request(NotificationRequest.of("DUES_REMINDER").key(key).flat(f)
                .source(Source.of(SourceKinds.FLAT_DUES, f)).recipients(RecipientRule.flatResidents(f, LinkRelation.OWNER, LinkRelation.TENANT))
                .value("society", Value.text("Green Park")).build())));
        nts.process(admin.society().getId());
    }

    private int reminders(Member m) {
        return (int) nts.inboxOf(m.getId()).stream().filter(i -> "DUES_REMINDER".equals(i.get("type"))).count();
    }

    private boolean opens(Member m, String kind, String id) {
        return SocietyContext.runAs(admin.society().getId(), () -> sourceAccess.available(m.getId(), Source.of(kind, UUID.fromString(id))));
    }

    @Test
    void nothingOnEveryWay() throws Exception {
        residentWorld("LD");
        String jan = billId(flat, JAN);
        String feb = billId(flat, FEB);
        remind("t:before");
        assertThat(reminders(tenant)).as("with his tenancy he is reminded").isEqualTo(1);
        theTenancyIsDeletedAndTheLinkHasNoDate();

        LoggedIn t = as(tenant);
        api.get(t, "/api/v1/my-bills").andExpect(status().isOk()).andExpect(jsonPath("$.totalItems").value(0)).andExpect(jsonPath("$.flats.length()").value(0));
        api.get(t, "/api/v1/my-bills?flatId=" + flat).andExpect(status().isOk()).andExpect(jsonPath("$.totalItems").value(0)).andExpect(jsonPath("$.flats.length()").value(0));
        for (String b : List.of(jan, feb)) {
            api.get(t, "/api/v1/my-bills/" + b).andExpect(status().isNotFound());
            api.get(t, "/api/v1/my-bills/" + b + "/pdf").andExpect(status().isNotFound());
        }
        api.get(t, "/api/v1/my-dues").andExpect(status().isOk()).andExpect(jsonPath("$.flats.length()").value(0));
        api.get(t, "/api/v1/my-payments").andExpect(status().isOk()).andExpect(jsonPath("$.totalItems").value(0)).andExpect(jsonPath("$.flats.length()").value(0));
        for (String p : List.of(payA, payD)) {
            api.get(t, "/api/v1/my-payments/" + p).andExpect(status().isNotFound());
            api.get(t, "/api/v1/my-payments/" + p + "/receipt").andExpect(status().isNotFound());
        }
        // an older message leads nowhere any more, and there is no new one; the owner of the same flat gets his
        assertThat(opens(tenant, SourceKinds.BILL, feb)).isFalse();
        assertThat(opens(tenant, SourceKinds.PAYMENT, payD)).isFalse();
        assertThat(opens(tenant, SourceKinds.FLAT_DUES, flat)).isFalse();
        remind("t:after");
        assertThat(reminders(tenant)).isEqualTo(1);
        assertThat(reminders(newOwner)).isEqualTo(2);
    }

    /** Owner with and without a date, tenant with a date of his own and with that of his tenancy, former tenant, family, another flat, committee, another society. */
    @Test
    void everybodyElseSeesWhatHeSaw() throws Exception {
        residentWorld("LE");
        Member old = BillsApiSupport.person(login, admin, "Olga Owner", Role.OWNER);
        addOwnerSince(old, "2020-01-01");
        owner.update("update flat_link set moved_in_on = null where member_id = ?", old.getId());
        Member stranger = BillsApiSupport.person(login, admin, "Stan Stranger", Role.OWNER);
        LoggedIn elsewhere = login.active(java.util.Set.of(Role.SOCIETY_ADMIN));
        Map<Member, Integer> bills = Map.of(old, 3, newOwner, 2, tenant, 1, stranger, 0);
        for (var e : bills.entrySet()) {
            api.get(as(e.getKey()), "/api/v1/my-bills").andExpect(status().isOk()).andExpect(jsonPath("$.totalItems").value(e.getValue()));
        }
        owner.update("update flat_link set moved_in_on = null where member_id = ?", tenant.getId());
        api.get(as(tenant), "/api/v1/my-bills").andExpect(jsonPath("$.totalItems").value(1)); // the date of his tenancy
        String feb = billId(flat, FEB);
        api.get(as(tenant), "/api/v1/my-bills/" + feb).andExpect(status().isOk());
        api.get(as(tenant), "/api/v1/my-bills/" + billId(flat, JAN)).andExpect(status().isNotFound());

        theTenancyIsDeletedAndTheLinkHasNoDate();
        for (Member m : List.of(old, newOwner)) {
            api.get(as(m), "/api/v1/my-bills").andExpect(jsonPath("$.totalItems").value(bills.get(m)));
        }
        api.get(admin, "/api/v1/bills/" + feb).andExpect(status().isOk());
        api.get(elsewhere, "/api/v1/bills/" + feb).andExpect(status().isNotFound());
        // a former tenant and a family member
        owner.update("update tenancy set deleted_at = null, deleted_by = null where flat_id = ?::uuid", flat);
        owner.update("update flat_link set moved_in_on = date '2027-01-15', moved_out_on = date '2027-02-01', end_reason = 'MOVED_OUT' where member_id = ?", tenant.getId());
        api.get(as(tenant), "/api/v1/my-bills/" + feb).andExpect(status().isNotFound());
        Member family = BillsApiSupport.person(login, admin, "Fay Family", Role.FAMILY_MEMBER);
        api.get(as(family), "/api/v1/my-bills/" + feb).andExpect(status().isForbidden());
    }
}
