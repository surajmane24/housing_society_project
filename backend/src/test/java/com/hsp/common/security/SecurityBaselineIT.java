package com.hsp.common.security;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.testsupport.AbstractIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

/** BR-7 default-deny, AC-5.1 (401 as problem+json), AC-6.1 (docs public outside production), CORS. */
class SecurityBaselineIT extends AbstractIntegrationTest {

    @Autowired MockMvc mvc;

    @Test
    void healthIsPublic() throws Exception {
        mvc.perform(get("/actuator/health")).andExpect(status().isOk());
    }

    @Test
    void anyOtherPathIs401ProblemJson() throws Exception {
        mvc.perform(get("/api/v1/anything").header("X-Request-Id", "rid-1"))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"))
                .andExpect(jsonPath("$.type").value("urn:hsp:problem:unauthorized"))
                .andExpect(jsonPath("$.title").value("Unauthorized"))
                .andExpect(jsonPath("$.detail").isNotEmpty())
                .andExpect(jsonPath("$.instance").value("/api/v1/anything"))
                .andExpect(jsonPath("$.requestId").value("rid-1"))
                .andExpect(header().string("X-Request-Id", "rid-1"));
    }

    @Test
    void writeMethodsAreDeniedToo_noCsrfPrompt() throws Exception {
        mvc.perform(post("/api/v1/anything").content("{}").contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void noBasicAuthChallengeAndNoSession() throws Exception {
        mvc.perform(get("/api/v1/anything"))
                .andExpect(header().string("WWW-Authenticate", "Bearer"))
                .andExpect(header().doesNotExist("Set-Cookie"));
    }

    @Test
    void apiDocsArePublicInTestProfile() throws Exception {
        mvc.perform(get("/v3/api-docs")).andExpect(status().isOk()).andExpect(jsonPath("$.openapi").exists());
    }

    @Test
    void corsAllowsConfiguredOriginAndExposesRequestIdAndTheDownloadName() throws Exception {
        mvc.perform(get("/actuator/health").header("Origin", "http://localhost:3000"))
                .andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:3000"))
                .andExpect(header().string("Access-Control-Expose-Headers", "X-Request-Id, Content-Disposition"));
    }

    @Test
    void corsRejectsUnknownOrigin() throws Exception {
        mvc.perform(get("/actuator/health").header("Origin", "http://evil.example"))
                .andExpect(status().isForbidden());
    }
}
