package com.hsp.flat;

import com.hsp.common.testsupport.TestPeople;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.jayway.jsonpath.JsonPath;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/** Small helper of the F-003 integration tests: calls with a logged-in person and the wing and flat set-up. Each test makes its own society. */
public class FlatApi {

    private final MockMvc mvc;

    protected MockMvc mvc() {
        return mvc;
    }

    public FlatApi(MockMvc mvc) {
        this.mvc = mvc;
    }

    public ResultActions get(LoggedIn who, String path) throws Exception {
        return mvc.perform(MockMvcRequestBuilders.get(path).header("Authorization", who.bearer()));
    }

    public ResultActions post(LoggedIn who, String path, String body) throws Exception {
        return mvc.perform(MockMvcRequestBuilders.post(path).header("Authorization", who.bearer()).contentType(MediaType.APPLICATION_JSON).content(body));
    }

    public ResultActions put(LoggedIn who, String path, String body) throws Exception {
        return mvc.perform(MockMvcRequestBuilders.put(path).header("Authorization", who.bearer()).contentType(MediaType.APPLICATION_JSON).content(body));
    }

    public ResultActions delete(LoggedIn who, String path) throws Exception {
        return mvc.perform(MockMvcRequestBuilders.delete(path).header("Authorization", who.bearer()));
    }

    public static String read(ResultActions result, String path) throws Exception {
        return JsonPath.read(result.andReturn().getResponse().getContentAsString(), path);
    }

    public static <T> T readAny(ResultActions result, String path) throws Exception {
        return JsonPath.read(result.andReturn().getResponse().getContentAsString(), path);
    }

    /** A wing with this code; returns its id. */
    public String wing(LoggedIn admin, String code) throws Exception {
        return read(post(admin, "/api/v1/wings", "{\"code\":\"" + code + "\"}").andExpect(status().isCreated()), "$.id");
    }

    /** A 2 BHK of 850 sq.ft. in the wing; returns its id. */
    public String flat(LoggedIn admin, String wingId, String number) throws Exception {
        String body = "{\"wingId\":\"" + wingId + "\",\"number\":\"" + number + "\",\"floor\":2,\"type\":\"TWO_BHK\",\"use\":\"RESIDENTIAL\","
                + "\"area\":\"850.00\",\"ownerLivesHere\":true}";
        return read(post(admin, "/api/v1/flats", body).andExpect(status().isCreated()), "$.id");
    }

    /** The version of the flat as the admin sees it now. */
    public long flatVersion(LoggedIn admin, String flatId) throws Exception {
        Integer v = readAny(get(admin, "/api/v1/flats/" + flatId).andExpect(status().isOk()), "$.version");
        return v.longValue();
    }

    public static String existing(Object memberId) {
        return "{\"memberId\":\"" + memberId + "\"}";
    }

    public static String newPerson(String name, String mobile) {
        return "{\"name\":\"" + name + "\"," + TestPeople.emailField(mobile) + "\"mobile\":\"" + mobile + "\"}";
    }
}
