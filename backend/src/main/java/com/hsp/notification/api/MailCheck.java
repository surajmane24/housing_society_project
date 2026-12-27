package com.hsp.notification.api;

import com.hsp.common.contact.EmailAddress;

/**
 * The operator command {@code mail-check} (F-025 AC-10.5): one fixed mail without a code, a name or a link, to see whether this server hands mail
 * to the mail server. Accepted does not mean that it arrives (OC-1).
 */
public interface MailCheck {

    /** @param problem the kind of error for the operator, without an address or a secret; null when the mail was accepted */
    record Result(boolean accepted, String problem) {}

    /** Call it outside a transaction. */
    Result send(EmailAddress to);
}
