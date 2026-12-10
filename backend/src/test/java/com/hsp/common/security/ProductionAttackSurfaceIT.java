package com.hsp.common.security;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.testsupport.AbstractIntegrationTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Security Tester, F-001: what an outsider can reach with the production profile (BR-7, AC-6.1). The property set is
 * the same as in {@link ProductionProfileConfigIT}, so both classes share one application context.
 */
@ActiveProfiles(profiles = "prod", inheritProfiles = false)
@TestPropertySource(properties = {
    "DB_URL=jdbc:postgresql://unused:5432/unused", "DB_USERNAME=unused", "DB_PASSWORD=unused",
    "HSP_CORS_ALLOWED_ORIGINS=https://app.example",
    "logging.structured.format.console=", "logging.pattern.level=%5p [%X{requestId:-}]",
    "spring.flyway.locations=classpath:db/migration,classpath:db/testmigration"})
class ProductionAttackSurfaceIT extends AbstractIntegrationTest {

    @Autowired MockMvc mvc;

    @ParameterizedTest
    @ValueSource(strings = {"/", "/error", "/login", "/actuator", "/actuator/env", "/actuator/heapdump",
        "/actuator/loggers", "/actuator/mappings", "/v3/api-docs", "/v3/api-docs.yaml", "/v3/api-docs/swagger-config",
        "/swagger-ui.html", "/swagger-ui/index.html", "/webjars/swagger-ui/index.html", "/api/v1/anything"})
    void anonymousCallerGets401(String path) throws Exception {
        mvc.perform(get(path)).andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    }

    /** The docs are really switched off, not only hidden behind the login: a signed-in user gets 404. */
    @ParameterizedTest
    @ValueSource(strings = {"/v3/api-docs", "/v3/api-docs.yaml", "/v3/api-docs/swagger-config", "/swagger-ui.html",
        "/actuator/env", "/actuator/heapdump"})
    void signedInUserGets404ForDocsAndOtherActuatorEndpoints(String path) throws Exception {
        mvc.perform(get(path).with(user("resident"))).andExpect(status().isNotFound());
    }

    @Test
    void securityHeadersArePresent() throws Exception {
        mvc.perform(get("/actuator/health").secure(true))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(header().string("X-Frame-Options", "DENY"))
                .andExpect(header().exists("Strict-Transport-Security"))
                .andExpect(header().doesNotExist("Server"))
                .andExpect(header().doesNotExist("X-Powered-By"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"http://evil.example", "null", "http://app.example", "https://app.example.evil.example"})
    void preflightFromAnyOtherOriginIsRefused(String origin) throws Exception {
        mvc.perform(options("/api/v1/anything").header("Origin", origin).header("Access-Control-Request-Method", "DELETE"))
                .andExpect(status().isForbidden())
                .andExpect(header().doesNotExist("Access-Control-Allow-Origin"));
    }

    @Test
    void credentialedCorsIsNotAllowed() throws Exception {
        mvc.perform(get("/actuator/health").header("Origin", "https://app.example"))
                .andExpect(header().string("Access-Control-Allow-Origin", "https://app.example"))
                .andExpect(header().doesNotExist("Access-Control-Allow-Credentials"));
    }
}
