package com.hsp.billing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.security.Role;
import com.hsp.common.testsupport.AbstractIntegrationTest;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import java.net.URI;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/** B-087 (AC-B087.3): the payments and their file say which value is wrong; what was right before still is. Every other address: {@code QueryValueWalkIT}. */
class PaymentSearchIT extends AbstractIntegrationTest {

    @Autowired MockMvc mvc;
    @Autowired TestLogin login;

    @Test
    void anOddSearchAndAnOddYearAreA400WithTheField() throws Exception {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        PaymentsApi api = new PaymentsApi(mvc);
        String flat = api.flat(admin, api.wing(admin, "PS"), "1");
        api.pay(admin, PaymentsApi.upi(flat, "100.00", "ODDSEARCH01")).andExpect(status().isCreated());
        for (String list : List.of("/api/v1/payments?", "/api/v1/payments/export?format=xlsx&")) {
            for (List<String> bad : List.of(List.of("search=%00", "search"), List.of("search=PS%001", "search"), List.of("receivedFrom=%2B999999999-12-31", "receivedFrom"), List.of("receivedTo=%2B999999999-12-31", "receivedTo"),
                    List.of("receivedTo=-999999999-01-01", "receivedTo"))) {
                mvc.perform(MockMvcRequestBuilders.get(URI.create(list + bad.get(0))).header("Authorization", admin.bearer())).andExpect(status().isBadRequest())
                        .andExpect(jsonPath("$.code").value("VALIDATION_FAILED")).andExpect(jsonPath("$.fieldErrors.length()").value(1)).andExpect(jsonPath("$.fieldErrors[0].field").value(bad.get(1)))
                        .andExpect(jsonPath("$.fieldErrors[0].message").isNotEmpty());
            }
        }
        for (String good : List.of("search=PS-1", "search=oddsearch", "receivedFrom=0001-01-01", "receivedTo=9999-12-31", "search=")) {
            assertThat((Integer) PaymentsApi.readAny(api.get(admin, "/api/v1/payments?" + good).andExpect(status().isOk()), "$.totalItems")).as(good).isEqualTo(1);
        }
    }
}
