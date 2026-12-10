package com.hsp.auth.dto;

/** Body of a mobile renewal. On web the body is empty and the cookie is used. */
public record RefreshRequest(String refreshToken) {

    @Override
    public String toString() {
        return "RefreshRequest[hidden]";
    }
}
