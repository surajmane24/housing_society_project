package com.hsp.notification.service;

/**
 * Manager ruling 4b (SEC-2): a stored request names a Recipient rule kind, a Value kind, a relation or a role this server does not
 * know: a newer version wrote it. The processor leaves such a request PENDING (with a later {@code not_before}) instead of failing it.
 */
public class UnknownKindException extends IllegalArgumentException {

    public UnknownKindException(String message) {
        super(message);
    }
}
