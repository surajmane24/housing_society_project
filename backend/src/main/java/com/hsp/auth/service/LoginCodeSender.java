package com.hsp.auth.service;

/**
 * Delivers a login code. The one implementation is the e-mail sender of {@code com.hsp.notification.email} (F-025, ADR-006 amendment
 * 2026-12-27); F-026 adds one for SMS. It makes one try and never throws for a failed delivery; {@link LoginCodeDispatcher} decides about another
 * one. The places in the mail limits are not its work: they were taken before through {@link LoginCodePlaces}. Implementations never log the
 * code, the address or the name.
 */
public interface LoginCodeSender {

    enum Outcome {
        ACCEPTED,
        /** The other side certainly did not take it (no connection, or "try later"): it may be tried again. */
        TEMPORARY,
        /** Refused, or nobody knows whether it was taken: never tried again, so no code arrives twice. */
        FAILED
    }

    /** @param kind the kind of error for the log, never a text of the other side (it can hold an address, AC-14.5); null when accepted */
    record Result(Outcome outcome, String kind) {

        public static final Result OK = new Result(Outcome.ACCEPTED, null);
    }

    Result send(LoginCodeMail mail);

    /** True only for a sender that reaches real people. Staging and production refuse to start without one (AC-8.3). */
    boolean deliversToRealPhones();
}
