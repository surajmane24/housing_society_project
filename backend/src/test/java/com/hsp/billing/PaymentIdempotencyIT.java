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

/** F-005 AC-3.7, R-7 (design D-3): the same form sent twice is saved once; the key with other content or from another person is refused. */
class PaymentIdempotencyIT extends AbstractIntegrationTest {

    @Autowired MockMvc mvc;
    @Autowired TestLogin login;
    final JdbcTemplate owner = OwnerJdbc.template();

    @Test
    void theSameFormTwiceGivesTheSamePayment() throws Exception {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        PaymentsApi api = new PaymentsApi(mvc);
        String flat = api.flat(admin, api.wing(admin, "IA"), "1");
        String key = UUID.randomUUID().toString();
        String body = PaymentsApi.upi(flat, "100.00", "IDEM00000001");
        String first = PaymentsApi.read(api.pay(admin, key, body).andExpect(status().isCreated()), "$.payment.id");
        String number = owner.queryForObject("select receipt_number from payment where id = ?::uuid", String.class, first);
        // the second try: 200, the same payment, the same receipt number; the duplicate-reference check does not fire on itself
        api.pay(admin, key, body).andExpect(status().isOk()).andExpect(jsonPath("$.payment.id").value(first)).andExpect(jsonPath("$.payment.receiptNumber").value(number));
        // also when only the confirmation flag differs
        api.pay(admin, key, body.replace("\"confirmDuplicateReference\":false", "\"confirmDuplicateReference\":true")).andExpect(status().isOk()).andExpect(jsonPath("$.payment.id").value(first));
        assertThat(owner.queryForObject("select count(*) from payment where society_id = ?", Integer.class, admin.society().getId())).isEqualTo(1);
        assertThat(owner.queryForObject("select count(*) from flat_credit where flat_id = ?::uuid", Integer.class, flat)).isEqualTo(1);
        // the cleaned form counts: a reference in small letters is the same form
        api.pay(admin, key, PaymentsApi.upi(flat, "100.00", " idem00000001 ")).andExpect(status().isOk()).andExpect(jsonPath("$.payment.id").value(first));
    }

    @Test
    void theSameKeyWithOtherContentIsRefusedWithTheSavedReceipt() throws Exception {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        PaymentsApi api = new PaymentsApi(mvc);
        String flat = api.flat(admin, api.wing(admin, "IB"), "1");
        String key = UUID.randomUUID().toString();
        api.pay(admin, key, PaymentsApi.upi(flat, "100.00", "IDEM00000002")).andExpect(status().isCreated());
        api.pay(admin, key, PaymentsApi.upi(flat, "101.00", "IDEM00000002")).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("PAYMENT_ALREADY_SAVED"))
                .andExpect(jsonPath("$.receiptNumber").isNotEmpty()).andExpect(jsonPath("$.paymentId").isNotEmpty());
        assertThat(owner.queryForObject("select count(*) from payment where society_id = ?", Integer.class, admin.society().getId())).isEqualTo(1);
    }

    @Test
    void theSameKeyFromAnotherPersonIsRefusedAndAnotherSocietyHasItsOwnKeys() throws Exception {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        LoggedIn treasurer = login.login(login.member(admin.society(), Set.of(Role.TREASURER), com.hsp.people.entity.MemberStatus.ACTIVE), "WEB");
        PaymentsApi api = new PaymentsApi(mvc);
        String flat = api.flat(admin, api.wing(admin, "IC"), "1");
        String key = UUID.randomUUID().toString();
        String body = PaymentsApi.upi(flat, "100.00", "IDEM00000003");
        api.pay(admin, key, body).andExpect(status().isCreated());
        api.pay(treasurer, key, body).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("PAYMENT_ALREADY_SAVED"));
        LoggedIn other = login.active(Set.of(Role.SOCIETY_ADMIN));
        String otherFlat = api.flat(other, api.wing(other, "ID"), "1");
        api.pay(other, key, PaymentsApi.upi(otherFlat, "100.00", "IDEM00000003")).andExpect(status().isCreated());
        assertThat(owner.queryForObject("select count(*) from payment where society_id = ?", Integer.class, admin.society().getId())).isEqualTo(1);
    }

    @Test
    void theKeyIsRequiredAndMustBeAUuid() throws Exception {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        PaymentsApi api = new PaymentsApi(mvc);
        String flat = api.flat(admin, api.wing(admin, "IE"), "1");
        String body = PaymentsApi.upi(flat, "100.00", "IDEM00000004");
        api.pay(admin, "not-a-uuid", body).andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors[0].field").value("idempotencyKey")).andExpect(jsonPath("$.fieldErrors[0].messageKey").value("validation.invalid"));
        api.pay(admin, "  ", body).andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors[0].messageKey").value("validation.required"));
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/api/v1/payments").header("Authorization", admin.bearer())
                .contentType(org.springframework.http.MediaType.APPLICATION_JSON).content(body)).andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors[0].field").value("idempotencyKey"));
        assertThat(owner.queryForObject("select count(*) from payment where society_id = ?", Integer.class, admin.society().getId())).isZero();
    }
}
