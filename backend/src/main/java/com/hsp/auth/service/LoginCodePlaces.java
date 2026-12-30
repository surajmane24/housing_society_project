package com.hsp.auth.service;

import java.util.UUID;

/**
 * The mail limits a login code has to fit into (F-025 US-2, design 5.4): so many codes an hour to one mailbox, so many a day for the society and
 * for the installation. A port beside {@link LoginCodeSender}, not a part of it: the limits hold whichever sender is there. Implemented in
 * {@code com.hsp.notification.email}, always present.
 */
public interface LoginCodePlaces {

    enum Result { TAKEN, ADDRESS_LIMIT, SOCIETY_LIMIT, INSTALLATION_LIMIT }

    /**
     * Takes every mail place of one login code, all or none, in a transaction of its own. Call it with no transaction and no lock, before the
     * code is armed. Only the keyed hash of the address comes in.
     *
     * @param known the code was asked for by a known request; only such a one may use the places that are kept for them (B-095)
     */
    Result take(String mailHash, UUID societyId, boolean known);
}
