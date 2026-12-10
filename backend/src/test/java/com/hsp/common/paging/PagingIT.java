package com.hsp.common.paging;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.testsupport.AbstractIntegrationTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;

/** AC-5.4, E-8: page/size/sort contract, 0-based pages, hard limits, no silent clamping. */
class PagingIT extends AbstractIntegrationTest {

    @Autowired MockMvc mvc;

    @Test
    void defaultsAreFirstPageOfTwenty() throws Exception {
        mvc.perform(get("/api/v1/_test/paging"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(20))
                .andExpect(jsonPath("$.totalItems").value(137))
                .andExpect(jsonPath("$.items.length()").value(20))
                .andExpect(jsonPath("$.items[0].name").value("item-001"));
    }

    @Test
    void sizeHundredIsAllowed() throws Exception {
        mvc.perform(get("/api/v1/_test/paging?size=100&page=1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(37))
                .andExpect(jsonPath("$.totalItems").value(137));
    }

    @ParameterizedTest
    @CsvSource({"size=101,size,validation.size.range", "size=1000,size,validation.size.range",
        "size=0,size,validation.size.range", "size=-5,size,validation.size.range", "page=-1,page,validation.page.min",
        "size=abc,size,validation.invalid", "sort=password,sort,validation.sort.unknown",
        "sort=name;drop,sort,validation.sort.unknown", "'sort=name,sideways',sort,validation.sort.unknown"})
    void badValuesAreRejectedNotClamped(String query, String field, String key) throws Exception {
        mvc.perform(get("/api/v1/_test/paging?" + query.replace(';', '_')))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.fieldErrors[0].field").value(field))
                .andExpect(jsonPath("$.fieldErrors[0].messageKey").value(key))
                .andExpect(jsonPath("$.fieldErrors[0].message").isNotEmpty());
    }

    @Test
    void severalProblemsAreReportedTogether() throws Exception {
        mvc.perform(get("/api/v1/_test/paging?page=-1&size=1000&sort=nope"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.length()").value(3))
                .andExpect(jsonPath("$.detail").value("3 field(s) are invalid"));
    }

    @Test
    void sortAscDescAndRepeatable() throws Exception {
        mvc.perform(get("/api/v1/_test/paging?sort=name,desc&size=2"))
                .andExpect(jsonPath("$.items[0].name").value("item-137"))
                .andExpect(jsonPath("$.items[1].name").value("item-136"));
        mvc.perform(get("/api/v1/_test/paging?sort=number&sort=name,desc&size=1"))
                .andExpect(jsonPath("$.items[0].number").value(1));
    }

    @Test
    void pageBeyondTheEndIsEmptyButKeepsTotals() throws Exception {
        mvc.perform(get("/api/v1/_test/paging?page=50"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(0))
                .andExpect(jsonPath("$.totalItems").value(137))
                .andExpect(jsonPath("$.page").value(50));
    }
}
