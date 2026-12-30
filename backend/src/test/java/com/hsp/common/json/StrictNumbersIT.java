package com.hsp.common.json;

import static org.assertj.core.api.Assertions.assertThat;

import com.hsp.common.security.Role;
import com.hsp.common.testsupport.AbstractIntegrationTest;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.jayway.jsonpath.JsonPath;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/** B-046 (AC-B046.3): one address of each feature that takes a whole number. The rule itself: {@link StrictNumbersTest}. */
class StrictNumbersIT extends AbstractIntegrationTest {

    @Autowired MockMvc mvc;
    @Autowired TestLogin login;
    private LoggedIn admin;

    /** {@code body} has {@code %s} where the number goes; {@code field} is the name the answer must give. */
    private record Address(HttpMethod method, String path, String body, String field) {}

    private static Stream<Address> addresses() {
        UUID id = UUID.randomUUID();
        return Stream.of(
                new Address(HttpMethod.PUT, "/billing-settings", "{\"billDay\":%s}", "billDay"),
                new Address(HttpMethod.PUT, "/opening-balances", "{\"rows\":[{\"flatId\":\"" + id + "\",\"version\":%s}]}", "rows[0].version"),
                new Address(HttpMethod.POST, "/flats", "{\"floor\":%s}", "floor"),
                new Address(HttpMethod.PUT, "/people/" + id, "{\"version\":%s}", "version"),
                new Address(HttpMethod.PUT, "/people/" + id + "/login-email", "{\"version\":%s}", "version"),
                new Address(HttpMethod.PUT, "/society", "{\"version\":%s}", "version"),
                new Address(HttpMethod.PUT, "/notices/" + id, "{\"version\":%s}", "version"),
                new Address(HttpMethod.PUT, "/expense-settings", "{\"version\":%s}", "version"),
                new Address(HttpMethod.POST, "/complaints/" + id + "/start", "{\"stateVersion\":%s}", "stateVersion"),
                new Address(HttpMethod.PUT, "/notification-settings", "{\"dueSoonDays\":%s}", "dueSoonDays"));
    }

    @BeforeEach
    void admin() {
        admin = login.active(Set.of(Role.SOCIETY_ADMIN));
    }

    private MockHttpServletResponse call(Address a, String number) throws Exception {
        return mvc.perform(MockMvcRequestBuilders.request(a.method(), "/api/v1" + a.path()).header("Authorization", admin.bearer()).contentType(MediaType.APPLICATION_JSON)
                .content(a.body().formatted(number))).andReturn().getResponse();
    }

    private static List<String> refusedFields(MockHttpServletResponse r) throws Exception {
        return r.getContentAsString().contains("fieldErrors") ? JsonPath.read(r.getContentAsString(), "$.fieldErrors[*].field") : List.of();
    }

    @Test
    void anOddNumberIsRefusedOnItsField() throws Exception {
        for (Address a : addresses().toList()) {
            for (String number : List.of("\"3\\u0000\"", "1e1", "3.5")) {
                MockHttpServletResponse r = call(a, number);
                assertThat(r.getStatus()).as(a + " " + number).isEqualTo(400);
                assertThat(JsonPath.<String>read(r.getContentAsString(), "$.code")).as(a + " " + number).isEqualTo("VALIDATION_FAILED");
                assertThat(refusedFields(r)).as(a + " " + number).containsExactly(a.field());
                assertThat(JsonPath.<String>read(r.getContentAsString(), "$.fieldErrors[0].message")).isEqualTo("This value is not valid");
            }
        }
    }

    @Test
    void aWholeNumberAndTheSameInQuotesAreTaken() throws Exception {
        for (Address a : addresses().toList()) {
            MockHttpServletResponse plain = call(a, "3");
            MockHttpServletResponse quoted = call(a, "\"3\"");
            assertThat(refusedFields(plain)).as(a + ": 3").doesNotContain(a.field());
            assertThat(quoted.getStatus()).as(a + ": \"3\"").isEqualTo(plain.getStatus());
            assertThat(refusedFields(quoted)).as(a + ": \"3\"").containsExactlyInAnyOrderElementsOf(refusedFields(plain));
        }
    }
}
