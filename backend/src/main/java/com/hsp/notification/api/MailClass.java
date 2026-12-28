package com.hsp.notification.api;

/**
 * The classes of e-mail (F-025 US-2, B-045; B-073). Each has its own daily limit and its own counter; a class never uses a place of another,
 * so a bill run cannot stop the logins of the day. A type is {@link #OTHER} unless it says {@code accountMail()}.
 */
public enum MailClass {
    /** Login codes (not a Notification type: ADR-016 amendment 2026-12-27). */
    LOGIN,
    /** Confirmation codes, the message to a new address, the test message. */
    ACCOUNT,
    /** Everything else: bills, receipts, reminders, notices, complaints. */
    OTHER,
    /** Warnings to the person who runs the server (B-073). */
    OPERATOR,
    /** The message to the mailbox a person had (B-091): it waits for the next day when no place is left, and is never left out for that. */
    CHANGED;

    /** AC-2.6, B-091: one society can use only its share of the day, so it cannot use up the mails of the others. A warning belongs to no society. */
    public boolean sharedBetweenSocieties() {
        return this != OPERATOR;
    }
}
