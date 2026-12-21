package com.hsp.billing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.security.Role;
import com.hsp.common.testsupport.AbstractIntegrationTest;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import java.time.LocalDate;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.test.web.servlet.MockMvc;

/** F-005 AC-18.5 (design 11.5): after recording, reversing, searching and provoking every error, the log has no payer, reference, cheque number, bank or amount. */
@ExtendWith(OutputCaptureExtension.class)
class PaymentsLogIT extends AbstractIntegrationTest {

    @Autowired MockMvc mvc;
    @Autowired TestLogin login;

    @Test
    void theLogHasNoPayerReferenceChequeBankOrAmount(CapturedOutput output) throws Exception {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        PaymentsApi api = new PaymentsApi(mvc);
        String flat = api.flat(admin, api.wing(admin, "LG"), "1");
        LocalDate today = LocalDate.now();
        String id = PaymentsApi.read(api.pay(admin, PaymentsApi.form(flat, "7654321.09", "UPI", today, "LOGREFX7777", null, null, null, "Quentin Zorander", "remarkQQ")).andExpect(status().isCreated()), "$.payment.id");
        api.pay(admin, PaymentsApi.form(flat, "7654321.09", "UPI", today, "LOGREFX7777", null, null, null, "Quentin Zorander", null)).andExpect(status().isConflict());
        api.pay(admin, PaymentsApi.form(flat, "1234567.01", "CHEQUE", today, null, "654321", today, "Zeta Bank Ltd", "Quentin Zorander", null)).andExpect(status().isCreated());
        api.pay(admin, PaymentsApi.form(flat, "0.00", "UPI", today, "LOGREFX8888", null, null, null, "Quentin Zorander", null)).andExpect(status().isBadRequest());
        api.pay(admin, "not-a-key", PaymentsApi.upi(flat, "100.00", "LOGREFX9999")).andExpect(status().isBadRequest());
        api.get(admin, "/api/v1/payments?search=LOGREFX7777&mode=UPI").andExpect(status().isOk()).andExpect(jsonPath("$.totalItems").value(1));
        api.get(admin, "/api/v1/payments/" + id).andExpect(status().isOk());
        api.post(admin, "/api/v1/payments/" + id + "/reverse", "{\"kind\":\"ENTERED_BY_MISTAKE\",\"reason\":\"secretreasonXY\",\"version\":0}").andExpect(status().isOk());
        api.post(admin, "/api/v1/payments/" + id + "/reverse", "{\"kind\":\"ENTERED_BY_MISTAKE\",\"reason\":\"secretreasonXY\",\"version\":0}").andExpect(status().isConflict());
        api.post(admin, "/api/v1/payments/preview", "{\"flatId\":\"" + flat + "\",\"amount\":\"7654321.09\"}").andExpect(status().isOk());
        String log = output.getAll();
        assertThat(log).contains("request completed");
        for (String secret : new String[] {"Quentin", "Zorander", "LOGREFX", "654321", "Zeta Bank", "7654321", "1234567.01", "remarkQQ", "secretreasonXY"}) {
            assertThat(log).as("the log must not contain %s", secret).doesNotContain(secret);
        }
    }
}
