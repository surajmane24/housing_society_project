package com.hsp.common.json;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

import com.hsp.common.testsupport.AbstractIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

/** ADR-005 / AC-6.1: money (BigDecimal) is documented as a string with format decimal, never as a number. */
@TestPropertySource(properties = "springdoc.paths-to-exclude=/nothing-excluded")
class OpenApiMoneySchemaIT extends AbstractIntegrationTest {

    @Autowired MockMvc mvc;

    @Test
    void bigDecimalIsAStringDecimal() throws Exception {
        mvc.perform(get("/v3/api-docs"))
                .andExpect(jsonPath("$.components.schemas.TestRecordDto.properties.amount.type").value("string"))
                .andExpect(jsonPath("$.components.schemas.TestRecordDto.properties.amount.format").value("decimal"));
    }
}
