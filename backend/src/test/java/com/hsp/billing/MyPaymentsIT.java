package com.hsp.billing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.security.Role;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.people.entity.Member;
import com.jayway.jsonpath.JsonPath;
import java.util.List;
import org.junit.jupiter.api.Test;

/** F-005 US-15 (AC-15.3 to 15.5): my payments, newest first, and the details of one. */
class MyPaymentsIT extends ResidentWorldSupport {

    @Test
    void list() throws Exception {
        residentWorld("PA");
        Member old = BillsApiSupport.person(login, admin, "Olga Old", Role.OWNER);
        addOwnerSince(old, "2018-01-01");
        LoggedIn o = as(old);
        String page = api.get(o, "/api/v1/my-payments").andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(JsonPath.<List<String>>read(page, "$.items[*].id")).containsExactly(payD, payC, payB, payA); // newest receipt first
        assertThat(JsonPath.<Integer>read(page, "$.size")).isEqualTo(20);
        assertThat(JsonPath.<Integer>read(page, "$.flats.length()")).isEqualTo(1);
        assertThat(JsonPath.<String>read(page, "$.items[0].mode")).isEqualTo("UPI");
        assertThat(JsonPath.<String>read(page, "$.items[0].status")).isEqualTo("RECORDED");
        // a flat filter that is not mine gives nothing
        String other = api.get(o, "/api/v1/my-payments?flatId=" + java.util.UUID.randomUUID()).andReturn().getResponse().getContentAsString();
        assertThat(JsonPath.<Integer>read(other, "$.totalItems")).isZero();
        assertThat(JsonPath.<String>read(api.get(o, "/api/v1/my-payments?flatId=" + flat).andReturn().getResponse().getContentAsString(), "$.items[0].id")).isEqualTo(payD);
    }

    @Test
    void details() throws Exception {
        residentWorld("PB");
        reverse(payC);
        LoggedIn n = as(newOwner);
        String d = api.get(n, "/api/v1/my-payments/" + payD).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(JsonPath.<String>read(d, "$.status")).isEqualTo("RECORDED");
        assertThat(JsonPath.<String>read(d, "$.mode")).isEqualTo("UPI");
        assertThat(JsonPath.<String>read(d, "$.reference")).isEqualTo("UPI000000D");
        assertThat(JsonPath.<Integer>read(d, "$.receiptAllocations.length()")).isGreaterThan(0);
        assertThat(JsonPath.<Object>read(d, "$.currentUse")).isNull(); // never sent to a resident
        assertThat(JsonPath.<Object>read(d, "$.version")).isNull();
        String reversed = api.get(n, "/api/v1/my-payments/" + payC).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(JsonPath.<String>read(reversed, "$.status")).isEqualTo("REVERSED");
        assertThat(JsonPath.<String>read(reversed, "$.reversal.kind")).isEqualTo("PAYMENT_FAILED");
        assertThat(JsonPath.<String>read(reversed, "$.reversal.reason")).isEqualTo("Cheque bounced");
    }

    @Test
    void notFoundAndFamily() throws Exception {
        residentWorld("PC");
        api.get(as(newOwner), "/api/v1/my-payments/" + payA).andExpect(status().isNotFound());
        api.get(as(newOwner), "/api/v1/my-payments/" + java.util.UUID.randomUUID()).andExpect(status().isNotFound());
        Member family = BillsApiSupport.person(login, admin, "Fay Family", Role.FAMILY_MEMBER);
        api.get(as(family), "/api/v1/my-payments/" + payD).andExpect(status().isForbidden());
        // the committee's endpoints stay closed to a resident
        api.get(as(newOwner), "/api/v1/payments/" + payD).andExpect(status().isForbidden());
        api.get(as(newOwner), "/api/v1/dues").andExpect(status().isForbidden());
    }
}
