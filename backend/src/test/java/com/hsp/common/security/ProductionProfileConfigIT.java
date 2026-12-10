package com.hsp.common.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.testsupport.AbstractIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

/** BR-7 / AC-6.1 with the real production profile (only the prod profile is active): health only, no component names, docs not reachable. */
@ActiveProfiles(profiles = "prod", inheritProfiles = false)
@TestPropertySource(properties = {
    "DB_URL=jdbc:postgresql://unused:5432/unused", "DB_USERNAME=unused", "DB_PASSWORD=unused",
    "HSP_CORS_ALLOWED_ORIGINS=https://app.example",
    // Logging is global to the JVM: keep the plain test log format so log-reading tests in other classes do not depend on the run order
    "logging.structured.format.console=", "logging.pattern.level=%5p [%X{requestId:-}]",
    // the shared test database already holds the test-only migration
    "spring.flyway.locations=classpath:db/migration,classpath:db/testmigration"})
class ProductionProfileConfigIT extends AbstractIntegrationTest {

    @Autowired MockMvc mvc;
    @Autowired HspSecurityProperties props;

    @Test
    void onlyHealthIsPublic() {
        assertThat(props.publicPaths()).containsExactly("/actuator/health/**");
    }

    @Test
    void healthShowsNoComponentsAndDocsAreClosed() throws Exception {
        mvc.perform(get("/actuator/health")).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"))
                .andExpect(jsonPath("$.components").doesNotExist());
        mvc.perform(get("/v3/api-docs")).andExpect(status().isUnauthorized());
        mvc.perform(get("/swagger-ui.html")).andExpect(status().isUnauthorized());
    }
}
