package com.hsp.billing;

import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.flat.FlatApi;
import java.util.UUID;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Test helper of the billing tests: JSON bodies and the set-up calls (heads, settings), through the real API. */
public class BillingApi extends FlatApi {

    public BillingApi(MockMvc mvc) {
        super(mvc);
    }

    public static String rate(String res, String com, String unit) {
        return "{\"residentialRate\":" + q(res) + ",\"commercialRate\":" + q(com) + ",\"unitRate\":" + q(unit) + "}";
    }

    static String q(String v) {
        return v == null ? "null" : "\"" + v + "\"";
    }

    public static String headBody(String name, String method, String appliesTo, int order, String res, String com, String unit) {
        return "{\"name\":\"" + name + "\",\"description\":null,\"method\":\"" + method + "\",\"appliesTo\":\"" + appliesTo + "\",\"displayOrder\":" + order
                + ",\"rate\":" + rate(res, com, unit) + "}";
    }

    public ResultActions createHead(LoggedIn admin, String name, String method, String appliesTo, int order, String res, String com, String unit) throws Exception {
        return post(admin, "/api/v1/charge-heads", headBody(name, method, appliesTo, order, res, com, unit));
    }

    /** Creates a head and returns its id. */
    public String head(LoggedIn admin, String name, String method, String appliesTo, int order, String res, String com, String unit) throws Exception {
        return read(createHead(admin, name, method, appliesTo, order, res, com, unit).andExpect(status().isCreated()), "$.id");
    }

    public long headVersion(LoggedIn admin, String headId) throws Exception {
        return ((Number) readAny(get(admin, "/api/v1/charge-heads/" + headId), "$.version")).longValue();
    }

    public static String updateBody(String name, String method, String appliesTo, int order, String rate, long version) {
        return "{\"name\":\"" + name + "\",\"description\":null,\"method\":\"" + method + "\",\"appliesTo\":\"" + appliesTo + "\",\"displayOrder\":" + order
                + ",\"rate\":" + (rate == null ? "null" : rate) + ",\"version\":" + version + "}";
    }

    public static UUID id(String s) {
        return UUID.fromString(s);
    }
}
