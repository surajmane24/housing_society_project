package com.hsp.common.error;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.security.Role;
import com.hsp.common.testsupport.AbstractIntegrationTest;
import com.hsp.common.testsupport.TestLogin;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.test.web.servlet.MockMvc;

/** F-024 AC-10.7 (D-10): a policy refusal that reaches the API is a generic 500 INTERNAL_ERROR, and the log names the table, not the value. */
@ExtendWith(OutputCaptureExtension.class)
class RlsRefusalProbeIT extends AbstractIntegrationTest {

    @Autowired MockMvc mvc;
    @Autowired TestLogin login;

    @Test
    void aPolicyRefusalReachingTheApiIsAGenericProblem(CapturedOutput output) throws Exception {
        TestLogin.LoggedIn user = login.active(Set.of(Role.SOCIETY_ADMIN));
        mvc.perform(get("/api/v1/_probe/rls-refusal").header("Authorization", user.bearer()).header("X-Request-Id", "rid-rls-1"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.code").value("INTERNAL_ERROR"))
                .andExpect(jsonPath("$.requestId").value("rid-rls-1"))
                .andExpect(jsonPath("$.detail").value(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("row-level"))));
        assertThat(output.getAll()).contains("Database refused a statement (privilege or row-level security) table=test_record")
                .doesNotContain("violates row-level security policy").doesNotContain("refused,");
    }
}
