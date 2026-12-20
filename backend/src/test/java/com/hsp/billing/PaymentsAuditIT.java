package com.hsp.billing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.security.Role;
import com.hsp.common.testsupport.AbstractIntegrationTest;
import com.hsp.common.testsupport.OwnerJdbc;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

/** F-005 AC-3.3, 5.1, 18.4 (BR-17): every money action writes one audit row with what the committee needs and never the payer or a reference. */
class PaymentsAuditIT extends AbstractIntegrationTest {

    @Autowired MockMvc mvc;
    @Autowired TestLogin login;
    final JdbcTemplate owner = OwnerJdbc.template();

    @Test
    void recordAndReverseWriteOneRowEachWithoutPersonalData() throws Exception {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        PaymentsApi api = new PaymentsApi(mvc);
        String flat = api.flat(admin, api.wing(admin, "AU"), "1");
        String id = PaymentsApi.read(api.pay(admin, PaymentsApi.form(flat, "123.45", "UPI", LocalDate.now(), "AUDITREF9988", null, null, null, "Zubin Mehta", "private remark")).andExpect(status().isCreated()), "$.payment.id");
        api.post(admin, "/api/v1/payments/" + id + "/reverse", "{\"kind\":\"PAYMENT_FAILED\",\"reason\":\"Payment failed\",\"version\":0}").andExpect(status().isOk());
        // a refused try writes nothing
        api.pay(admin, PaymentsApi.form(flat, "0.00", "UPI", LocalDate.now(), "AUDITREF9977", null, null, null, "Zubin Mehta", null)).andExpect(status().isBadRequest());
        List<Map<String, Object>> rows = owner.queryForList("select action, target_type, target_id, detail::text as detail, actor from audit_log where society_id = ? and action like 'PAYMENT_%' order by occurred_at, id",
                admin.society().getId());
        assertThat(rows).extracting(r -> r.get("action")).containsExactly("PAYMENT_RECORDED", "PAYMENT_REVERSED");
        String recorded = (String) rows.get(0).get("detail");
        assertThat(recorded).contains("R/").contains("AU-1").contains("123.45").contains("UPI").contains(LocalDate.now().toString());
        String reversed = (String) rows.get(1).get("detail");
        assertThat(reversed).contains("PAYMENT_FAILED").contains("Payment failed");
        for (Map<String, Object> r : rows) {
            String all = r.get("detail") + " " + r.get("actor");
            assertThat(all).doesNotContain("Zubin").doesNotContain("AUDITREF9988").doesNotContain("private remark").doesNotContain("+91");
            assertThat(r.get("target_type")).isEqualTo("payment");
            assertThat(r.get("target_id").toString()).isEqualTo(id);
        }
    }
}
