package com.hsp.common.security;

/** The keyed hash of the network address of a caller, the same for every limit: one IPv6 network of a home is one address (ADR-006). Implemented by {@code HmacHasher}. */
public interface NetworkHasher {

    /** 64 hex characters. */
    String networkHash(String remoteAddress);
}
