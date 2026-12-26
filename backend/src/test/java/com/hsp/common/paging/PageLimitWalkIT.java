package com.hsp.common.paging;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import com.hsp.common.security.Role;
import com.hsp.common.testsupport.AbstractIntegrationTest;
import com.hsp.common.testsupport.ResidentApiSupport;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;
import org.springframework.web.util.UriComponentsBuilder;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * B-054, F-009 AC-1.6 to AC-1.8 (F-008/SEC-2 = BUG-3): no list answers a very large page number with a server error. The lists are found in
 * the API description, so a list that is added later is tested without a change here.
 */
@ExtendWith(OutputCaptureExtension.class)
class PageLimitWalkIT extends AbstractIntegrationTest {

    /** The lists of 2026-12-25. An empty or half walk proves nothing, so there are never fewer. */
    private static final int LISTS = 21;

    @Autowired MockMvc mvc;
    @Autowired TestLogin login;
    @Autowired @Qualifier("requestMappingHandlerMapping") RequestMappingHandlerMapping mapping;

    private final JsonMapper json = JsonMapper.builder().build();
    /** Path pattern of each list, and its operation in the API description. */
    private final Map<String, JsonNode> lists = new TreeMap<>();
    private LoggedIn everybody;

    @BeforeEach
    void findTheLists() throws Exception {
        JsonNode paths = json.readTree(mvc.perform(get("/v3/api-docs")).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8)).path("paths");
        for (String path : paths.propertyNames()) {
            JsonNode operation = paths.path(path).path("get");
            Set<String> query = new TreeSet<>();
            operation.path("parameters").forEach(p -> {
                if (p.path("in").asString().equals("query")) {
                    query.add(p.path("name").asString());
                }
            });
            if (query.containsAll(Set.of("page", "size"))) {
                lists.put(path, operation);
            }
        }
        // every permission there is, or half of the lists would answer 403
        everybody = login.active(EnumSet.allOf(Role.class));
        // and a flat: without one "my complaints" is refused (F-009 R-6)
        ResidentApiSupport.newLink(everybody, ResidentApiSupport.newFlat(everybody), "OWNER", null);
    }

    @Test
    void theDescriptionShowsEveryList() {
        Set<String> handlers = new TreeSet<>();
        mapping.getHandlerMethods().forEach((info, method) -> {
            if (Arrays.asList(method.getMethod().getParameterTypes()).contains(PageQuery.class) && !method.hasMethodAnnotation(SortParameter.class)) { // the file of a list has no pages
                handlers.addAll(info.getPatternValues());
            }
        });
        handlers.removeIf(p -> p.startsWith("/api/v1/_test/"));
        assertThat(lists.keySet()).as("a list without @PagingParameters is missing in the API description").containsExactlyInAnyOrderElementsOf(handlers);
        assertThat(lists).hasSizeGreaterThanOrEqualTo(LISTS);
    }

    @Test
    void aPageBehindTheLimitIsA400AtPageInEveryList(CapturedOutput out) throws Exception {
        for (var list : lists.entrySet()) {
            call(list.getKey(), list.getValue(), 0, 20); // the first call of a list is slow for other reasons
            for (int[] c : new int[][] {{Integer.MAX_VALUE, 100}, {Integer.MAX_VALUE, 2}, {21_474_837, 100}}) {
                String name = list.getKey() + " page " + c[0] + " size " + c[1];
                int before = out.getAll().length();
                Instant start = Instant.now();
                MockHttpServletResponse answer = call(list.getKey(), list.getValue(), c[0], c[1]);
                assertThat(Duration.between(start, Instant.now())).as(name).isLessThan(Duration.ofSeconds(1));
                assertThat(answer.getStatus()).as(name).isEqualTo(400);
                assertThat(answer.getContentType()).as(name).startsWith("application/problem+json");
                JsonNode body = json.readTree(answer.getContentAsString(StandardCharsets.UTF_8));
                assertThat(body.path("code").asString()).as(name).isEqualTo("VALIDATION_FAILED");
                assertThat(body.path("fieldErrors")).as(name).hasSize(1);
                assertThat(body.path("fieldErrors").get(0).path("field").asString()).as(name).isEqualTo("page");
                assertThat(body.path("fieldErrors").get(0).path("messageKey").asString()).as(name).isEqualTo("validation.page.max");
                assertThat(body.path("fieldErrors").get(0).path("message").asString()).as(name).isEqualTo("This page does not exist");
                assertThat(out.getAll().substring(before)).as("log of " + name).doesNotContain(" ERROR ", "Exception", "\tat ");
            }
        }
    }

    /** AC-1.8, design R-3: at the limit nothing changes. A list under the id of a record cannot be 200 here, the record does not exist. */
    @Test
    void aPageAtTheLimitIsEmpty() throws Exception {
        for (var list : lists.entrySet()) {
            for (int[] c : new int[][] {{Integer.MAX_VALUE, 1}, {21_474_836, 100}}) {
                String name = list.getKey() + " page " + c[0] + " size " + c[1];
                MockHttpServletResponse answer = call(list.getKey(), list.getValue(), c[0], c[1]);
                String body = answer.getContentAsString(StandardCharsets.UTF_8);
                assertThat(answer.getStatus()).as(name + " " + body).isLessThan(500);
                if (list.getKey().contains("{")) {
                    assertThat(json.readTree(body).path("fieldErrors").toString()).as(name).doesNotContain("\"page\"");
                } else {
                    assertThat(answer.getStatus()).as(name + " " + body).isEqualTo(200);
                    assertThat(json.readTree(body).path("items").isArray()).as(name).isTrue();
                    assertThat(json.readTree(body).path("items")).as(name).isEmpty();
                }
            }
        }
    }

    private MockHttpServletResponse call(String path, JsonNode operation, int page, int size) throws Exception {
        UriComponentsBuilder uri = UriComponentsBuilder.fromPath(path).queryParam("page", page).queryParam("size", size);
        for (JsonNode p : operation.path("parameters")) {
            String name = p.path("name").asString();
            if (p.path("in").asString().equals("query") && p.path("required").asBoolean(false) && !Set.of("page", "size").contains(name)) {
                uri.queryParam(name, example(p.path("schema")));
            }
        }
        String filled = uri.build().toUriString();
        for (JsonNode p : operation.path("parameters")) {
            if (p.path("in").asString().equals("path")) {
                filled = filled.replace("{" + p.path("name").asString() + "}", example(p.path("schema")));
            }
        }
        return mvc.perform(get(URI.create(filled)).header("Authorization", everybody.bearer())).andReturn().getResponse();
    }

    /** A value of the right type that names nothing. */
    private static String example(JsonNode schema) {
        if (schema.path("enum").isArray()) {
            return schema.path("enum").get(0).asString();
        }
        return switch (schema.path("format").asString("")) {
            case "uuid" -> UUID.randomUUID().toString();
            case "date" -> "2026-01-01";
            default -> switch (schema.path("type").asString("")) {
                case "integer", "number" -> "1";
                case "boolean" -> "false";
                default -> "2026-01";
            };
        };
    }
}
