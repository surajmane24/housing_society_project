package com.hsp.common.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.hsp.common.error.ErrorCode;
import com.hsp.common.error.HspException;
import com.hsp.common.error.ProblemFactory;
import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.context.support.ResourceBundleMessageSource;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.web.servlet.i18n.AcceptHeaderLocaleResolver;
import tools.jackson.databind.json.JsonMapper;

/** F-007 design 5.4, AC-9.7: a body over the limit of its path is refused before anything reads it. */
class RequestBodyLimitFilterTest {

    private static final int MAX = 16 * 1024;

    private final AtomicInteger reached = new AtomicInteger();

    private static RequestBodyLimitFilter filter(RequestBodyLimit... limits) {
        return filter(new JsonLimitProperties(1024 * 1024, 1024 * 1024, List.of(), 20_000), limits);
    }

    private static RequestBodyLimitFilter filter(JsonLimitProperties json, RequestBodyLimit... limits) {
        ResourceBundleMessageSource messages = new ResourceBundleMessageSource();
        messages.setBasename("messages");
        messages.setDefaultEncoding("UTF-8");
        StaticListableBeanFactory beans = new StaticListableBeanFactory();
        for (int i = 0; i < limits.length; i++) {
            beans.addBean("limit" + i, limits[i]);
        }
        return new RequestBodyLimitFilter(beans.getBeanProvider(RequestBodyLimit.class), json,
                new ProblemFactory(messages, new AcceptHeaderLocaleResolver(), JsonMapper.builder().build()),
                new CorsConfig().corsConfigurationSource(new HspCorsProperties(List.of("https://app.example"))));
    }

    private static RequestBodyLimitFilter expenses() {
        return filter(new RequestBodyLimit("/api/v1/expenses/**", MAX));
    }

    private static MockHttpServletRequest post(String uri, int bytes) {
        MockHttpServletRequest r = new MockHttpServletRequest("POST", uri);
        r.setContent(new byte[bytes]);
        return r;
    }

    /** A request that does not say how long it is (Transfer-Encoding: chunked). */
    private static MockHttpServletRequest chunked(String uri, int bytes) {
        MockHttpServletRequest r = new MockHttpServletRequest("POST", uri) {
            @Override
            public int getContentLength() {
                return -1;
            }

            @Override
            public long getContentLengthLong() {
                return -1;
            }
        };
        r.setContent(new byte[bytes]);
        return r;
    }

    private MockHttpServletResponse send(RequestBodyLimitFilter filter, HttpServletRequest request) throws Exception {
        MockHttpServletResponse response = new MockHttpServletResponse();
        filter.doFilter(request, response, (req, res) -> {
            req.getInputStream().readAllBytes();
            reached.incrementAndGet();
        });
        return response;
    }

    @Test
    void aBodyOverTheLimitIsRefusedAtOnceAndNothingElseRuns() throws Exception {
        MockHttpServletResponse r = send(expenses(), post("/api/v1/expenses", MAX + 1));
        assertThat(r.getStatus()).isEqualTo(413);
        assertThat(r.getContentType()).startsWith("application/problem+json");
        assertThat(r.getContentAsString()).contains("\"code\":\"REQUEST_TOO_LARGE\"");
        assertThat(reached).hasValue(0);
    }

    @Test
    void aBodyOfExactlyTheLimitPasses() throws Exception {
        assertThat(send(expenses(), post("/api/v1/expenses/7", MAX)).getStatus()).isEqualTo(200);
        assertThat(send(expenses(), chunked("/api/v1/expenses/7", MAX)).getStatus()).isEqualTo(200);
        assertThat(reached).hasValue(2);
    }

    @Test
    void aBodyWithoutALengthIsCutAtTheLimit() {
        assertThatThrownBy(() -> send(expenses(), chunked("/api/v1/expenses", MAX + 1)))
                .isInstanceOfSatisfying(HspException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.REQUEST_TOO_LARGE));
        assertThat(reached).hasValue(0);
    }

    @Test
    void theReaderIsCountedToo() {
        MockHttpServletResponse response = new MockHttpServletResponse();
        assertThatThrownBy(() -> expenses().doFilter(chunked("/api/v1/expenses", MAX + 1), response, (req, res) -> req.getReader().lines().count()))
                .isInstanceOf(HspException.class);
    }

    @ParameterizedTest
    @ValueSource(strings = {"/api/v1/expense-files", "/api/v1/flats/import", "/api/v1/expensesx"})
    void otherPathsAreNotTouched(String uri) throws Exception {
        assertThat(send(expenses(), post(uri, MAX * 10)).getStatus()).isEqualTo(200);
        assertThat(reached).hasValue(1);
    }

    /** Spring MVC decodes the path before it looks for the handler; the limit must see the same path. */
    @Test
    void anEncodedPathHasTheSameLimit() throws Exception {
        assertThat(send(expenses(), post("/api/v1/%65xpenses", MAX + 1)).getStatus()).isEqualTo(413);
    }

    @Test
    void theSmallestLimitWins() throws Exception {
        RequestBodyLimitFilter both = filter(new RequestBodyLimit("/api/v1/**", 100), new RequestBodyLimit("/api/v1/expenses", 10));
        assertThat(send(both, post("/api/v1/expenses", 11)).getStatus()).isEqualTo(413);
        assertThat(send(both, post("/api/v1/other", 11)).getStatus()).isEqualTo(200);
    }

    /** B-004: a path without a limit of a feature has the general one, a large path its own, and an upload none of the two. */
    @Test
    void everyBodyWithoutAFileHasALimit() throws Exception {
        RequestBodyLimitFilter f = filter(new JsonLimitProperties(100, 1000, List.of("/api/v1/large", "/api/v1/heads/*/flats"), 20_000), new RequestBodyLimit("/api/v1/small", 10),
                new RequestBodyLimit("/api/v1/large/of-a-feature", 5000));
        for (String[] c : new String[][] {{"/api/v1/other", "100"}, {"/api/v1/small", "10"}, {"/api/v1/large", "1000"}, {"/api/v1/heads/7/flats", "1000"}, {"/api/v1/heads/7", "100"},
                {"/api/v1/large/of-a-feature", "100"}, {"/api/v1/l%61rge", "1000"}, {"/anything", "100"}}) {
            int most = Integer.parseInt(c[1]);
            assertThat(send(f, post(c[0], most)).getStatus()).as(c[0]).isEqualTo(200);
            assertThat(send(f, post(c[0], most + 1)).getStatus()).as(c[0]).isEqualTo(413);
            assertThatThrownBy(() -> send(f, chunked(c[0], most + 1))).as(c[0]).isInstanceOf(HspException.class);
        }
        MockHttpServletRequest upload = post("/api/v1/other", 5000);
        upload.setContentType("Multipart/Form-Data; boundary=x");
        assertThat(send(f, upload).getStatus()).isEqualTo(200);
        MockHttpServletRequest mixed = post("/api/v1/other", 5000);
        mixed.setContentType("multipart/mixed; boundary=x");
        assertThat(send(f, mixed).getStatus()).isEqualTo(413);
    }

    /** The web app must be able to read the answer, although the security chain with its CORS filter has not run. */
    @Test
    void theAnswerCarriesTheCorsHeadersOfTheWebApp() throws Exception {
        MockHttpServletRequest own = post("/api/v1/expenses", MAX + 1);
        own.addHeader("Origin", "https://app.example");
        assertThat(send(expenses(), own).getHeader("Access-Control-Allow-Origin")).isEqualTo("https://app.example");
        MockHttpServletRequest foreign = post("/api/v1/expenses", MAX + 1);
        foreign.addHeader("Origin", "https://evil.example");
        MockHttpServletResponse refused = send(expenses(), foreign);
        assertThat(refused.getStatus()).isEqualTo(403);
        assertThat(refused.getHeader("Access-Control-Allow-Origin")).isNull();
        assertThat(reached).hasValue(0);
    }

    @Test
    void aLimitNeedsAPathAndASize() {
        assertThatThrownBy(() -> new RequestBodyLimit("api", 1)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new RequestBodyLimit("/api", 0)).isInstanceOf(IllegalArgumentException.class);
    }
}
