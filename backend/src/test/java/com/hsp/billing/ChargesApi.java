package com.hsp.billing;

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.jayway.jsonpath.JsonPath;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/** Test helper of the one-time charge tests (F-006): JSON bodies, preview, and issue with the Idempotency-Key header. */
public class ChargesApi extends PaymentsApi {

    public static final String URL = "/api/v1/one-time-charges";

    public ChargesApi(MockMvc mvc) {
        super(mvc);
    }

    /** Texts are put in as they are (JSON escapes allowed); {@code rate} is raw JSON. */
    public static String form(String title, String category, String description, String method, String rate, String appliesTo, List<String> flatIds, LocalDate dueDate) {
        return "{\"title\":" + q(title) + ",\"category\":" + q(category) + ",\"description\":" + q(description) + ",\"method\":" + q(method) + ",\"rate\":" + rate + ",\"appliesTo\":" + q(appliesTo)
                + ",\"flatIds\":" + (flatIds == null ? "null" : flatIds.stream().map(f -> "\"" + f + "\"").collect(Collectors.joining(",", "[", "]")))
                + ",\"dueDate\":" + (dueDate == null ? "null" : "\"" + dueDate + "\"") + "}";
    }

    /** The same amount for each of these flats; no flats = all flats. */
    public static String fixed(String title, String amount, LocalDate due, String... flats) {
        return form(title, "REPAIRS", null, "FIXED_PER_FLAT", "\"" + amount + "\"", flats.length == 0 ? "ALL_FLATS" : "SELECTED_FLATS", List.of(flats), due);
    }

    public ResultActions preview(LoggedIn who, String form) throws Exception {
        return post(who, URL + "/preview", form);
    }

    public String token(LoggedIn who, String form) throws Exception {
        return read(preview(who, form).andExpect(status().isOk()), "$.previewToken");
    }

    public static String issueBody(String form, String token) {
        return "{\"charge\":" + form + ",\"previewToken\":" + q(token) + "}";
    }

    public ResultActions issue(LoggedIn who, String key, String form, String token) throws Exception {
        return mvc().perform(MockMvcRequestBuilders.post(URL).header("Authorization", who.bearer()).header("Idempotency-Key", key).contentType(MediaType.APPLICATION_JSON).content(issueBody(form, token)));
    }

    /** Preview, then issue with a new key; the JSON of the charge. */
    public String issue(LoggedIn who, String form) throws Exception {
        return issue(who, UUID.randomUUID().toString(), form, token(who, form)).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
    }

    public String issueId(LoggedIn who, String form) throws Exception {
        return JsonPath.read(issue(who, form), "$.id");
    }
}
