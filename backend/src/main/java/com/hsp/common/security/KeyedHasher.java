package com.hsp.common.security;

/** A keyed hash that can be compared but not turned back (F-025 design 7.4). Implemented by {@code HmacHasher}; for modules that must not depend on {@code auth}. */
public interface KeyedHasher {

    /** 64 hex characters. The text starts with the name of its domain, e.g. {@code email:}. */
    String hash(String value);
}
