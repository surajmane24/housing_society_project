package com.hsp.auth.dto;

/** The answer to "send me a code": the same for every valid number (BR-7). */
public record OtpResponse(String maskedMobile, long expiresInSeconds, long resendAfterSeconds) {}
