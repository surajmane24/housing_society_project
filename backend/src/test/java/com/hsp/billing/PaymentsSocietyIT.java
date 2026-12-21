package com.hsp.billing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.security.Role;
import com.hsp.common.testsupport.AbstractIntegrationTest;
import com.hsp.common.testsupport.OwnerJdbc;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

/** F-005 AC-18.2: another society's flat, payment and account are not found, listed or changed; nothing is saved. */
class PaymentsSocietyIT extends AbstractIntegrationTest {

    @Autowired MockMvc mvc;
    @Autowired TestLogin login;
    final JdbcTemplate owner = OwnerJdbc.template();

    @Test
    void anotherSocietysIdsAreNotFound() throws Exception {
        LoggedIn a = login.active(Set.of(Role.SOCIETY_ADMIN));
        LoggedIn b = login.active(Set.of(Role.SOCIETY_ADMIN));
        PaymentsApi api = new PaymentsApi(mvc);
        String flatA = api.flat(a, api.wing(a, "SA"), "1");
        String flatB = api.flat(b, api.wing(b, "SB"), "1");
        String paymentB = api.paymentId(b, flatB, "100.00", "SOCIETYB0001");
        api.get(a, "/api/v1/flat-accounts/" + flatB).andExpect(status().isNotFound());
        api.get(a, "/api/v1/payments/" + paymentB).andExpect(status().isNotFound());
        api.post(a, "/api/v1/payments/" + paymentB + "/reverse", "{\"kind\":\"PAYMENT_FAILED\",\"reason\":\"Not mine\",\"version\":0}").andExpect(status().isNotFound());
        api.post(a, "/api/v1/payments/preview", "{\"flatId\":\"" + flatB + "\",\"amount\":\"10.00\"}").andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors[0].field").value("flatId"));
        api.pay(a, PaymentsApi.upi(flatB, "10.00", "SOCIETYA0001")).andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors[0].field").value("flatId"));
        api.get(a, "/api/v1/payments?flatId=" + flatB).andExpect(status().isOk()).andExpect(jsonPath("$.totalItems").value(0));
        api.get(a, "/api/v1/payments").andExpect(jsonPath("$.totalItems").value(0));
        // the same reference in two societies is no duplicate
        api.pay(a, PaymentsApi.upi(flatA, "10.00", "SOCIETYB0001")).andExpect(status().isCreated());
        assertThat(owner.queryForObject("select status from payment where id = ?::uuid", String.class, paymentB)).isEqualTo("RECORDED");
        assertThat(owner.queryForObject("select count(*) from payment where society_id = ?", Integer.class, b.society().getId())).isEqualTo(1);
        assertThat(api.get(b, "/api/v1/payments/" + paymentB).andReturn().getResponse().getStatus()).isEqualTo(200);
        assertThat(UUID.fromString(paymentB)).isNotNull();
    }
}
