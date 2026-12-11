package com.hsp.common.testsupport;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.hsp.common.contact.MobileNumber;
import com.jayway.jsonpath.JsonPath;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.mock.web.MockHttpServletResponse;
import jakarta.servlet.http.Cookie;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.beans.factory.annotation.Autowired;

/** Test helper: the public auth calls of the API with a chosen caller address. */
@org.springframework.context.annotation.Lazy
@Component
public class AuthApi {

    @Autowired MockMvc mvc;

    /** The id of the last code request per number, so a test that logs in need not carry it (design 14.8 trap 2). */
    private final Map<String, String> lastRequestIds = new ConcurrentHashMap<>();

    public ResultActions requestCode(String mobile, String address) throws Exception {
        ResultActions result = mvc.perform(post("/api/v1/auth/otp").contentType(MediaType.APPLICATION_JSON)
                .content("{\"mobile\":\"" + mobile + "\"}").with(r -> {
                    r.setRemoteAddr(address);
                    return r;
                }));
        MockHttpServletResponse response = result.andReturn().getResponse();
        if (response.getStatus() == 202) {
            lastRequestIds.put(normalise(mobile), JsonPath.read(response.getContentAsString(), "$.codeRequestId"));
        }
        return result;
    }

    private static String normalise(String mobile) {
        String digits = mobile.replaceAll("\\D", "");
        return digits.substring(Math.max(0, digits.length() - 10));
    }

    /** The id the last accepted code request of this number returned, or a new random one if there was none. */
    public String lastRequestId(MobileNumber mobile) {
        return lastRequestIds.getOrDefault(normalise(mobile.e164()), UUID.randomUUID().toString());
    }

    public ResultActions requestCode(MobileNumber mobile, String address) throws Exception {
        return requestCode(mobile.e164(), address);
    }

    /** Login with the id of the last code request of this number, from a new random address (traps 1 and 2). */
    public ResultActions login(MobileNumber mobile, String code, String client) throws Exception {
        return login(mobile, code, client, TestLogin.randomAddress());
    }

    public ResultActions login(MobileNumber mobile, String code, String client, String address) throws Exception {
        return loginWithId(lastRequestId(mobile), mobile, code, client, address);
    }

    public ResultActions loginWithId(String codeRequestId, MobileNumber mobile, String code, String client, String address) throws Exception {
        return mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"codeRequestId\":" + (codeRequestId == null ? "null" : "\"" + codeRequestId + "\"") + ",\"mobile\":\""
                        + mobile.e164() + "\",\"code\":\"" + code + "\",\"client\":\"" + client + "\"}")
                .with(r -> {
                    r.setRemoteAddr(address);
                    return r;
                }));
    }

    public ResultActions refreshWithCookie(String token, String origin) throws Exception {
        var request = post("/api/v1/auth/refresh").cookie(new Cookie("hsp_refresh", token));
        if (origin != null) {
            request.header("Origin", origin);
        }
        return mvc.perform(request);
    }

    public ResultActions refreshWithBody(String token) throws Exception {
        return mvc.perform(post("/api/v1/auth/refresh").contentType(MediaType.APPLICATION_JSON)
                .content("{\"refreshToken\":\"" + token + "\"}"));
    }
}
