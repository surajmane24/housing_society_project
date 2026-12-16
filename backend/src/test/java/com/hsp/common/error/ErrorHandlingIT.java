package com.hsp.common.error;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.testsupport.AbstractIntegrationTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/** AC-5.1, 5.2, 5.3, 5.5, 5.6: one error model, field errors, hygiene of 500s, translated messages. */
@ExtendWith(OutputCaptureExtension.class)
class ErrorHandlingIT extends AbstractIntegrationTest {

    @Autowired MockMvc mvc;

    @ParameterizedTest
    @CsvSource({
        "not-found,404,NOT_FOUND,urn:hsp:problem:not-found",
        "forbidden,403,FORBIDDEN,urn:hsp:problem:forbidden",
        "conflict,409,CONFLICT,urn:hsp:problem:conflict",
        "data-integrity,409,CONFLICT,urn:hsp:problem:conflict",
        "society-missing,500,SOCIETY_CONTEXT_MISSING,urn:hsp:problem:society-context-missing",
        "boom,500,INTERNAL_ERROR,urn:hsp:problem:internal-error"
    })
    void everyKindHasTheSameProblemShape(String kind, int httpStatus, String code, String type) throws Exception {
        mvc.perform(get("/api/v1/_test/errors/" + kind).header("X-Request-Id", "rid-9"))
                .andExpect(status().is(httpStatus))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.type").value(type))
                .andExpect(jsonPath("$.title").isNotEmpty())
                .andExpect(jsonPath("$.status").value(httpStatus))
                .andExpect(jsonPath("$.detail").isNotEmpty())
                .andExpect(jsonPath("$.instance").value("/api/v1/_test/errors/" + kind))
                .andExpect(jsonPath("$.code").value(code))
                .andExpect(jsonPath("$.requestId").value("rid-9"));
    }

    @Test
    void unknownRouteIs404ProblemJson() throws Exception {
        mvc.perform(get("/api/v1/_test/nope"))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("NOT_FOUND"))
                .andExpect(jsonPath("$.requestId").isNotEmpty());
    }

    @Test
    void wrongMethodAndUnreadableBodyKeepTheShape() throws Exception {
        mvc.perform(post("/api/v1/_test/log")).andExpect(status().isMethodNotAllowed())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("BAD_REQUEST"))
                .andExpect(jsonPath("$.status").value(405));
        mvc.perform(post("/api/v1/_test/validate").contentType(MediaType.APPLICATION_JSON).content("{not json"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("BAD_REQUEST"));
    }

    @Test
    void severalInvalidFieldsAreAllListedWithKeyAndMessage() throws Exception {
        mvc.perform(post("/api/v1/_test/validate").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"\",\"code\":\"ab\",\"qty\":99}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.detail").value("3 field(s) are invalid"))
                .andExpect(jsonPath("$.fieldErrors.length()").value(3))
                .andExpect(jsonPath("$.fieldErrors[?(@.field=='name')].messageKey").value("validation.required"))
                .andExpect(jsonPath("$.fieldErrors[?(@.field=='name')].message").value("This field is required"))
                .andExpect(jsonPath("$.fieldErrors[?(@.field=='code')].messageKey").value("validation.size"))
                .andExpect(jsonPath("$.fieldErrors[?(@.field=='code')].message").value("Length must be between 3 and 5"))
                .andExpect(jsonPath("$.fieldErrors[?(@.field=='qty')].messageKey").value("validation.max"));
    }

    @Test
    void requestParameterValidationIsAFieldErrorToo() throws Exception {
        mvc.perform(get("/api/v1/_test/params?limit=0"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.fieldErrors[0].field").value("limit"))
                .andExpect(jsonPath("$.fieldErrors[0].messageKey").value("validation.min"));
    }

    @Test
    void wrongTypeIsAFieldError() throws Exception {
        mvc.perform(get("/api/v1/_test/typed?number=abc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.fieldErrors[0].field").value("number"));
    }

    @Test
    void serverErrorLeaksNothingButIsFullyLogged(CapturedOutput output) throws Exception {
        String body = mvc.perform(get("/api/v1/_test/errors/boom").header("X-Request-Id", "rid-500"))
                .andExpect(status().isInternalServerError())
                .andReturn().getResponse().getContentAsString();
        assertThat(body).doesNotContain("secret", "select", "IllegalStateException", "com.hsp", "at com.", "stackTrace");
        assertThat(body).contains("Something went wrong on our side");
        assertThat(output.getAll()).contains("IllegalStateException: secret: select * from users");
        assertThat(output.getAll().lines().filter(l -> l.contains("Unhandled exception")).toList())
                .allMatch(l -> l.contains("[rid-500]"));
    }

    @Test
    void dataIntegrityDoesNotLeakSql() throws Exception {
        String body = mvc.perform(get("/api/v1/_test/errors/data-integrity")).andReturn().getResponse().getContentAsString();
        assertThat(body).doesNotContain("ux_secret_table", "duplicate key", "violates");
    }

    @Test
    void hindiAndMarathiMessagesAreLoadedAndAnotherLanguageGetsEnglish() throws Exception {
        expectTitle("hi", "नहीं मिला");
        expectTitle("mr", "सापडले नाही");
        expectTitle("hi-IN,en;q=0.5", "नहीं मिला");
        expectTitle("fr", "Not found");
        expectTitle(null, "Not found");
    }

    @Test
    void translatedFieldMessagesWithTheirPlaceholdersInHindiAndMarathi() throws Exception {
        // the approved Hindi and Marathi files (AC-13.3) have validation.required and validation.size, with {min} and {max} filled
        ResultActions r = mvc.perform(post("/api/v1/_test/validate").header("Accept-Language", "hi")
                .contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"\",\"code\":\"ab\",\"qty\":5}"));
        r.andExpect(jsonPath("$.title").value("सत्यापन विफल"))
                .andExpect(jsonPath("$.fieldErrors[?(@.field=='name')].message").value("यह फ़ील्ड आवश्यक है"))
                .andExpect(jsonPath("$.fieldErrors[?(@.field=='code')].message").value("लंबाई 3 और 5 के बीच होनी चाहिए"));
        mvc.perform(post("/api/v1/_test/validate").header("Accept-Language", "mr")
                .contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"\",\"code\":\"ab\",\"qty\":5}"))
                .andExpect(jsonPath("$.fieldErrors[?(@.field=='code')].message").value("लांबी 3 आणि 5 दरम्यान असावी"));
        mvc.perform(post("/api/v1/_test/validate").header("Accept-Language", "fr")
                .contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"\",\"code\":\"ab\",\"qty\":5}"))
                .andExpect(jsonPath("$.fieldErrors[?(@.field=='code')].message").value("Length must be between 3 and 5"));
    }

    private void expectTitle(String acceptLanguage, String title) throws Exception {
        var req = get("/api/v1/_test/errors/not-found");
        if (acceptLanguage != null) {
            req.header("Accept-Language", acceptLanguage);
        }
        mvc.perform(req).andExpect(jsonPath("$.title").value(title));
    }
}
