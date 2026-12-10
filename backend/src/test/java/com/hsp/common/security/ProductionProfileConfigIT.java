package com.hsp.common.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.testsupport.AbstractIntegrationTest;
import com.hsp.common.testsupport.ProductionLikeConfig;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;

/** BR-7 / AC-6.1 with the real production profile (only the prod profile is active): health only, no component names, docs not reachable. */
@ProductionLikeConfig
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
