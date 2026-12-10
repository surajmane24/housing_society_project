package com.hsp.common.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import com.hsp.common.testsupport.AbstractIntegrationTest;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.test.web.servlet.MockMvc;

/** AC-2.4: a request id on every request and on every log line of that request. */
@ExtendWith(OutputCaptureExtension.class)
class RequestIdIT extends AbstractIntegrationTest {

    @Autowired MockMvc mvc;

    @Test
    void generatesAUuidWhenNoHeaderIsSent() throws Exception {
        String id = mvc.perform(get("/actuator/health")).andReturn().getResponse().getHeader("X-Request-Id");
        assertThat(id).isNotNull();
        assertThat(UUID.fromString(id)).isNotNull();
    }

    @Test
    void reusesAValidIncomingId() throws Exception {
        String id = mvc.perform(get("/actuator/health").header("X-Request-Id", "client-abc_1.2"))
                .andReturn().getResponse().getHeader("X-Request-Id");
        assertThat(id).isEqualTo("client-abc_1.2");
    }

    @Test
    void replacesMalformedIds() throws Exception {
        for (String bad : new String[] {"has space", "x".repeat(65), "semi;colon", "inject%0AFAKE", "a\tb"}) {
            String id = mvc.perform(get("/actuator/health").header("X-Request-Id", bad))
                    .andReturn().getResponse().getHeader("X-Request-Id");
            assertThat(id).as("input %s", bad).isNotEqualTo(bad);
            assertThat(UUID.fromString(id)).isNotNull();
        }
    }

    @Test
    void sameIdOnEveryLogLineOfOneRequest(CapturedOutput output) throws Exception {
        mvc.perform(get("/api/v1/_test/log").header("X-Request-Id", "trace-42")).andReturn();
        var lines = output.getAll().lines()
                .filter(l -> l.contains("probe line") || l.contains("request completed"))
                .toList();
        assertThat(lines).hasSize(3);
        assertThat(lines).allMatch(l -> l.contains("[trace-42]"));
    }

    @Test
    void idIsClearedAfterTheRequest() throws Exception {
        mvc.perform(get("/actuator/health")).andReturn();
        assertThat(MDC.get("requestId")).isNull();
    }

    @Test
    void errorResponsesCarryTheIdToo() throws Exception {
        String id = mvc.perform(get("/api/v1/does-not-exist")).andReturn().getResponse().getHeader("X-Request-Id");
        assertThat(id).isNotBlank();
    }
}
