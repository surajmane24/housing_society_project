package com.hsp.auth.dto;

/** Which app logs in. Fixed per session: a cookie renews only WEB sessions, a body token only MOBILE sessions (ADR-006). */
public enum ClientType {
    WEB,
    MOBILE
}
