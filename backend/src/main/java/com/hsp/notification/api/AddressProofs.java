package com.hsp.notification.api;

import com.hsp.common.contact.EmailAddress;
import java.time.Instant;
import java.util.UUID;

/**
 * "Can this person read this mailbox?" (F-025 design 5.6, D-6): a 6-digit code is mailed to the address and typed in HSP. The code exists in memory
 * and in the mail only; the row holds keyed hashes. A code belongs to one purpose, member and address, for a change also to one session, is valid
 * for 15 minutes and dies after 5 wrong tries. A code of one purpose never passes for another.
 */
public interface AddressProofs {

    enum Purpose {
        /** F-010 US-6: the address in the profile is confirmed. */
        CONFIRM("EMAIL_CONFIRMATION_CODE"),
        /** F-025 US-8 step 1: the person can read the mailbox of the address he has now. */
        CHANGE_CURRENT("EMAIL_CHANGE_CODE_CURRENT"),
        /** F-025 US-8 step 2: he can read the mailbox of the address he wants. */
        CHANGE_NEW("EMAIL_CHANGE_CODE_NEW");

        private final String notificationType;

        Purpose(String notificationType) {
            this.notificationType = notificationType;
        }

        /** The Notification type of the mail; the types of a change are contributed by {@code com.hsp.account}. */
        public String notificationType() {
            return notificationType;
        }
    }

    record Issued(Instant validUntil) {}

    /** What a check of a code gave. */
    sealed interface Check {
        record Proved() implements Check {}

        record Wrong(int triesLeft) implements Check {}

        /** Expired, replaced, used up, cancelled, for another address or session, or never asked for: all the same. */
        record NotValid() implements Check {}
    }

    /**
     * Where the change of one session stands; a time is null when that part is not open.
     *
     * @param proofValidUntil until when a new address can be named (15 minutes from the proof)
     * @param proofOpen the current address was proved for this change, however long ago, and the change was neither finished nor cancelled. The last step
     *                  asks for this and not for the time: the proof lives as long as the code that was asked for with it (B-092, F-025 AC-8.7)
     * @param baseHash the hash of the address the person had when this session last asked for a code of a change, also after the change ended or was
     *                 cancelled; null when it asked for none in the last 45 minutes. Another address now means that somebody else won
     */
    record ChangeState(Instant currentCodeValidUntil, Instant proofValidUntil, boolean proofOpen, Instant newCodeValidUntil, String baseHash) {}

    /**
     * Makes a code for an address change and mails it after the commit. It replaces the open code of the same purpose of this session. 429 {@code
     * RATE_LIMITED} when the member had 3 codes of this purpose or the mailbox 3 proof codes in the last hour (AC-2.5). In the caller's transaction.
     *
     * @param target the address to prove; for {@link Purpose#CHANGE_CURRENT} the one the person has
     * @param baseHash the hash of the address the person has now ({@link #addressHash}, of null when he has none)
     */
    Issued issue(Purpose purpose, UUID memberId, UUID sessionId, EmailAddress target, String baseHash);

    /**
     * Checks a code of a change in a transaction of its own: a wrong try is counted, whatever the caller does with the answer. Call it outside a
     * transaction.
     */
    Check check(Purpose purpose, UUID memberId, UUID sessionId, String code, EmailAddress target);

    ChangeState changeState(UUID memberId, UUID sessionId);

    /**
     * Ends the open change of one session: its codes and its proof are worth nothing. In the caller's transaction.
     *
     * @return whether there was something to end; of two at the same moment only one gets true
     */
    boolean cancel(UUID memberId, UUID sessionId);

    /** Ends every open code and proof of the member, on all his devices. In the caller's transaction. */
    void cancelOpen(UUID memberId);

    /** The keyed hash of a stored address, the same everywhere (design 7.4); a fixed value for null. */
    String addressHash(String storedAddress);
}
