package com.hsp.auth.service;

import com.hsp.common.contact.MobileNumber;

/**
 * Delivers a login code to a number. F-002 has only the local mail catcher; the SMS provider adds one class (design 8).
 * Implementations must never log the code or the full number.
 */
public interface LoginCodeSender {

    void send(MobileNumber mobile, String code);

    /** True only for a sender that reaches real phones. Staging and production refuse to start without one (AC-8.3). */
    boolean deliversToRealPhones();
}
