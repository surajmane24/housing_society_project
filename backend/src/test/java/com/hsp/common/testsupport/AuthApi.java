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

    /** What a device sends with its calls (F-025 AC-12.3): the cookie and the origin of a browser, or the mark in the body of a phone. */
    public record Device(String cookieMark, String origin, String bodyMark) {
        public static final Device UNKNOWN = new Device(null, null, null);

        public static Device web(String mark) {
            return new Device(mark, "http://localhost:3000", null);
        }

        public static Device phone(String mark) {
            return new Device(null, null, mark);
        }
    }

    public ResultActions requestCode(String mobile, String address) throws Exception {
        return requestCode(mobile, address, Device.UNKNOWN);
    }

    public ResultActions requestCode(String mobile, String address, Device device) throws Exception {
        ResultActions result = mvc.perform(from(device, post("/api/v1/auth/otp").contentType(MediaType.APPLICATION_JSON)
                .content("{\"mobile\":\"" + mobile + "\"" + (device.bodyMark() == null ? "" : ",\"deviceMark\":\"" + device.bodyMark() + "\"") + "}").with(r -> {
                    r.setRemoteAddr(address);
                    return r;
                })));
        MockHttpServletResponse response = result.andReturn().getResponse();
        if (response.getStatus() == 202) {
            lastRequestIds.put(normalise(mobile), JsonPath.read(response.getContentAsString(), "$.codeRequestId"));
        }
        return result;
    }

    private static org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder from(Device device,
            org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder request) {
        if (device.cookieMark() != null) {
            request.cookie(new Cookie("hsp_device", device.cookieMark()));
        }
        if (device.origin() != null) {
            request.header("Origin", device.origin());
        }
        return request;
    }

    /** Login with the id of the last code request, on this device. */
    public ResultActions login(MobileNumber mobile, String code, String client, Device device) throws Exception {
        return login(lastRequestId(mobile), mobile, code, client, TestLogin.randomAddress(), device);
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
        return login(codeRequestId, mobile, code, client, address, Device.UNKNOWN);
    }

    private ResultActions login(String codeRequestId, MobileNumber mobile, String code, String client, String address, Device device) throws Exception {
        return mvc.perform(from(device, post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"codeRequestId\":" + (codeRequestId == null ? "null" : "\"" + codeRequestId + "\"") + ",\"mobile\":\""
                        + mobile.e164() + "\",\"code\":\"" + code + "\",\"client\":\"" + client + "\""
                        + (device.bodyMark() == null ? "" : ",\"deviceMark\":\"" + device.bodyMark() + "\"") + "}")
                .with(r -> {
                    r.setRemoteAddr(address);
                    return r;
                })));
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

    public ResultActions logoutAll(String bearer) throws Exception {
        return mvc.perform(post("/api/v1/auth/logout-all").header("Authorization", bearer));
    }
}
