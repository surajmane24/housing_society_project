package com.hsp.common.contact;

/**
 * B-097 (D-11, D-21): may an e-mail name the person it is about? The one rule for login codes, codes of an address change and the messages about one. An
 * address nobody confirmed can be a typing mistake, so whoever reads it learns no name.
 */
public final class MailNaming {

    private MailNaming() {}

    /**
     * Only to the address the person has now, and only when he confirmed it (by a login or a change with a code from that mailbox).
     *
     * @param target where the mail goes
     * @param storedAddress the address of the person as stored; null when he has none
     * @param confirmed he confirmed the stored address
     */
    public static boolean mayName(EmailAddress target, String storedAddress, boolean confirmed) {
        return confirmed && storedAddress != null && target.normalised().equals(EmailAddress.normalise(storedAddress));
    }
}
