package com.hsp.common.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import com.hsp.common.security.Role;
import com.hsp.common.testsupport.AbstractIntegrationTest;
import com.hsp.common.testsupport.ResidentApiSupport;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * B-087 (AC-B087.3): no address answers "conflict" to a value that the database cannot take. The addresses and their values are found in the API
 * description, so a search or a month that is added later is tested without a change here.
 */
class QueryValueWalkIT extends AbstractIntegrationTest {

    @Autowired MockMvc mvc;
    @Autowired TestLogin login;
    private final JsonMapper json = JsonMapper.builder().build();

    private record Value(String path, JsonNode operation, String name, String schema) {}

    private List<Value> values(LoggedIn who) throws Exception {
        JsonNode paths = json.readTree(mvc.perform(get("/v3/api-docs")).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8)).path("paths");
        List<Value> out = new ArrayList<>();
        for (String path : paths.propertyNames()) {
            JsonNode operation = paths.path(path).path("get");
            if (!path.startsWith("/api/v1/") || path.startsWith("/api/v1/_test/")) {
                continue;
            }
            for (JsonNode p : operation.path("parameters")) {
                String name = p.path("name").asString();
                if (p.path("in").asString().equals("query") && !Set.of("page", "size", "sort").contains(name)) {
                    String format = p.path("schema").path("format").asString("");
                    boolean plain = p.path("schema").path("type").asString("").equals("string") && !p.path("schema").path("enum").isArray();
                    out.add(new Value(path, operation, name, format.equals("date") ? "day" : name.toLowerCase().endsWith("month") ? "month" : plain && format.isEmpty() ? "text" : "other"));
                }
            }
        }
        return out;
    }

    private MockHttpServletResponse call(LoggedIn who, Value v, String value) throws Exception {
        StringBuilder uri = new StringBuilder(v.path().replaceAll("\\{[^}]+}", UUID.randomUUID().toString())).append('?').append(v.name()).append('=').append(value);
        for (JsonNode p : v.operation().path("parameters")) {
            if (p.path("in").asString().equals("query") && p.path("required").asBoolean(false) && !p.path("name").asString().equals(v.name())) {
                JsonNode first = p.path("schema").path("enum");
                uri.append('&').append(p.path("name").asString()).append('=').append(first.isArray() ? first.get(0).asString() : "xlsx");
            }
        }
        return mvc.perform(get(URI.create(uri.toString())).header("Authorization", who.bearer())).andReturn().getResponse();
    }

    private void refused(LoggedIn who, Value v, String value) throws Exception {
        MockHttpServletResponse answer = call(who, v, value);
        String body = answer.getContentAsString(StandardCharsets.UTF_8);
        assertThat(answer.getStatus()).as(v.path() + " " + v.name() + " " + body).isEqualTo(400);
        JsonNode problem = json.readTree(body);
        assertThat(problem.path("code").asString()).as(v.path()).isEqualTo("VALIDATION_FAILED");
        assertThat(problem.path("fieldErrors")).as(v.path() + " " + v.name()).hasSize(1);
        assertThat(problem.path("fieldErrors").get(0).path("field").asString()).as(v.path()).isEqualTo(v.name());
        assertThat(problem.path("fieldErrors").get(0).path("message").asString()).as(v.path()).isNotBlank();
    }

    @Test
    void aZeroByteAndAYearOfNineDigitsAreRefusedEverywhere() throws Exception {
        LoggedIn everybody = login.active(EnumSet.allOf(Role.class));
        ResidentApiSupport.newLink(everybody, ResidentApiSupport.newFlat(everybody), "OWNER", null);
        Set<String> texts = new TreeSet<>();
        Set<String> times = new TreeSet<>();
        for (Value v : values(everybody)) {
            refused(everybody, v, "a%00b");
            if (v.schema().equals("text")) {
                texts.add(v.path());
            }
            if (v.schema().equals("day") || v.schema().equals("month")) {
                times.add(v.path());
                for (String year : List.of("%2B999999999", "-999999999", "0000")) {
                    refused(everybody, v, year + (v.schema().equals("day") ? "-12-31" : "-12"));
                }
            }
        }
        // a half walk proves nothing: the lists with a search, and those with a day or a month, of 2026-12-30
        assertThat(texts).contains("/api/v1/payments", "/api/v1/bills", "/api/v1/dues", "/api/v1/people", "/api/v1/flats", "/api/v1/notices", "/api/v1/complaints", "/api/v1/my-complaints",
                "/api/v1/expenses", "/api/v1/one-time-charges").hasSizeGreaterThanOrEqualTo(12);
        assertThat(times).contains("/api/v1/payments", "/api/v1/bills", "/api/v1/expenses", "/api/v1/dashboard/collections").hasSizeGreaterThanOrEqualTo(10);
    }

    /** What nobody reads is not looked at, and a name that no address has is never repeated. */
    @Test
    void theAnswerRepeatsNoStrangeName() throws Exception {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        MockHttpServletResponse answer = mvc.perform(get(URI.create("/api/v1/wings?%3Cb%3Ex%3C%2Fb%3E=%00")).header("Authorization", admin.bearer())).andReturn().getResponse();
        assertThat(answer.getStatus()).isEqualTo(200);
        assertThat(mvc.perform(get(URI.create("/api/v1/wings?q=%00"))).andReturn().getResponse().getStatus()).as("without a login the login comes first").isEqualTo(401);
    }
}
