package com.hsp.auth.service;

import java.time.Duration;
import java.util.UUID;

/**
 * One login code on its way to the registered address of its person (F-025 design 5.4). It exists in memory only, between the stage that
 * looked the person up and the sender. {@link #toString()} shows nothing, so it cannot reach a log line (AC-14.1, 14.2).
 *
 * @param personName the name of the person, or null when the mail must not name him (B-097: he has not confirmed this address)
 * @param language the language of the person ({@code en}, {@code hi}, {@code mr}); the sender uses it only when its texts are approved
 */
public record LoginCodeMail(String toAddress, String personName, String societyName, UUID societyId, String language, String code,
        Duration validFor) {

    @Override
    public String toString() {
        return "LoginCodeMail[hidden]";
    }
}
