package com.hsp.statement.service;

import com.hsp.common.security.KeyedHasher;
import com.hsp.statement.entity.PayerKind;
import com.hsp.statement.matching.MatchFacts;
import org.springframework.stereotype.Component;

/** How a payer is found again: a keyed hash of its kind and its text, the UPI ID in small letters and a name as {@link MatchFacts#nameKey}. */
@Component
class PayerKeys {

    private final KeyedHasher hasher;

    PayerKeys(KeyedHasher hasher) {
        this.hasher = hasher;
    }

    String of(PayerKind kind, String text) {
        return hasher.hash("statement-payer:" + kind + ":" + MatchFacts.nameKey(text));
    }
}
