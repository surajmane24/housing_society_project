package com.hsp.common.testsupport;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.hsp.common.contact.MobileNumber;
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

    public ResultActions requestCode(String mobile, String address) throws Exception {
        return mvc.perform(post("/api/v1/auth/otp").contentType(MediaType.APPLICATION_JSON)
                .content("{\"mobile\":\"" + mobile + "\"}").with(r -> {
                    r.setRemoteAddr(address);
                    return r;
                }));
    }

    public ResultActions requestCode(MobileNumber mobile, String address) throws Exception {
        return requestCode(mobile.e164(), address);
    }

    public ResultActions login(MobileNumber mobile, String code, String client) throws Exception {
        return mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"mobile\":\"" + mobile.e164() + "\",\"code\":\"" + code + "\",\"client\":\"" + client + "\"}"));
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
