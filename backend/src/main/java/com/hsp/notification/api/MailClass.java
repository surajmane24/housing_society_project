package com.hsp.notification.api;

/**
 * The classes of e-mail (F-025 US-2, B-045; B-073). Each has its own daily limit and its own counter; a class never uses a place of another,
 * so a bill run cannot stop the logins of the day. A type is {@link #OTHER} unless it says {@code accountMail()}.
 */
public enum MailClass {
    /** Login codes (not a Notification type: ADR-016 amendment 2026-12-27). */
    LOGIN,
    /** Confirmation codes, messages about a changed address, the test message. */
    ACCOUNT,
    /** Everything else: bills, receipts, reminders, notices, complaints. */
    OTHER,
    /** Warnings to the person who runs the server (B-073). */
    OPERATOR;

    /** AC-2.6: one society can use only its share of the day. The few account mails have no share (F-025 design N-7), and a warning belongs to no society. */
    public boolean sharedBetweenSocieties() {
        return this == LOGIN || this == OTHER;
    }
}
